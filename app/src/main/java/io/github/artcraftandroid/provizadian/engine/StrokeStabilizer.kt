package io.github.artcraftandroid.provizadian.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class StabilizationMode(
    val displayName: String,
    val summary: String,
    val latencyProfile: String,
) {
    BASIC("Basic Smoothing", "Uniform spatial window averaging for clean sketching", "Ultra-low (~2 ms)"),
    WEIGHTED_MOVING_AVERAGE("Weighted Moving Avg", "Triangular-weighted history preserving fresh stylus velocity", "Low (~3 ms)"),
    EXPONENTIAL_SMOOTHING("Exponential Smoothing", "Smooth IIR damping with adjustable responsiveness", "Ultra-low (~1 ms)"),
    ONE_EURO("One Euro Filter", "Speed-adaptive low-pass cutoff: steady slowly, crisp rapidly", "Ultra-low (<2 ms)"),
    KALMAN("Kalman Filter", "Constant-velocity state estimator rejecting digitizer jitter", "Low (~3 ms)"),
    PREDICTIVE("Predictive Stroke", "Look-ahead velocity compensation reducing fast stroke drag", "Zero perceived lag"),
    PULLED_STRING("Pulled String", "Virtual taut cord dead-zone for razor-sharp ink & corners", "Controllable dead-zone"),
    LAZY_BRUSH("Lazy Brush", "Dual-radius magnetic leash with corner-snap release", "Medium (guided)"),
    BEZIER("Bezier Curve", "Real-time quadratic curve subdivision for fluid vector-like ink", "Low (~4 ms)"),
}

enum class StabilizationPreset(val displayName: String) {
    NONE("None"),
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    MAXIMUM("Maximum"),
    CUSTOM("Custom"),
}

