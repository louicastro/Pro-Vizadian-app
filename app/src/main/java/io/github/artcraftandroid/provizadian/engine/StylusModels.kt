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
    EYEDROPPER("Eyedropper"),
    ERASER_TOGGLE("Toggle Eraser"),
    UNDO("Undo"),
    BRUSH_SIZE_QUICK("Quick Menu"),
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
    val minPressureFloor: Float = 0.02f,
    val maxPressureCeiling: Float = 1.0f,
    val pressureGain: Float = 1.0f,
    val gamma: Float = 1.0f,
    val tiltStrength: Float = 1.0f,
    // 5 editable control points across X = [0.0, 0.25, 0.5, 0.75, 1.0]
    val curveNodesY: List<Float> = listOf(0.0f, 0.25f, 0.50f, 0.75f, 1.0f),
    val primaryButtonAction: StylusButtonAction = StylusButtonAction.EYEDROPPER,
    val secondaryButtonAction: StylusButtonAction = StylusButtonAction.ERASER_TOGGLE,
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

    companion object {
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
