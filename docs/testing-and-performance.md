# Pro Vizadian Testing, Verification & Performance Summary

## 1. Automated Unit Tests (`StudioEngineTest.kt`)

Executed offline via:
```powershell
gradle.bat --no-daemon --no-configuration-cache --offline :app:testDebugUnitTest :app:assembleRelease -x produceReleaseComposeMapping -x mergeReleaseComposeMapping
```

All **9/9 JVM JUnit tests** passed (`0 failed`, `0 skipped`):
1. `allNineStabilizationModesReduceHighFrequencyJitterAndReachEndpoint` — verifies all 9 modes (`BASIC`, `WEIGHTED_MOVING_AVERAGE`, `EXPONENTIAL_SMOOTHING`, `ONE_EURO`, `KALMAN`, `PREDICTIVE`, `PULLED_STRING`, `LAZY_BRUSH`, `BEZIER`) reduce tremor path curvature relative to raw noisy input and converge to `< 3px` of the final pen-up coordinate.
2. `stabilizationBypassReturnsExactUnmodifiedPoints` — confirms disabling stabilization delivers raw coordinates with zero smoothing delay.
3. `stabilizationCornerPreservationDetectsSharp90DegreeTurn` — verifies crisp 90° bend snapping sets `isCorner = true`.
4. `stabilizationProfilesSerializeAndRoundTrip` — verifies custom named profile JSON round-trip via `MiniJson`.
5. `stylusCalibrationAppliesFloorCeilingGainGammaAndGracefulNoPressureFallback` — verifies calibration math and graceful fallback to `1.0f` when `hardwareSupportsPressure = false`.
6. `brushCatalogCoversAll13CategoriesAndSerializesCleanly` — verifies built-in brush presets and JSON round-trip.
7. `colorMathAndGradientStopsInterpolateAccurately` — verifies HSV ↔ ARGB conversions, Triadic harmonies, and gradient stop linear RGB interpolation.
8. `openRasterOraRoundTripPreservesLayersOpacityVisibilityAndBlendModes` — verifies ZIP `mimetype` (`STORED`), `stack.xml` layer groups, opacity (`0.65f`), visibility (`false`), and blend modes (`MULTIPLY`, `OVERLAY`) across encode → decode.
9. `pluginSandboxFiltersCategoriesEnforcesRestrictedModeAndExecutesFiltersSafely` — verifies 10-item plugin catalog category filtering, Restricted Mode network permission blocking, and live Manga Halftone pixel transformation.

## 2. APK Packaging Verification

- `assembleDebug` -> `pro-vizadian/app/build/outputs/apk/debug/app-debug.apk` (**12,945,953 bytes / 12.35 MB**), `zipalign -c 4` exit code `0`.
- `assembleRelease` -> `pro-vizadian/app/build/outputs/apk/release/app-release.apk` (**2,057,005 bytes / 1.96 MB**, R8 minified, debug-signed for immediate QA sideloading), `zipalign -c 4` exit code `0`, `apksigner verify` exit code `0`.

## 3. Environment Constraints & Pending On-Device Validation

- `adb devices` showed **no connected physical Android tablet or emulator** in this environment; frame-time profiling, S Pen 240Hz pressure telemetry, and multi-touch gesture feel on an 11–14" tablet require manual sideload testing with `app-release.apk`.
- Offline cache lacks `lint-gradle:32.2.1` and `compose-group-mapping:2.3.21`, so Gradle Lint static reports were skipped in offline mode (`lint.checkReleaseBuilds = false`).