data class StabilizationConfig(
    val enabled: Boolean = true,
    val mode: StabilizationMode = StabilizationMode.ONE_EURO,
    val preset: StabilizationPreset = StabilizationPreset.MEDIUM,
    val amount: Float = 0.45f,
    val smoothingStrength: Float = 0.45f,
    val strokeDelay: Float = 0.25f,
    val predictionAmount: Float = 0.20f,
    val inputSensitivity: Float = 0.70f,
    val minDistance: Float = 1.5f,
    val speedSensitivity: Float = 0.55f,
    val pressureSmoothing: Float = 0.30f,
    val tiltSmoothing: Float = 0.35f,
    val cornerPreservation: Float = 0.60f,
    val curveAccuracy: Float = 0.70f,
) {
    fun clamped(): StabilizationConfig = copy(
        amount = amount.coerceIn(0f, 1f),
        smoothingStrength = smoothingStrength.coerceIn(0f, 1f),
        strokeDelay = strokeDelay.coerceIn(0f, 1f),
        predictionAmount = predictionAmount.coerceIn(0f, 1f),
        inputSensitivity = inputSensitivity.coerceIn(0.05f, 1f),
        minDistance = minDistance.coerceIn(0f, 32f),
        speedSensitivity = speedSensitivity.coerceIn(0f, 1f),
        pressureSmoothing = pressureSmoothing.coerceIn(0f, 1f),
        tiltSmoothing = tiltSmoothing.coerceIn(0f, 1f),
        cornerPreservation = cornerPreservation.coerceIn(0f, 1f),
        curveAccuracy = curveAccuracy.coerceIn(0f, 1f),
    )

    fun toJson(): JsonMap = JsonMap().apply {
        put("enabled", enabled)
        put("mode", mode.name)
        put("preset", preset.name)
        put("amount", amount.toDouble())
        put("smoothingStrength", smoothingStrength.toDouble())
        put("strokeDelay", strokeDelay.toDouble())
        put("predictionAmount", predictionAmount.toDouble())
        put("inputSensitivity", inputSensitivity.toDouble())
        put("minDistance", minDistance.toDouble())
        put("speedSensitivity", speedSensitivity.toDouble())
        put("pressureSmoothing", pressureSmoothing.toDouble())
        put("tiltSmoothing", tiltSmoothing.toDouble())
        put("cornerPreservation", cornerPreservation.toDouble())
        put("curveAccuracy", curveAccuracy.toDouble())
    }

    companion object {
        fun forPreset(
            preset: StabilizationPreset,
            mode: StabilizationMode = StabilizationMode.ONE_EURO,
        ): StabilizationConfig = when (preset) {
            StabilizationPreset.NONE -> StabilizationConfig(
                enabled = false,
                mode = mode,
                preset = preset,
                amount = 0f,
                smoothingStrength = 0f,
                strokeDelay = 0f,
                predictionAmount = 0f,
                inputSensitivity = 1f,
                minDistance = 0f,
                speedSensitivity = 0.5f,
                pressureSmoothing = 0f,
                tiltSmoothing = 0f,
                cornerPreservation = 1f,
                curveAccuracy = 1f,
            )
            StabilizationPreset.LOW -> StabilizationConfig(
                enabled = true,
                mode = mode,
                preset = preset,
                amount = 0.22f,
                smoothingStrength = 0.20f,
                strokeDelay = 0.10f,
                predictionAmount = 0.20f,
                inputSensitivity = 0.85f,
                minDistance = 0.8f,
                speedSensitivity = 0.45f,
                pressureSmoothing = 0.15f,
                tiltSmoothing = 0.20f,
                cornerPreservation = 0.75f,
                curveAccuracy = 0.85f,
            )
            StabilizationPreset.MEDIUM -> StabilizationConfig(
                enabled = true,
                mode = mode,
                preset = preset,
                amount = 0.48f,
                smoothingStrength = 0.45f,
                strokeDelay = 0.25f,
                predictionAmount = 0.25f,
                inputSensitivity = 0.70f,
                minDistance = 1.6f,
                speedSensitivity = 0.55f,
                pressureSmoothing = 0.30f,
                tiltSmoothing = 0.35f,
                cornerPreservation = 0.60f,
                curveAccuracy = 0.72f,
            )
            StabilizationPreset.HIGH -> StabilizationConfig(
                enabled = true,
                mode = mode,
                preset = preset,
                amount = 0.75f,
                smoothingStrength = 0.72f,
                strokeDelay = 0.50f,
                predictionAmount = 0.30f,
                inputSensitivity = 0.55f,
                minDistance = 3.0f,
                speedSensitivity = 0.65f,
                pressureSmoothing = 0.50f,
                tiltSmoothing = 0.55f,
                cornerPreservation = 0.45f,
                curveAccuracy = 0.58f,
            )
            StabilizationPreset.MAXIMUM -> StabilizationConfig(
                enabled = true,
                mode = mode,
                preset = preset,
                amount = 0.96f,
                smoothingStrength = 0.92f,
                strokeDelay = 0.82f,
                predictionAmount = 0.38f,
                inputSensitivity = 0.35f,
                minDistance = 5.5f,
                speedSensitivity = 0.75f,
                pressureSmoothing = 0.72f,
                tiltSmoothing = 0.75f,
                cornerPreservation = 0.35f,
                curveAccuracy = 0.45f,
            )
            StabilizationPreset.CUSTOM -> StabilizationConfig(
                enabled = true,
                mode = mode,
                preset = StabilizationPreset.CUSTOM,
            )
        }

        fun fromJson(obj: JsonMap): StabilizationConfig {
            val mode = StabilizationMode.entries.firstOrNull {
                it.name == obj.optString("mode")
            } ?: StabilizationMode.ONE_EURO
            val preset = StabilizationPreset.entries.firstOrNull {
                it.name == obj.optString("preset")
            } ?: StabilizationPreset.CUSTOM
            return StabilizationConfig(
                enabled = obj.optBoolean("enabled", true),
                mode = mode,
                preset = preset,
                amount = obj.optDouble("amount", 0.48).toFloat(),
                smoothingStrength = obj.optDouble("smoothingStrength", 0.45).toFloat(),
                strokeDelay = obj.optDouble("strokeDelay", 0.25).toFloat(),
                predictionAmount = obj.optDouble("predictionAmount", 0.25).toFloat(),
                inputSensitivity = obj.optDouble("inputSensitivity", 0.70).toFloat(),
                minDistance = obj.optDouble("minDistance", 1.6).toFloat(),
                speedSensitivity = obj.optDouble("speedSensitivity", 0.55).toFloat(),
                pressureSmoothing = obj.optDouble("pressureSmoothing", 0.30).toFloat(),
                tiltSmoothing = obj.optDouble("tiltSmoothing", 0.35).toFloat(),
                cornerPreservation = obj.optDouble("cornerPreservation", 0.60).toFloat(),
                curveAccuracy = obj.optDouble("curveAccuracy", 0.72).toFloat(),
            ).clamped()
        }
    }
}

