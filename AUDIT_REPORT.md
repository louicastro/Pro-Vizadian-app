# Android Code Audit: Pro Vizadian

**Project summary**: Single-module Android tablet app (`pro-vizadian:app`, `applicationId = io.github.artcraftandroid.provizadian`, `minSdk = 26`, `targetSdk = 36`, `compileSdk = 37`, Jetpack Compose + hardware-accelerated Android `Canvas`, debug & R8-shrunk release build types).

**Verification run**: Offline `:app:testDebugUnitTest :app:assembleRelease :app:assembleDebug -x produceReleaseComposeMapping -x mergeReleaseComposeMapping`, `zipalign -c 4`, `apksigner verify` (all exited `0`). No tablet/emulator attached (`adb devices` empty); Compose Lint did not run offline because `lint-gradle:32.2.1` is absent from `.gradle-home`.

## Summary of Issues Found & Fixed

- **Critical**: **2** fixed
- **High**: **5** fixed
- **Medium**: **6** fixed
- **Low**: **2** fixed

## Fixed Findings

### 1. [CRITICAL] Main-Thread Launch Freeze / Black Screen / Startup OOM Risk
- **Location**: `StudioViewModel.kt` (`init`, `loadGalleryIndex`), `MainActivity.kt` (`onCreate`), `res/values/themes.xml`
- **What was wrong**: `StudioViewModel.init()` ran synchronously inside `Activity.onCreate()` before `setContent {}` mounted Compose, allocating 3 × `2048×1536` `ARGB_8888` bitmaps (~38 MB) and compressing 4 PNGs/ZIP archives on the UI thread, leaving the screen blank (`#FF000000`) and risking watchdog/OOM crashes on tablet launch.
- **Fix applied**: Moved gallery hydration & welcome artwork generation off the main thread onto `viewModelScope.launch(Dispatchers.IO)`, pre-populated non-empty defaults fast, gated `COLOR_MODE_WIDE_COLOR_GAMUT` strictly behind `resources.configuration.isScreenWideColorGamut`, delayed transient system bar configuration until `window.decorView.post`, and matched `window_background` to `#FF1A1A1D`.

### 2. [CRITICAL] `.ora` Open Crash on Android ART (`ParserConfigurationException`)
- **Location**: `FormatsCodec.kt` (`OraPackageCodec.decodeOraBytes`)
- **What was wrong**: `DocumentBuilderFactory.newInstance().setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)` was called unguarded; Android's `Expat`/`Harmony` DOM implementation throws `ParserConfigurationException` for Apache Xerces feature URLs, crashing whenever any `.ora` project was opened from the Gallery.
- **Fix applied**: Sanitized `<!DOCTYPE` declarations prior to parsing and wrapped each XML parser security feature (`setFeature`, `isValidating`, `isExpandEntityReferences`) cleanly in `runCatching {}`.

### 3. [HIGH] 240 Hz Full-Document Recomposition & Frame Drops During Painting
- **Location**: `StudioViewModel.kt` (`onMoveStroke`, `renderDabs`, `recompositeDocument`), `BrushRenderer.kt`, `LayerModels.kt`
- **What was wrong**: Every stylus `MOVE` sample re-composited the entire canvas (`4M+` pixels) and incremented `documentRevision++`, triggering full Compose UI recomposition on every event and allocating new `Paint`, `Matrix`, and colored tip bitmaps per dab.
- **Fix applied**: Added partial dirty-region compositing (`LayerCompositor.compositeDocument(..., dirtyRegion)`), suppressed Compose invalidation during active drags (`notifyCompose = false` until pen lift), and cached pure-alpha brush tip masks tinted via reused `PorterDuffColorFilter`, `Paint`, and `Matrix` instances.

### 4. [HIGH] Undo Stack OutOfMemoryError on 2 GB – 8 GB Tablets
- **Location**: `StudioViewModel.kt`, `LayerModels.kt` (`UndoSnapshot`)
- **What was wrong**: Stored up to 32 pairs of full-resolution `2048×2048+` bitmaps (~1 GB RAM).
- **Fix applied**: Switched `UndoSnapshot` to crop ONLY each operation's dirty `Rect` patch (`previousPatch` / `nextPatch`) and bounded total undo memory dynamically to 25% of `heapBudgetMb`.

