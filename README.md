<div align="center">

<img src="docs/assets/logo.png" alt="Pro Vizadian logo" width="140" />

# Pro Vizadian

### The Android tablet digital painting studio, built for the stylus.

[![Platform](https://img.shields.io/badge/Platform-Android%20Tablets%20(API%2026%2B)-0076FD?style=for-the-badge&logo=android&logoColor=white)](#-requirements)
[![Stack](https://img.shields.io/badge/Stack-Kotlin%20%2B%20Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](#-architecture)
[![Status](https://img.shields.io/badge/Status-In%20Testing-FF9F0A?style=for-the-badge)](#-testing--verification)
[![License](https://img.shields.io/badge/License-MIT-34C759?style=for-the-badge)](LICENSE)

**Draw, paint, and compose on a 7" to 14.6" Android tablet.**
Landscape or portrait, left- or right-handed, with a 9-mode stroke stabilizer that makes every line feel deliberate.

[Features](#-features) · [Quick start](#-quick-start) · [Architecture](#-architecture) · [Testing](#-testing--verification) · [Docs](#-documentation)

</div>

> [!IMPORTANT]
> **Release stage: In Testing.** Core engine math, file codecs, and APK packaging are verified. Real-tablet UI and stylus validation is still in progress. Read [Testing & Verification](#-testing--verification) before distributing a build.

---

## ✨ Why Pro Vizadian

| | |
|---|---|
| 🖊️ **Stylus-first** | Hardware probing, predicted input, palm rejection, pressure calibration, and barrel-button remapping. |
| 🎯 **Smooth, controllable strokes** | Nine stabilization modes with eleven tuning parameters, six presets, and per-brush overrides. |
| 🧱 **Real layers** | Groups, 13 blend modes, clipping and grayscale masks, alpha lock, and dirty-rect undo. |
| 🔌 **Open formats and plugins** | Spec-compliant OpenRaster (`.ora`) support and a sandboxed plugin system with Restricted Mode. |

---

## 🚀 Features

<details open>
<summary><b>🎨 Adaptive tablet workspace</b></summary>

- Full-screen studio canvas with a responsive top toolbar and collapsible popovers
- Adjustable brush size and opacity sliders
- Left- or right-handed sidebar toggle
- Dark and Light UI themes
- Floating reference window for sketches and photos while you paint

</details>

<details>
<summary><b>🪶 Nine-mode stroke stabilization engine</b></summary>

| Mode | Best for |
|---|---|
| Basic Smoothing | Quick, simple cleanup |
| Weighted Moving Average | Even, predictable lines |
| Exponential Smoothing | Responsive smoothing with low lag |
| One Euro Filter | Reducing jitter without losing speed |
| Kalman Filter | Steady lines from noisy input |
| Predictive Stroke | Cutting perceived latency |
| Pulled String | Pen-on-string style control |
| Lazy Brush | Precise curves with a drag-behind cursor |
| Bezier Curve | Clean, flowing arcs |

- **11 fine-tuning parameters:** `amount`, `smoothingStrength`, `strokeDelay`, `predictionAmount`, `inputSensitivity`, `minDistance`, `speedSensitivity`, `pressureSmoothing`, `tiltSmoothing`, `cornerPreservation`, `curveAccuracy`
- **6 presets:** `None` through `Maximum`, plus `Custom`
- Named custom profiles, per-brush overrides, and a zero-lag bypass

</details>

<details>
<summary><b>✍️ Stylus input and calibration</b></summary>

- `InputManager` hardware capability probing
- `MotionEventPredictor` and unbuffered historical batching
- Palm rejection using `FLAG_CANCELED` and touch major/minor thresholds
- Stylus-only drawing mode
- Hold-at-end **QuickShape** snapping (`Line`, `Arc`, `Circle`, `Ellipse`, `Rectangle`, `Triangle`, `Polyline`) with active-brush re-stamping and live edit handles
- Draggable **ColorDrop** with live horizontal threshold scrubbing and Reference Layer boundaries
- Magnifying **Loupe Eyedropper** and customizable 6-slot **QuickMenu** radial wheel via S Pen barrel button or sidebar Square Modifier pill
- Palm-safe gesture defaults (finger-hold eyedropper and 3-finger scrub clear off by default) with two-finger pinch/pan/rotate, 2-finger tap Undo, and 3-finger tap Redo
- Dual S Pen barrel button remapping
- Five-node pressure calibration curve

</details>

<details>
<summary><b>🖌️ Advanced brush studio</b></summary>

- 13 brush categories: Pencil, Ink, Technical Pen, Marker, Watercolor, Oil Paint, Acrylic, Airbrush, Texture, Pixel, Smudge, Erasers, and Custom
- Procedural and grain tip engine with color-filter reuse
- Live Brush Testing Pad
- Import of `.pvbrush`, `.gbr` (GIMP), and `.abr` (Photoshop) brushes

</details>

<details>
<summary><b>🗂️ Layers, color, adjustments, and selection</b></summary>

- Heap-bounded layers with groups, **Reference Layer** toggle, 13 blend modes, clipping and grayscale masks, and alpha lock
- Dirty-rect undo history
- Color tools: HSV Disc, Classic Square, Harmony, Value, Swatches (`.aco`, `.swatches`), Gradient Stop Editor, and Gradient Map
- Adjustments: HSB, Color Balance, fast O(W×H) Box Blur, Sharpen, and Noise
- `ColorDrop` flood fill
- Selection: Rectangle, Ellipse, Freehand, and Polygon
- Freeform Transform

</details>

<details>
<summary><b>📦 Formats and plugins</b></summary>

- **OpenRaster (`.ora`)** import and export, spec-compliant
- **Export** to `.png`, `.webp`, `.jpg`, `.pdf`, and `.svg` through Android `FileProvider`
- **Plugin Manager** with 10 categories, search, API checks, and crash isolation
- **Restricted Mode** blocks plugin network access
- Desktop `.dll` and `.so` plugins are never loaded

</details>

---

## 🖼️ Screenshots

<div align="center">

<!-- Add screenshots to docs/assets/ and uncomment:
<img src="docs/assets/screenshot-studio.png" alt="Studio workspace" width="80%" />
<img src="docs/assets/screenshot-brushes.png" alt="Brush studio" width="48%" />
<img src="docs/assets/screenshot-layers.png" alt="Layers panel" width="48%" />
-->

*Screenshots coming soon. Captured on a physical tablet.*

</div>

---

## ⚡ Quick start

### 📋 Requirements

- Android tablet running **Android 8.0 (API 26) or newer**
- A stylus is recommended. Touch input works, with palm rejection enabled.
- To build from source: **Android Studio** or the Android SDK, JDK 17, and the Gradle wrapper included in the repo

### 🔨 Build from source (Windows, offline)

```powershell
$env:ANDROID_HOME     = "C:\Users\<you>\AppData\Local\Android\Sdk"
$env:GRADLE_USER_HOME = "<repo>\.gradle-home"

Set-Location pro-vizadian
..\android\gradlew.bat --no-daemon --no-configuration-cache --offline `
  :app:testDebugUnitTest :app:assembleRelease `
  -x produceReleaseComposeMapping -x mergeReleaseComposeMapping
```

### 📲 Install a build

| Artifact | Path | Notes |
|---|---|---|
| **Release APK** | [`app/build/outputs/apk/release/app-release.apk`](app/build/outputs/apk/release/app-release.apk) | R8-minified, debug-signed for QA sideloading |
| **Debug APK** | [`app/build/outputs/apk/debug/app-debug.apk`](app/build/outputs/apk/debug/app-debug.apk) | Full logging, for development |

Sideload with:

```bash
adb install -r app-release.apk
```

Or copy the APK to the tablet and open it. Allow installs from your file manager when prompted.

---

## 🏗️ Architecture

```mermaid
flowchart TB
    UI["🎛️ UI layer<br/>Jetpack Compose · toolbars · panels · dialogs"]
    ENGINE["⚙️ Studio engine<br/>stabilizer · brushes · layers · selection · transforms"]
    INPUT["✍️ Input layer<br/>InputManager · MotionEventPredictor · palm rejection · calibration"]
    CANVAS["🖼️ Rendering<br/>hardware-accelerated Android Canvas · dirty-rect invalidation"]
    IO["📦 File codecs<br/>OpenRaster · PNG · WebP · JPG · PDF · SVG · brush and palette import"]
    PLUGINS["🔌 Plugin sandbox<br/>category filter · Restricted Mode · crash isolation"]

    INPUT --> ENGINE
    UI --> ENGINE
    ENGINE --> CANVAS
    ENGINE --> IO
    PLUGINS --> ENGINE
```

<details>
<summary><b>Project layout</b></summary>

```
pro-vizadian/
├── app/                  # Android application module (Kotlin, Compose)
├── docs/                 # Audit, compatibility, and performance docs
│   └── assets/           # Logo and screenshots
├── AUDIT_REPORT.md       # Code audit and bug-fix record
├── LICENSE
└── README.md
```

</details>

---

## 🧪 Testing & Verification

> **Stage badge:** `IN TESTING`. Automated JVM checks and APK packaging pass. Physical tablet QA is in progress.

| Check area | Status | Notes |
|---|:---:|---|
| 9-mode stabilizer and presets (`StudioEngineTest`) | ✅ Passed | Tremor smoothing, corner preservation, bypass, endpoint convergence |
| Stylus calibration and fallback math | ✅ Passed | Floor, ceiling, gain, and gamma mapping; no-pressure fallback |
| Brush catalog and JSON round-trip | ✅ Passed | 13 categories and `MiniJson` serialization |
| Color harmonies and gradient stops | ✅ Passed | HSV ↔ ARGB accuracy and gradient interpolation |
| OpenRaster (`.ora`) codec round-trip | ✅ Passed | Uncompressed `mimetype`, groups, opacity, visibility, blend modes |
| Plugin sandbox and Restricted Mode | ✅ Passed | Category filtering, permission blocking, Manga Halftone filter pass |
| QuickShape fitter and Reference `ColorDrop` tests | ✅ Passed | Geometry detection, live handle dragging, Reference boundaries, Alpha Lock |
| QuickMenu config and palm-safe stylus tests | ✅ Passed | 6-slot remapping, `MiniJson` round-trip, palm-safe gesture defaults |
| Release and debug APK, `zipalign`, `apksigner` | ✅ Passed | `12/12` JVM tests passed; release `2.01 MB`, debug `12.71 MB` |
| Android Lint (`lintVitalAnalyzeRelease`) | ⚠️ Skipped | Lint artifact not in the offline Gradle cache |
| Physical tablet launch and stylus UI QA | 🧪 In testing | Needs on-device testing with a stylus |

See [AUDIT_REPORT.md](AUDIT_REPORT.md) and [docs/testing-and-performance.md](docs/testing-and-performance.md) for audit notes and the bug fixes made during test preparation.

---

## 📚 Documentation

| Document | What's inside |
|---|---|
| [Technical audit and build bottleneck analysis](docs/technical-audit.md) | Build performance and architecture notes |
| [Plugin and format compatibility guide](docs/plugin-compatibility.md) | Supported formats and plugin API |
| [Testing and performance report](docs/testing-and-performance.md) | Test results and measurements |
| [Android code audit report](AUDIT_REPORT.md) | Bugs found and fixed |

---

## 🗺️ Roadmap

- [x] Core stabilization engine and presets
- [x] OpenRaster codec and export pipeline
- [x] Plugin Manager with sandboxing
- [x] Offline release build and signing
- [ ] Physical tablet QA across stylus models
- [ ] Lint pass with the full toolchain
- [ ] Public beta release

---

## 🤝 Contributing

Contributions are welcome. Before opening a pull request:

1. Run the unit tests: `:app:testDebugUnitTest`
2. Keep changes focused, and update `AUDIT_REPORT.md` if you fix a bug
3. For UI changes, include a short screen recording from a tablet if you can

Report bugs and feature requests in the issue tracker, with your tablet model and Android version.

---

## 📄 License

Pro Vizadian is released under the **MIT License**. See [LICENSE](LICENSE) for details.

<div align="center">

**Made for artists who take their tablet seriously.** ✏️

</div>