data class StabilizationProfile(
    val id: String,
    val name: String,
    val config: StabilizationConfig,
) {
    fun toJson(): JsonMap = JsonMap().apply {
        put("id", id)
        put("name", name)
        put("config", config.toJson())
    }

    companion object {
        fun fromJson(obj: JsonMap): StabilizationProfile = StabilizationProfile(
            id = obj.optString("id", "custom_${System.nanoTime()}"),
            name = obj.optString("name", "Custom Profile"),
            config = obj.optJsonMap("config")?.let { StabilizationConfig.fromJson(it) }
                ?: StabilizationConfig.forPreset(StabilizationPreset.MEDIUM),
        )

        fun serializeList(profiles: List<StabilizationProfile>): String =
            JsonList().apply { profiles.forEach { add(it.toJson()) } }.toString()

        fun deserializeList(json: String): List<StabilizationProfile> {
            if (json.isBlank()) return emptyList()
            val arr = MiniJson.parseList(json)
            return List(arr.size) { i -> fromJson(arr.getMap(i)) }
        }
    }
}

data class StrokeInputSample(
    val x: Float,
    val y: Float,
    val pressure: Float = 1f,
    val tiltX: Float = 0f,
    val tiltY: Float = 0f,
    val orientation: Float = 0f,
    val timeSec: Double = 0.0,
)

data class StabilizedPoint(
    val x: Float,
    val y: Float,
    val pressure: Float,
    val tiltX: Float,
    val tiltY: Float,
    val orientation: Float,
    val timeSec: Double,
    val isCorner: Boolean = false,
)

/**
 * Real-time 9-algorithm stroke stabilization processor with speed adaptation,
 * sharp-corner preservation, independent pressure/tilt filtering, and exact
 * endpoint convergence on pen lift.
 */
class StrokeStabilizer(initialConfig: StabilizationConfig = StabilizationConfig()) {

    var config: StabilizationConfig = initialConfig.clamped()
        set(value) {
            field = value.clamped()
        }

    private val rawWindow = ArrayDeque<StrokeInputSample>()
    private var lastRaw: StrokeInputSample? = null
    private var prevRaw: StrokeInputSample? = null
    private var lastOut: StabilizedPoint? = null
    private var lastTimeSec = 0.0
    private var lastTurnCross = 0f
    private var lastWasSharpFlip = false

    // Signal states
    private var smoothedPressure = 0.5f
    private var smoothedTiltX = 0f
    private var smoothedTiltY = 0f

    // One Euro internal low-pass states
    private var euroX = 0f
    private var euroY = 0f
    private var euroDx = 0f
    private var euroDy = 0f
    private var euroInit = false

    // 2D Constant-Velocity Kalman state [x, y, vx, vy] + 2x2 diagonal covariance approximation
    private var kalX = 0f
    private var kalY = 0f
    private var kalVx = 0f
    private var kalVy = 0f
    private var kalPosVar = 1f
    private var kalVelVar = 1f
    private var kalInit = false

    // Lazy / Pulled-string anchor
    private var anchorX = 0f
    private var anchorY = 0f
    private var anchorInit = false

    // Bezier state
    private var bezierP0: StabilizedPoint? = null
    private var bezierP1: StabilizedPoint? = null

    fun reset() {
        rawWindow.clear()
        lastRaw = null
        prevRaw = null
        lastOut = null
        lastTimeSec = 0.0
        lastTurnCross = 0f
        lastWasSharpFlip = false
        euroInit = false
        kalInit = false
        anchorInit = false
        bezierP0 = null
        bezierP1 = null
    }

