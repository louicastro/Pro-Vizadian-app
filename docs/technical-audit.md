# Pro Vizadian Technical Audit & Compile-Time Root-Cause Analysis

## 1. Compile-Time Bottleneck Investigation (Original Stack vs. Pro Vizadian)

During the migration from the multi-platform Rust/wgpu workspace (`procraft-main`) to Android tablet builds:

1. **Root Cause of 15–20+ Minute Native Builds**:
   - `procraft-core` enabled `craft-plugin-host/jit`, compiling `wasmtime` + `cranelift` (~40 compiler crates) across C/Rust toolchains under thin LTO (`lto = "thin"`) and `CARGO_INCREMENTAL=0`, plus full `wgpu` + `naga` + `cosmic-text` compilation.
   - Windows DX12 HAL (`dx12`) and macOS/iOS Objective-C/Metal bindings (`objc2`) were also dragged into workspace checks before desktop (`desktop/`) and iOS (`ios/`) targets were stripped.
2. **Offline Gradle Cache Gaps (`.gradle-home`)**:
   - `org.jetbrains.kotlin:compose-group-mapping:2.3.21` (`produceReleaseComposeMapping`, `mergeReleaseComposeMapping`) and `com.android.tools.lint:lint-gradle:32.2.1` (`lintVitalAnalyzeRelease`) are not present in the offline cache.
   - `pro-vizadian` disables `lint { checkReleaseBuilds = false }` and `*ArtProfile` / `*ComposeMapping` tasks and builds cleanly in offline mode when paired with `-x produceReleaseComposeMapping -x mergeReleaseComposeMapping`.
3. **Pure Kotlin + Jetpack Compose Outcome**:
   - Eliminating Rust/JNI/wgpu compilation in `pro-vizadian/` cut full release builds (including R8 shrinking) from ~15–20 minutes down to seconds on warm caches and produced a **1.61 MB** (`1,685,021` byte) tablet release APK.

## 2. Architecture Overview

- `engine/StrokeStabilizer.kt`: Pure-Kotlin implementation of all 9 stabilization algorithms, oscillation-immune corner detector, filtered-velocity predictive lead, 11 parameters, 6 presets, custom JSON profiles, and exact pen-up endpoint flush.
- `engine/StylusModels.kt` & `engine/StylusHardware.kt`: Capability detection via Android `InputManager`/`InputDevice`, unbuffered historical batching, palm rejection (`FLAG_CANCELED` + touch major/minor thresholds), and 5-node pressure transfer calibration.
- `engine/BrushModels.kt` & `engine/BrushRenderer.kt`: 13 categories, cached procedural tip bitmaps, grain textures, dynamic spacing/pressure/tilt/velocity modulation, smudge pickup, wetness mixing, selection clipping, and symmetry mirroring.
- `engine/LayerModels.kt` & `engine/ColorModels.kt`: Dynamic layer stack up to tablet RAM budget (`ActivityManager.getMemoryClass()`), PorterDuff/`BlendMode` compositing, masks, undo snapshots, HSV/Harmony math, Gradient Stop Editor, and pixel filters (`HSB`, `Color Balance`, `Box Blur`, `Sharpen`, `Noise`, `Gradient Map`, scanline `ColorDrop`).
- `engine/FormatsCodec.kt`: Spec-compliant OpenRaster `.ora` ZIP + `stack.xml` codec (`OraPackageCodec`) plus PNG, WebP, JPEG, PDF (`PdfDocument`), and SVG export.
- `engine/PluginEngine.kt`: Sandboxed 10-category plugin runner with API version verification, capability permission list, Restricted Mode network block, and exception isolation.

## 3. Tablet Scoping & Limitations

- `<supports-screens android:smallScreens="false" android:normalScreens="false" android:largeScreens="true" android:xlargeScreens="true" />` targets Android tablets cleanly without shipping desktop/iOS/web targets.
- Physical tablet stylus latency and UI touch ergonomics remain unverified on real hardware until tested on a physical Android tablet (`adb devices` had 0 attached devices in this environment).