### 5. [HIGH] Eager Thumbnail `.recycle()` Crash While Compose Renders
- **Location**: `LayerModels.kt`, `BrushAndLayerPanels.kt`, `CanvasSurfaceView.kt`
- **What was wrong**: `LayerNode.refreshThumbnail()` recycled old thumbnails immediately while Compose frames held `ImageBitmap` references, and `LayersPopover` keyed `LazyColumn` by indexing `vm.layers[idx]` during deletion (`IndexOutOfBoundsException`).
- **Fix applied**: Added `!bitmap.isRecycled` guards across draw/copy paths, managed `BrushTestingPad` disposal via `DisposableEffect`, avoided premature `.recycle()` on tiny active thumbnails, and keyed `LayersPopover` safely on `vm.layers.asReversed()` (`key = { it.meta.id }`).

### 6. [HIGH] Slow O(W×H×R) Blur, Heavy Flood Fill & UI-Thread Filter/Import Stalls
- **Location**: `LayerModels.kt`, `StudioViewModel.kt`
- **What was wrong**: `applyBoxBlur` ran triple-nested loops on the UI thread, `floodFill` allocated full `BooleanArray(w*h) + IntArray(w*h)` per click, large image imports did not downsample, and SAF document URIs relied only on `uri.lastPathSegment` instead of `OpenableColumns.DISPLAY_NAME`.
- **Fix applied**: Replaced blur with `O(W×H)` sliding-window accumulators, replaced flood fill with memory-lean scanline span queues, added `inSampleSize` downsampling bounded to `adaptiveMaxCanvasPx`, queried `OpenableColumns.DISPLAY_NAME` / MIME fallback, and moved adjustments/plugins/exports/imports onto `Dispatchers.IO`.

### 7. [HIGH] Missing R8 Keep Rule Safety & Uncaught Probing Calls
- **Location**: `app/proguard-rules.pro`, `StylusHardware.kt`, `MainActivity.kt`
- **What was wrong**: Missing explicit keep rules for `AndroidViewModel(Application)` reflection and explicit `AndroidViewModelFactory`; `dev.hasKeys(...)` was unguarded.
- **Fix applied**: Added explicit `AndroidViewModel` / `ViewModel` keep rules and `AndroidViewModelFactory.getInstance(application)`, wrapped digitizer probing in `runCatching`, and safely gated external `Intent` handling.

### 8. [MEDIUM / LOW] Tablet UI Responsiveness & Control Fixes
- Fixed `StudioTopBar` modifier order (`.background().statusBarsPadding().height(...)`) and added responsive width breakpoints in [CanvasWorkspace.kt](file:///c:/Users/Admin/Downloads/ai/procraft-main/procraft-main/pro-vizadian/app/src/main/java/io/github/artcraftandroid/provizadian/ui/CanvasWorkspace.kt) and [GalleryScreen.kt](file:///c:/Users/Admin/Downloads/ai/procraft-main/procraft-main/pro-vizadian/app/src/main/java/io/github/artcraftandroid/provizadian/ui/GalleryScreen.kt) so 7"–14.6" tablets (portrait, landscape, and split-screen) never clip buttons.
- Fixed instant tap picking on HSV Disc & Classic Square pickers, safe gradient stop sorting (`>= 2` stops), true vertex-by-vertex `POLYGON` selection tapping, right/left-handed preference persistence, and upgraded deprecated `TabRow` calls to `PrimaryTabRow` / `PrimaryScrollableTabRow`.

## Needs On-Device Runtime Verification
- No Android tablet or emulator was connected (`adb devices` empty); verify launch speed, touch/stylus feel, and S Pen behavior directly by sideloading `app/build/outputs/apk/release/app-release.apk` (`1.96 MB`).