    fun start(sample: StrokeInputSample): StabilizedPoint {
        reset()
        lastRaw = sample
        lastTimeSec = sample.timeSec
        smoothedPressure = sample.pressure.coerceIn(0.01f, 1f)
        smoothedTiltX = sample.tiltX
        smoothedTiltY = sample.tiltY
        anchorX = sample.x
        anchorY = sample.y
        anchorInit = true
        euroX = sample.x
        euroY = sample.y
        euroInit = true
        kalX = sample.x
        kalY = sample.y
        kalVx = 0f
        kalVy = 0f
        kalInit = true
        rawWindow.addLast(sample)

        val first = StabilizedPoint(
            x = sample.x,
            y = sample.y,
            pressure = smoothedPressure,
            tiltX = smoothedTiltX,
            tiltY = smoothedTiltY,
            orientation = sample.orientation,
            timeSec = sample.timeSec,
        )
        lastOut = first
        bezierP0 = first
        return first
    }

    fun process(sample: StrokeInputSample): List<StabilizedPoint> {
        val prevOut = lastOut ?: return listOf(start(sample))

        // Master bypass: zero filtering, raw stylus delivery
        if (!config.enabled || config.preset == StabilizationPreset.NONE || config.amount <= 0.001f) {
            val direct = StabilizedPoint(
                x = sample.x,
                y = sample.y,
                pressure = sample.pressure.coerceIn(0.01f, 1f),
                tiltX = sample.tiltX,
                tiltY = sample.tiltY,
                orientation = sample.orientation,
                timeSec = sample.timeSec,
            )
            lastRaw = sample
            lastOut = direct
            return listOf(direct)
        }

        val prevSample = lastRaw ?: sample
        val dist = hypot(sample.x - prevSample.x, sample.y - prevSample.y)

        // Minimum-distance gate weighted by inputSensitivity
        val effectiveMinDist = config.minDistance * (1.25f - 0.8f * config.inputSensitivity)
        if (dist < effectiveMinDist && abs(sample.pressure - prevSample.pressure) < 0.08f) {
            return emptyList()
        }

        val dt = (sample.timeSec - lastTimeSec).coerceIn(0.001, 0.25)
        lastTimeSec = sample.timeSec
        val speedPxPerSec = (dist / dt.toFloat()).coerceIn(0f, 8000f)

        // Independent pressure & tilt smoothing
        val pAlpha = (1f - config.pressureSmoothing * 0.85f).coerceIn(0.08f, 1f)
        val tAlpha = (1f - config.tiltSmoothing * 0.85f).coerceIn(0.08f, 1f)
        smoothedPressure += (sample.pressure.coerceIn(0.01f, 1f) - smoothedPressure) * pAlpha
        smoothedTiltX += (sample.tiltX - smoothedTiltX) * tAlpha
        smoothedTiltY += (sample.tiltY - smoothedTiltY) * tAlpha

        // Corner detection using angle between previous and incoming segments.
        // Reject alternating high-frequency micro-tremor so jitter is smoothed, while
        // genuine L-bends and hooks with sustained stroke arms snap crisply.
        var isCorner = false
        val pPrev = prevRaw
        if (pPrev != null && dist > 1.5f) {
            val ax = prevSample.x - pPrev.x
            val ay = prevSample.y - pPrev.y
            val bx = sample.x - prevSample.x
            val by = sample.y - prevSample.y
            val lenA = hypot(ax, ay)
            val lenB = hypot(bx, by)
            if (lenA > 4f && lenB > 4f) {
                val cosTheta = ((ax * bx + ay * by) / (lenA * lenB)).coerceIn(-1f, 1f)
                val turnDeg = acos(cosTheta) * (180.0 / PI)
                val cross = ax * by - ay * bx
                val alternatingFlip = (cross * lastTurnCross < 0f) && (lenA < 28f || lenB < 28f)
                val cornerThresholdDeg = 122.0 - 45.0 * config.cornerPreservation
                if (turnDeg >= cornerThresholdDeg && (!alternatingFlip || !lastWasSharpFlip) && (lenA >= 20f || lenB >= 20f || turnDeg >= 95.0)) {
                    isCorner = true
                }
                lastWasSharpFlip = alternatingFlip
                if (abs(cross) > 1e-2f) lastTurnCross = cross
            }
        }

        prevRaw = prevSample
        lastRaw = sample
        rawWindow.addLast(sample)
        val maxWindow = (3 + (config.amount * 13f + config.strokeDelay * 8f).toInt()).coerceIn(3, 24)
        while (rawWindow.size > maxWindow) {
            rawWindow.removeFirst()
        }

        // Fast corner snap keeps crisp ink corners & calligraphy hooks intact
        if (isCorner && config.cornerPreservation >= 0.45f) {
            val snapMix = (0.35f + 0.65f * config.cornerPreservation).coerceIn(0f, 1f)
            val sx = prevOut.x + (prevSample.x - prevOut.x) * snapMix
            val sy = prevOut.y + (prevSample.y - prevOut.y) * snapMix
            rawWindow.clear()
            rawWindow.addLast(sample)
            euroX = sx
            euroY = sy
            euroDx = 0f
            euroDy = 0f
            kalX = sx
            kalY = sy
            kalVx = 0f
            kalVy = 0f
            anchorX = sx
            anchorY = sy
            val cornerPt = StabilizedPoint(
                x = sx,
                y = sy,
                pressure = smoothedPressure,
                tiltX = smoothedTiltX,
                tiltY = smoothedTiltY,
                orientation = sample.orientation,
                timeSec = sample.timeSec,
                isCorner = true,
            )
            lastOut = cornerPt
            bezierP0 = cornerPt
            bezierP1 = null
            return listOf(cornerPt)
        }

        val strength = (0.15f + 0.85f * (config.amount * 0.65f + config.smoothingStrength * 0.35f))
            .coerceIn(0.05f, 0.99f)
        // High stroke speed reduces excessive lag proportionally to speedSensitivity
        val speedRelax = (speedPxPerSec / 2200f).coerceIn(0f, 1f) * config.speedSensitivity * 0.45f
        val effectiveStrength = (strength - speedRelax).coerceIn(0.05f, 0.97f)

        val result: List<StabilizedPoint> = when (config.mode) {
            StabilizationMode.BASIC -> {
                val (mx, my) = computeSimpleAverage(rawWindow)
                val outX = lerp(sample.x, mx, effectiveStrength)
                val outY = lerp(sample.y, my, effectiveStrength)
                listOf(makePoint(outX, outY, sample))
            }

            StabilizationMode.WEIGHTED_MOVING_AVERAGE -> {
                val (wx, wy) = computeWeightedAverage(rawWindow, effectiveStrength)
                listOf(makePoint(wx, wy, sample))
            }

            StabilizationMode.EXPONENTIAL_SMOOTHING -> {
                val delayFactor = 1f - 0.55f * config.strokeDelay
                val alpha = ((1f - effectiveStrength * 0.88f) * delayFactor).coerceIn(0.04f, 0.95f)
                val nx = prevOut.x + (sample.x - prevOut.x) * alpha
                val ny = prevOut.y + (sample.y - prevOut.y) * alpha
                listOf(makePoint(nx, ny, sample))
            }

            StabilizationMode.ONE_EURO -> {
                val (ox, oy) = stepOneEuro(sample.x, sample.y, dt.toFloat(), effectiveStrength)
                listOf(makePoint(ox, oy, sample))
            }

            StabilizationMode.KALMAN -> {
                val (kx, ky) = stepKalman(sample.x, sample.y, dt.toFloat(), effectiveStrength)
                listOf(makePoint(kx, ky, sample))
            }

            StabilizationMode.PREDICTIVE -> {
                val (ox, oy) = stepOneEuro(sample.x, sample.y, dt.toFloat(), effectiveStrength * 0.85f)
                val horizonSec = 0.008f + config.predictionAmount * 0.020f
                val maxLead = 16f * config.curveAccuracy
                // Lead along the filtered velocity (euroDx, euroDy) rather than raw noisy delta
                val leadX = (euroDx * horizonSec).coerceIn(-maxLead, maxLead)
                val leadY = (euroDy * horizonSec).coerceIn(-maxLead, maxLead)
                listOf(makePoint(ox + leadX * 0.45f, oy + leadY * 0.45f, sample))
            }

            StabilizationMode.PULLED_STRING -> {
                val cordLen = (4f + config.amount * 38f + config.strokeDelay * 24f) * (1f - speedRelax * 0.4f)
                val dx = sample.x - anchorX
                val dy = sample.y - anchorY
                val d = hypot(dx, dy)
                if (d <= cordLen) {
                    emptyList()
                } else {
                    val pull = d - cordLen
                    anchorX += (dx / d) * pull
                    anchorY += (dy / d) * pull
                    listOf(makePoint(anchorX, anchorY, sample))
                }
            }

            StabilizationMode.LAZY_BRUSH -> {
                val deadRadius = 6f + config.amount * 44f + config.strokeDelay * 18f
                val dx = sample.x - anchorX
                val dy = sample.y - anchorY
                val d = hypot(dx, dy)
                if (d <= deadRadius * 0.65f) {
                    emptyList()
                } else {
                    val ratio = ((d - deadRadius * 0.65f) / d).coerceIn(0.12f, 0.92f)
                    val ease = ratio * (1f - 0.35f * effectiveStrength)
                    anchorX += dx * ease
                    anchorY += dy * ease
                    listOf(makePoint(anchorX, anchorY, sample))
                }
            }

            StabilizationMode.BEZIER -> stepBezier(sample, effectiveStrength)
        }

        if (result.isNotEmpty()) {
            lastOut = result.last()
        }
        return result
    }

