# Pro Vizadian — Android Tablet Painting Studio

**Pro Vizadian** is a lightweight, tablet-exclusive digital painting application built with **Kotlin**, **Jetpack Compose**, and **hardware-accelerated Android Canvas** (`pro-vizadian/`).

It preserves the studio workspace layout, dark/light frosted aesthetic, brush library depth, 9-mode stroke stabilization engine, stylus diagnostics/calibration, layer stack, colour/gradient tools, OpenRaster (`.ora`)/WebP/PNG/JPEG/PDF/SVG support, and sandboxed plugin manager of the ProCraft tablet design—without the multi-minute Rust/NDK/`wgpu`/`wasmtime`/`cranelift` native build overhead.

## Key Features

- **Tablet-First Studio Workspace**: Landscape-primary canvas with collapsible popovers, `48dp` studio top bar, adjustable size/opacity sidebar sliders, left/right-handed sidebar toggle, Dark/Light UI toggle, and floating Reference window.
- **9-Mode Stroke Stabilization Engine**:
  1. Basic Smoothing
  2. Weighted Moving Average
  3. Exponential Smoothing
  4. One Euro Filter
  5. Kalman Filter
  6. Predictive Stroke Stabilization
  7. Pulled String Stabilization
  8. Lazy Brush
  9. Bezier Curve Smoothing
  Includes all **11 fine-tuning parameters**, **6 presets** (`None`–`Maximum`, `Custom`), named custom profiles, per-brush stabilization overrides, corner preservation, exact pen-up endpoint convergence, and instant bypass toggle.
- **Android Stylus Hardware & Calibration**: Probes `InputManager` / `InputDevice` / `MotionRange` (`AXIS_PRESSURE`, `AXIS_TILT`, `AXIS_ORIENTATION`, `AXIS_DISTANCE`, barrel buttons, S Pen heuristics), batches historical motion samples with `MotionEventPredictor` and unbuffered dispatch, applies palm rejection + Stylus-Only mode + 2-finger navigation/tap-undo, and calibrates pressure with floor/ceiling/gain/gamma + curve visualization.
- **Advanced Brush Studio**: 13 brush categories (Pencil, Ink, Technical Pen, Marker, Watercolor, Oil Paint, Acrylic, Airbrush, Texture, Pixel, Smudge, Erasers, Custom), procedural/textured tip generator, live Brush Testing Pad, duplicate/rename/delete/favorites, and JSON/legacy tip import (`.pvbrush`, `.gbr`, `.abr`).
- **Layers, Selection, Transform & Adjustments**: Unlimited heap-bounded `ARGB_8888` layers, layer groups, opacity, 13 Blend Modes, alpha lock, clipping masks, layer masks, ColorDrop flood fill, Eyedropper, Selection (Rectangle, Ellipse, Freehand, Polygon), Transform preview, plus HSB, Color Balance, Gaussian Blur, Sharpen, Noise, and **Gradient Map** adjustments.
- **Universal Formats & Sandboxed Plugins**: Lossless layered OpenRaster (`.ora`) import/export, `.png`/`.webp`/`.jpg`/`.pdf`/`.svg` export + `FileProvider` Share sheet, Adobe `.aco` / `.swatches` import, and a 10-category **Plugin Manager** with search, Restricted Mode network blocking, API version verification, and crash-isolated execution.

## Building & Testing Offline

```powershell
$env:ANDROID_HOME = "C:\Users\Admin\AppData\Local\Android\Sdk"
$env:GRADLE_USER_HOME = "<repo>\.gradle-home"
Set-Location pro-vizadian
..\android\gradlew.bat --no-daemon --no-configuration-cache --offline :app:testDebugUnitTest :app:assembleRelease -x produceReleaseComposeMapping -x mergeReleaseComposeMapping
```

Verified APK outputs:
- Release (minified with R8, debug-signed for immediate tablet sideloading): `app/build/outputs/apk/release/app-release.apk` (`2,057,005` bytes / `1.96 MB`)
- Debug: `app/build/outputs/apk/debug/app-debug.apk` (`12,945,953` bytes / `12.35 MB`)
