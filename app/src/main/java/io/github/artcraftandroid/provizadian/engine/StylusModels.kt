package io.github.artcraftandroid.provizadian.engine

import kotlin.math.pow

enum class PointerToolKind {
    STYLUS,
    FINGER,
    MOUSE,
    ERASER_TIP,
    UNKNOWN,
}

enum class StylusButtonAction(val label: String) {
    NONE("Disabled"),
    QUICK_MENU("QuickMenu"),
    EYEDROPPER("Loupe Eyedropper"),
    ERASER_TOGGLE("Toggle Eraser"),
    UNDO("Undo"),
    REDO("Redo"),
    CLEAR_LAYER("Clear Layer"),
    BRUSH_SIZE_QUICK("Brush Library"),
}

data class StylusHardwareInfo(
    val detectedStylusDevice: Boolean = false,
    val deviceName: String = "Generic Digitizer",
    val supportsPressure: Boolean = false,
    val supportsTilt: Boolean = false,
    val supportsOrientation: Boolean = false,
    val supportsHoverDistance: Boolean = false,
    val supportsStylusButtons: Boolean = false,
    val maxPressureObserved: Float = 1f,
    val pressureResolution: Float = 0f,
    val tiltRangeRad: Float = 0f,
    val vendorId: Int = 0,
    val productId: Int = 0,
    val isSamsungSPenLikely: Boolean = false,
)

data class StylusTelemetrySnapshot(
    val lastTool: PointerToolKind = PointerToolKind.UNKNOWN,
    val rawPressure: Float = 0f,
    val calibratedPressure: Float = 0f,
    val tiltDeg: Float = 0f,
    val orientationDeg: Float = 0f,
    val hoverDistanceMm: Float = 0f,
    val buttonStateMask: Int = 0,
    val sampledHz: Int = 0,
    val sampleCount: Long = 0L,
    val peakRawPressure: Float = 0f,
)