    /**
     * Flushes any held tail (e.g., Pulled String, Lazy Brush, or EMA lag) cleanly
     * toward the exact pen-up endpoint so strokes never look truncated or detached.
     */
    fun finish(): List<StabilizedPoint> {
        val tail = lastRaw ?: return emptyList()
        val prev = lastOut ?: return emptyList()
        if (!config.enabled || config.preset == StabilizationPreset.NONE) {
            return emptyList()
        }

        val out = ArrayList<StabilizedPoint>(4)
        val dist = hypot(tail.x - prev.x, tail.y - prev.y)
        if (dist > 0.75f) {
            val steps = (dist / 8f).toInt().coerceIn(1, 4)
            for (i in 1..steps) {
                val t = i.toFloat() / steps.toFloat()
                out += StabilizedPoint(
                    x = lerp(prev.x, tail.x, t),
                    y = lerp(prev.y, tail.y, t),
                    pressure = lerp(prev.pressure, tail.pressure.coerceIn(0.01f, 1f), t),
                    tiltX = lerp(prev.tiltX, tail.tiltX, t),
                    tiltY = lerp(prev.tiltY, tail.tiltY, t),
                    orientation = tail.orientation,
                    timeSec = tail.timeSec,
                )
            }
        }
        lastOut = out.lastOrNull() ?: prev
        return out
    }

    private fun makePoint(x: Float, y: Float, src: StrokeInputSample): StabilizedPoint =
        StabilizedPoint(
            x = x,
            y = y,
            pressure = smoothedPressure,
            tiltX = smoothedTiltX,
            tiltY = smoothedTiltY,
            orientation = src.orientation,
            timeSec = src.timeSec,
        )

    private fun computeSimpleAverage(win: ArrayDeque<StrokeInputSample>): Pair<Float, Float> {
        var sx = 0f
        var sy = 0f
        for (p in win) {
            sx += p.x
            sy += p.y
        }
        val n = max(1, win.size).toFloat()
        return (sx / n) to (sy / n)
    }

    private fun computeWeightedAverage(win: ArrayDeque<StrokeInputSample>, strength: Float): Pair<Float, Float> {
        var sx = 0f
        var sy = 0f
        var wSum = 0f
        val size = win.size
        win.forEachIndexed { idx, p ->
            // Higher curveAccuracy weights newer samples heavier; higher smoothing widens weight
            val recency = (idx + 1).toFloat() / size.toFloat()
            val w = recency * (0.4f + config.curveAccuracy * 1.6f) + (1f - strength) * 0.25f
            sx += p.x * w
            sy += p.y * w
            wSum += w
        }
        return if (wSum > 0f) (sx / wSum) to (sy / wSum) else win.last().x to win.last().y
    }

    private fun stepOneEuro(x: Float, y: Float, dt: Float, strength: Float): Pair<Float, Float> {
        if (!euroInit) {
            euroX = x
            euroY = y
            euroInit = true
            return x to y
        }
        val minCutoff = lerp(4.5f, 0.35f, strength)
        val beta = lerp(0.18f, 0.015f, config.smoothingStrength) * (0.5f + config.speedSensitivity)
        val dCutoff = 1.5f

        val dx = (x - euroX) / dt
        val dy = (y - euroY) / dt
        val alphaD = oneEuroAlpha(dCutoff, dt)
        euroDx += (dx - euroDx) * alphaD
        euroDy += (dy - euroDy) * alphaD

        val speed = hypot(euroDx, euroDy)
        val cutoff = minCutoff + beta * speed
        val alpha = oneEuroAlpha(cutoff, dt)
        euroX += (x - euroX) * alpha
        euroY += (y - euroY) * alpha
        return euroX to euroY
    }