data class StylusCalibrationConfig(
    val pressureSensitivityEnabled: Boolean = true,
    val tiltSensitivityEnabled: Boolean = true,
    val stylusOnlyDrawing: Boolean = false,
    val fingerNavigationEnabled: Boolean = true,
    val palmRejectionStrict: Boolean = true,
    // Palm-safe gesture defaults: finger-hold eyedropper & 3-finger scrub clear stay OFF by default
    val fingerHoldEyedropperEnabled: Boolean = false,
    val threeFingerScrubClearEnabled: Boolean = false,
    val twoFingerTapUndoEnabled: Boolean = true,
    val threeFingerTapRedoEnabled: Boolean = true,
    val quickShapeEnabled: Boolean = true,
    val quickShapeHoldDelayMs: Int = 380,
    val minPressureFloor: Float = 0.02f,
    val maxPressureCeiling: Float = 1.0f,
    val pressureGain: Float = 1.0f,
    val gamma: Float = 1.0f,
    val tiltStrength: Float = 1.0f,
    // 5 editable control points across X = [0.0, 0.25, 0.5, 0.75, 1.0]
    val curveNodesY: List<Float> = listOf(0.0f, 0.25f, 0.50f, 0.75f, 1.0f),
    val primaryButtonAction: StylusButtonAction = StylusButtonAction.QUICK_MENU,
    val secondaryButtonAction: StylusButtonAction = StylusButtonAction.EYEDROPPER,
) {
    /** Applies floor/ceiling normalization, gain, gamma, and 5-node transfer curve. */
    fun calibratePressure(raw: Float, hardwareSupportsPressure: Boolean): Float {
        if (!pressureSensitivityEnabled || !hardwareSupportsPressure) return 1.0f
        val floor = minPressureFloor.coerceIn(0f, 0.45f)
        val ceiling = maxPressureCeiling.coerceIn(floor + 0.1f, 1f)
        val normalized = ((raw - floor) / (ceiling - floor)).coerceIn(0f, 1f)
        val gained = (normalized * pressureGain.coerceIn(0.4f, 2.5f)).coerceIn(0f, 1f)
        val gammaAdj = gained.pow(gamma.coerceIn(0.35f, 2.5f)).coerceIn(0f, 1f)
        return evaluatePiecewiseCurve(gammaAdj, curveNodesY).coerceIn(0.01f, 1f)
    }

    fun toJson(): JsonMap = JsonMap().apply {
        put("pressureSensitivityEnabled", pressureSensitivityEnabled)
        put("tiltSensitivityEnabled", tiltSensitivityEnabled)
        put("stylusOnlyDrawing", stylusOnlyDrawing)
        put("fingerNavigationEnabled", fingerNavigationEnabled)
        put("palmRejectionStrict", palmRejectionStrict)
        put("fingerHoldEyedropperEnabled", fingerHoldEyedropperEnabled)
        put("threeFingerScrubClearEnabled", threeFingerScrubClearEnabled)
        put("twoFingerTapUndoEnabled", twoFingerTapUndoEnabled)
        put("threeFingerTapRedoEnabled", threeFingerTapRedoEnabled)
        put("quickShapeEnabled", quickShapeEnabled)
        put("quickShapeHoldDelayMs", quickShapeHoldDelayMs)
        put("minPressureFloor", minPressureFloor.toDouble())
        put("maxPressureCeiling", maxPressureCeiling.toDouble())
        put("pressureGain", pressureGain.toDouble())
        put("gamma", gamma.toDouble())
        put("tiltStrength", tiltStrength.toDouble())
        put("primaryButtonAction", primaryButtonAction.name)
        put("secondaryButtonAction", secondaryButtonAction.name)
    }

    companion object {
        fun fromJson(raw: String): StylusCalibrationConfig {
            if (raw.isBlank()) return StylusCalibrationConfig()
            return runCatching {
                val m = MiniJson.parseMap(raw)
                val pAct = m.optString("primaryButtonAction", StylusButtonAction.QUICK_MENU.name)
                val sAct = m.optString("secondaryButtonAction", StylusButtonAction.EYEDROPPER.name)
                StylusCalibrationConfig(
                    pressureSensitivityEnabled = m.optBoolean("pressureSensitivityEnabled", true),
                    tiltSensitivityEnabled = m.optBoolean("tiltSensitivityEnabled", true),
                    stylusOnlyDrawing = m.optBoolean("stylusOnlyDrawing", false),
                    fingerNavigationEnabled = m.optBoolean("fingerNavigationEnabled", true),
                    palmRejectionStrict = m.optBoolean("palmRejectionStrict", true),
                    fingerHoldEyedropperEnabled = m.optBoolean("fingerHoldEyedropperEnabled", false),
                    threeFingerScrubClearEnabled = m.optBoolean("threeFingerScrubClearEnabled", false),
                    twoFingerTapUndoEnabled = m.optBoolean("twoFingerTapUndoEnabled", true),
                    threeFingerTapRedoEnabled = m.optBoolean("threeFingerTapRedoEnabled", true),
                    quickShapeEnabled = m.optBoolean("quickShapeEnabled", true),
                    quickShapeHoldDelayMs = m.optInt("quickShapeHoldDelayMs", 380).coerceIn(220, 800),
                    minPressureFloor = m.optDouble("minPressureFloor", 0.02).toFloat().coerceIn(0f, 0.45f),
                    maxPressureCeiling = m.optDouble("maxPressureCeiling", 1.0).toFloat().coerceIn(0.5f, 1f),
                    pressureGain = m.optDouble("pressureGain", 1.0).toFloat().coerceIn(0.4f, 2.5f),
                    gamma = m.optDouble("gamma", 1.0).toFloat().coerceIn(0.35f, 2.5f),
                    tiltStrength = m.optDouble("tiltStrength", 1.0).toFloat().coerceIn(0f, 2f),
                    primaryButtonAction = StylusButtonAction.entries.firstOrNull { it.name == pAct } ?: StylusButtonAction.QUICK_MENU,
                    secondaryButtonAction = StylusButtonAction.entries.firstOrNull { it.name == sAct } ?: StylusButtonAction.EYEDROPPER,
                )
            }.getOrDefault(StylusCalibrationConfig())
        }

        fun evaluatePiecewiseCurve(x: Float, nodes: List<Float>): Float {
            if (nodes.size < 2) return x.coerceIn(0f, 1f)
            val t = x.coerceIn(0f, 1f) * (nodes.size - 1)
            val idx = t.toInt().coerceIn(0, nodes.size - 2)
            val frac = t - idx
            val y0 = nodes[idx].coerceIn(0f, 1f)
            val y1 = nodes[idx + 1].coerceIn(0f, 1f)
            return y0 + (y1 - y0) * frac
        }
    }
}