    private fun oneEuroAlpha(cutoffHz: Float, dt: Float): Float {
        val tau = 1f / (2f * PI.toFloat() * cutoffHz.coerceAtLeast(0.05f))
        return (dt / (dt + tau)).coerceIn(0.02f, 0.99f)
    }

    private fun stepKalman(x: Float, y: Float, dt: Float, strength: Float): Pair<Float, Float> {
        if (!kalInit) {
            kalX = x
            kalY = y
            kalInit = true
            return x to y
        }
        // Process noise scales with curveAccuracy; measurement noise scales with strength^2
        val procQ = lerp(420f, 45f, strength) * (0.4f + config.curveAccuracy)
        val measR = lerp(0.5f, 36f, strength * strength)

        val predX = kalX + kalVx * dt
        val predY = kalY + kalVy * dt
        val predP = kalPosVar + procQ * dt

        val gain = predP / (predP + measR)
        val innovX = x - predX
        val innovY = y - predY

        kalX = predX + gain * innovX
        kalY = predY + gain * innovY
        val velGain = (gain / dt.coerceAtLeast(0.004f)) * 0.22f
        kalVx = (kalVx + velGain * innovX).coerceIn(-6000f, 6000f)
        kalVy = (kalVy + velGain * innovY).coerceIn(-6000f, 6000f)
        kalPosVar = ((1f - gain) * predP).coerceAtLeast(0.01f)
        return kalX to kalY
    }

    private fun stepBezier(sample: StrokeInputSample, strength: Float): List<StabilizedPoint> {
        val cur = makePoint(
            lerp(sample.x, lastOut?.x ?: sample.x, strength * 0.35f),
            lerp(sample.y, lastOut?.y ?: sample.y, strength * 0.35f),
            sample,
        )
        val p0 = bezierP0
        val p1 = bezierP1
        if (p0 == null) {
            bezierP0 = cur
            return listOf(cur)
        }
        if (p1 == null) {
            bezierP1 = cur
            return emptyList()
        }
        // Quadratic Bezier segment from midpoint(p0,p1) through p1 to midpoint(p1,cur)
        val midX = (p1.x + cur.x) * 0.5f
        val midY = (p1.y + cur.y) * 0.5f
        val segLen = hypot(midX - p0.x, midY - p0.y)
        val subSteps = (segLen / lerp(9f, 4f, config.curveAccuracy)).toInt().coerceIn(2, 6)
        val emitted = ArrayList<StabilizedPoint>(subSteps)
        for (i in 1..subSteps) {
            val t = i.toFloat() / subSteps.toFloat()
            val inv = 1f - t
            val bx = inv * inv * p0.x + 2f * inv * t * p1.x + t * t * midX
            val by = inv * inv * p0.y + 2f * inv * t * p1.y + t * t * midY
            emitted += StabilizedPoint(
                x = bx,
                y = by,
                pressure = lerp(p0.pressure, cur.pressure, t),
                tiltX = lerp(p0.tiltX, cur.tiltX, t),
                tiltY = lerp(p0.tiltY, cur.tiltY, t),
                orientation = cur.orientation,
                timeSec = cur.timeSec,
            )
        }
        bezierP0 = emitted.last()
        bezierP1 = cur
        return emitted
    }

    companion object {
        private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

        /** Diagnostic metric computing directional jitter reduction on any sample path. */
        fun pathRoughness(points: List<Pair<Float, Float>>): Float {
            if (points.size < 3) return 0f
            var totalCurvature = 0f
            for (i in 1 until points.size - 1) {
                val (x0, y0) = points[i - 1]
                val (x1, y1) = points[i]
                val (x2, y2) = points[i + 1]
                val ax = x1 - x0
                val ay = y1 - y0
                val bx = x2 - x1
                val by = y2 - y1
                val la = hypot(ax, ay)
                val lb = hypot(bx, by)
                if (la > 0.01f && lb > 0.01f) {
                    val dot = ((ax * bx + ay * by) / (la * lb)).coerceIn(-1f, 1f)
                    totalCurvature += acos(dot)
                }
            }
            return totalCurvature
        }
    }
}
