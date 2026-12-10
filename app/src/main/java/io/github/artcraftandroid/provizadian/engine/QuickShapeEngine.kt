package io.github.artcraftandroid.provizadian.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class QuickShapeKind(val label: String) {
    LINE("Line"),
    ARC("Arc"),
    CIRCLE("Circle"),
    ELLIPSE("Ellipse"),
    RECTANGLE("Rectangle"),
    TRIANGLE("Triangle"),
    POLYLINE("Polyline"),
}

data class QuickShapePoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 0.75f,
    val tiltX: Float = 0f,
    val tiltY: Float = 0f,
    val timeSec: Double = 0.0,
)

data class QuickShapeHandle(
    val id: String,
    val label: String,
    val x: Float,
    val y: Float,
)

data class QuickShapeCandidate(
    val kind: QuickShapeKind,
    val handles: List<QuickShapeHandle>,
    val closed: Boolean,
)

/**
 * Pure Kotlin geometric stroke fitter and live handle editor for QuickShape.
 * Evaluates raw stylus strokes held steady at stroke completion, fits clean geometric
 * primitives (Line, Arc, Circle, Ellipse, Rectangle, Triangle, Polyline), supports
 * live handle dragging, and resamples strokes cleanly through [BrushRenderer].
 */
object QuickShapeFitter {

    fun analyze(rawPoints: List<QuickShapePoint>): List<QuickShapeCandidate> {
        if (rawPoints.size < 4) return emptyList()
        val totalLen = pathLength(rawPoints)
        if (totalLen < 18f) return emptyList()

        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (p in rawPoints) {
            minX = min(minX, p.x); maxX = max(maxX, p.x)
            minY = min(minY, p.y); maxY = max(maxY, p.y)
        }
        val diag = hypot(maxX - minX, maxY - minY).coerceAtLeast(1f)
        val first = rawPoints.first()
        val last = rawPoints.last()
        val endGap = hypot(last.x - first.x, last.y - first.y)

        // Detect closure via start/end proximity OR loop return near first segment
        var nearLoop = false
        if (rawPoints.size >= 10) {
            val headEnd = (rawPoints.size / 6).coerceAtLeast(2)
            val tailStart = (rawPoints.size * 5 / 6).coerceAtMost(rawPoints.size - 2)
            for (i in 0..headEnd) {
                for (j in tailStart until rawPoints.size) {
                    val d = hypot(rawPoints[j].x - rawPoints[i].x, rawPoints[j].y - rawPoints[i].y)
                    if (d <= max(24f, diag * 0.16f)) {
                        nearLoop = true
                        break
                    }
                }
                if (nearLoop) break
            }
        }
        val isClosed = (endGap <= max(32f, diag * 0.25f) || nearLoop) && totalLen > diag * 1.4f

        return if (isClosed) {
            analyzeClosed(rawPoints, diag)
        } else {
            analyzeOpen(rawPoints, diag)
        }
    }

    private fun analyzeOpen(points: List<QuickShapePoint>, diag: Float): List<QuickShapeCandidate> {
        val first = points.first()
        val last = points.last()
        val chordLen = hypot(last.x - first.x, last.y - first.y)

        val lineCand = QuickShapeCandidate(
            kind = QuickShapeKind.LINE,
            handles = listOf(
                QuickShapeHandle("p0", "Start", first.x, first.y),
                QuickShapeHandle("p1", "End", last.x, last.y),
            ),
            closed = false,
        )

        val maxPerp = points.maxOf { pointToSegmentDist(it.x, it.y, first.x, first.y, last.x, last.y) }
        val isLine = chordLen >= 20f && maxPerp <= max(10f, chordLen * 0.068f)

        // Quadratic Arc apex fit: pick point farthest from chord as apex B(0.5)
        var apex = points[points.size / 2]
        var bestChordDist = -1f
        for (i in 1 until points.lastIndex) {
            val d = pointToSegmentDist(points[i].x, points[i].y, first.x, first.y, last.x, last.y)
            if (d > bestChordDist) {
                bestChordDist = d
                apex = points[i]
            }
        }
        val arcCand = QuickShapeCandidate(
            kind = QuickShapeKind.ARC,
            handles = listOf(
                QuickShapeHandle("p0", "Start", first.x, first.y),
                QuickShapeHandle("apex", "Curve", apex.x, apex.y),
                QuickShapeHandle("p1", "End", last.x, last.y),
            ),
            closed = false,
        )

        val rdpTol = max(12f, diag * 0.055f)
        val simplified = mergeCloseVertices(rdpSimplify(points, rdpTol), minDist = max(14f, diag * 0.06f), closed = false)
        val polyCand = if (simplified.size >= 3) {
            QuickShapeCandidate(
                kind = QuickShapeKind.POLYLINE,
                handles = simplified.take(10).mapIndexed { i, p -> QuickShapeHandle("v$i", "Pt ${i + 1}", p.x, p.y) },
                closed = false,
            )
        } else null

        val arcOutline = previewOutlinePoints(arcCand)
        val arcRmse = meanDistanceToPolyline(points, arcOutline, closed = false)
        val polyRmse = if (polyCand != null) {
            meanDistanceToPolyline(points, previewOutlinePoints(polyCand), closed = false)
        } else Float.POSITIVE_INFINITY

        val result = mutableListOf<QuickShapeCandidate>()
        if (isLine) {
            result += lineCand
            result += arcCand
            if (polyCand != null) result += polyCand
        } else if (simplified.size <= 3 || arcRmse <= max(14f, diag * 0.075f) || arcRmse <= polyRmse * 1.12f) {
            result += arcCand
            if (polyCand != null) result += polyCand
            result += lineCand
        } else {
            if (polyCand != null) result += polyCand
            result += arcCand
            result += lineCand
        }
        return result
    }

    private fun analyzeClosed(points: List<QuickShapePoint>, diag: Float): List<QuickShapeCandidate> {
        val uniform = resampleLoopUniform(points, 64)
        var meanX = 0f
        var meanY = 0f
        for (p in uniform) {
            meanX += p.x; meanY += p.y
        }
        meanX /= uniform.size
        meanY /= uniform.size

        var cxx = 0f
        var cxy = 0f
        var cyy = 0f
        for (p in uniform) {
            val dx = p.x - meanX
            val dy = p.y - meanY
            cxx += dx * dx
            cxy += dx * dy
            cyy += dy * dy
        }
        val theta = 0.5f * atan2(2f * cxy, cxx - cyy)
        val cosT = cos(theta)
        val sinT = sin(theta)

        var minU = Float.POSITIVE_INFINITY
        var maxU = Float.NEGATIVE_INFINITY
        var minV = Float.POSITIVE_INFINITY
        var maxV = Float.NEGATIVE_INFINITY
        for (p in uniform) {
            val dx = p.x - meanX
            val dy = p.y - meanY
            val u = dx * cosT + dy * sinT
            val v = -dx * sinT + dy * cosT
            minU = min(minU, u); maxU = max(maxU, u)
            minV = min(minV, v); maxV = max(maxV, v)
        }

        val midU = (minU + maxU) * 0.5f
        val midV = (minV + maxV) * 0.5f
        val cx = meanX + midU * cosT - midV * sinT
        val cy = meanY + midU * sinT + midV * cosT
        val rx = ((maxU - minU) * 0.5f).coerceAtLeast(8f)
        val ry = ((maxV - minV) * 0.5f).coerceAtLeast(8f)
        val avgR = (rx + ry) * 0.5f
        val aspect = min(rx, ry) / max(rx, ry).coerceAtLeast(1f)

        val circleCand = QuickShapeCandidate(
            kind = QuickShapeKind.CIRCLE,
            handles = listOf(
                QuickShapeHandle("center", "Center", cx, cy),
                QuickShapeHandle("rim", "Radius", cx + cosT * avgR, cy + sinT * avgR),
            ),
            closed = true,
        )

        val ellipseCand = QuickShapeCandidate(
            kind = QuickShapeKind.ELLIPSE,
            handles = listOf(
                QuickShapeHandle("center", "Center", cx, cy),
                QuickShapeHandle("major", "Width", cx + cosT * rx, cy + sinT * rx),
                QuickShapeHandle("minor", "Height", cx - sinT * ry, cy + cosT * ry),
            ),
            closed = true,
        )

        fun fromUv(u: Float, v: Float): Pair<Float, Float> {
            val px = meanX + u * cosT - v * sinT
            val py = meanY + u * sinT + v * cosT
            return px to py
        }
        val r0 = fromUv(minU, minV)
        val r1 = fromUv(maxU, minV)
        val r2 = fromUv(maxU, maxV)
        val r3 = fromUv(minU, maxV)
        val rectCand = QuickShapeCandidate(
            kind = QuickShapeKind.RECTANGLE,
            handles = listOf(
                QuickShapeHandle("v0", "Corner 1", r0.first, r0.second),
                QuickShapeHandle("v1", "Corner 2", r1.first, r1.second),
                QuickShapeHandle("v2", "Corner 3", r2.first, r2.second),
                QuickShapeHandle("v3", "Corner 4", r3.first, r3.second),
            ),
            closed = true,
        )

        // Measure polygonal corner structure via closed RDP
        val openWithoutOverlap = points.dropLast(1).ifEmpty { points }
        val rdpVerts = mergeCloseVertices(
            rdpSimplify(openWithoutOverlap, max(12f, diag * 0.055f)),
            minDist = max(18f, diag * 0.09f),
            closed = true,
        )

        val triCand = if (rdpVerts.size == 3) {
            QuickShapeCandidate(
                kind = QuickShapeKind.TRIANGLE,
                handles = rdpVerts.mapIndexed { i, p -> QuickShapeHandle("v$i", "Corner ${i + 1}", p.x, p.y) },
                closed = true,
            )
        } else null

        val polyCand = if (rdpVerts.size in 3..8) {
            QuickShapeCandidate(
                kind = QuickShapeKind.POLYLINE,
                handles = rdpVerts.mapIndexed { i, p -> QuickShapeHandle("v$i", "Corner ${i + 1}", p.x, p.y) },
                closed = true,
            )
        } else null

        // Compare geometric fit errors
        val ellipseOutline = previewOutlinePoints(ellipseCand)
        val circleOutline = previewOutlinePoints(circleCand)
        val rectOutline = previewOutlinePoints(rectCand)

        val ellipseErr = meanDistanceToPolyline(uniform, ellipseOutline, closed = true)
        val circleErr = meanDistanceToPolyline(uniform, circleOutline, closed = true)
        val rectErr = meanDistanceToPolyline(uniform, rectOutline, closed = true)
        val triErr = if (triCand != null) meanDistanceToPolyline(uniform, previewOutlinePoints(triCand), closed = true) else Float.POSITIVE_INFINITY
        val polyErr = if (polyCand != null) meanDistanceToPolyline(uniform, previewOutlinePoints(polyCand), closed = true) else Float.POSITIVE_INFINITY

        val ordered = mutableListOf<QuickShapeCandidate>()
        when {
            triCand != null && triErr <= ellipseErr * 0.85f && triErr <= max(18f, diag * 0.08f) -> {
                ordered += triCand
                if (polyCand != null) ordered += polyCand
                ordered += rectCand
                ordered += ellipseCand
                ordered += circleCand
            }
            rectErr <= ellipseErr * 0.90f && rectErr <= max(20f, diag * 0.085f) -> {
                ordered += rectCand
                if (polyCand != null) ordered += polyCand
                ordered += ellipseCand
                ordered += circleCand
            }
            polyCand != null && polyErr <= ellipseErr * 0.72f && rdpVerts.size in 5..7 -> {
                ordered += polyCand
                ordered += rectCand
                ordered += ellipseCand
                ordered += circleCand
            }
            aspect >= 0.80f && circleErr <= ellipseErr * 1.45f -> {
                ordered += circleCand
                ordered += ellipseCand
                ordered += rectCand
                if (polyCand != null) ordered += polyCand
            }
            else -> {
                ordered += ellipseCand
                ordered += circleCand
                ordered += rectCand
                if (polyCand != null) ordered += polyCand
            }
        }
        return ordered.distinctBy { it.kind }
    }

    /** Applies an interactive handle drag while preserving geometric constraints cleanly. */
    fun moveHandle(
        candidate: QuickShapeCandidate,
        handleIndex: Int,
        newX: Float,
        newY: Float,
    ): QuickShapeCandidate {
        if (handleIndex !in candidate.handles.indices) return candidate
        val h = candidate.handles.toMutableList()
        val moved = h[handleIndex]

        return when (candidate.kind) {
            QuickShapeKind.CIRCLE -> {
                if (moved.id == "center" && h.size >= 2) {
                    val dx = newX - moved.x
                    val dy = newY - moved.y
                    h[0] = moved.copy(x = newX, y = newY)
                    h[1] = h[1].copy(x = h[1].x + dx, y = h[1].y + dy)
                } else {
                    h[handleIndex] = moved.copy(x = newX, y = newY)
                }
                candidate.copy(handles = h)
            }
            QuickShapeKind.ELLIPSE -> {
                if (moved.id == "center" && h.size >= 3) {
                    val dx = newX - moved.x
                    val dy = newY - moved.y
                    for (i in h.indices) {
                        h[i] = h[i].copy(x = h[i].x + dx, y = h[i].y + dy)
                    }
                } else if (moved.id == "major" && h.size >= 3) {
                    val cx = h[0].x; val cy = h[0].y
                    val ry = hypot(h[2].x - cx, h[2].y - cy).coerceAtLeast(6f)
                    h[1] = moved.copy(x = newX, y = newY)
                    val ang = atan2(newY - cy, newX - cx)
                    // Keep minor axis orthogonal to updated major axis
                    h[2] = h[2].copy(x = cx - sin(ang) * ry, y = cy + cos(ang) * ry)
                } else if (moved.id == "minor" && h.size >= 3) {
                    val cx = h[0].x; val cy = h[0].y
                    val majDx = h[1].x - cx
                    val majDy = h[1].y - cy
                    val majLen = hypot(majDx, majDy).coerceAtLeast(1f)
                    val nx = -majDy / majLen
                    val ny = majDx / majLen
                    val signedRy = ((newX - cx) * nx + (newY - cy) * ny)
                    val clampedRy = if (abs(signedRy) < 6f) (if (signedRy >= 0f) 6f else -6f) else signedRy
                    h[2] = moved.copy(x = cx + nx * clampedRy, y = cy + ny * clampedRy)
                }
                candidate.copy(handles = h)
            }
            QuickShapeKind.RECTANGLE -> {
                if (h.size == 4) {
                    val oppIdx = (handleIndex + 2) % 4
                    val prevIdx = (handleIndex + 3) % 4
                    val nextIdx = (handleIndex + 1) % 4
                    val opp = h[oppIdx]
                    val prev = h[prevIdx]
                    val next = h[nextIdx]
                    // Project onto current edge directions anchored at opposite corner so 90° corners hold
                    var ux = next.x - opp.x
                    var uy = next.y - opp.y
                    var uLen = hypot(ux, uy)
                    var vx = prev.x - opp.x
                    var vy = prev.y - opp.y
                    var vLen = hypot(vx, vy)
                    if (uLen > 4f && vLen > 4f) {
                        ux /= uLen; uy /= uLen
                        vx = -uy; vy = ux
                        val dx = newX - opp.x
                        val dy = newY - opp.y
                        val projU = dx * ux + dy * uy
                        val projV = dx * vx + dy * vy
                        h[handleIndex] = moved.copy(x = opp.x + ux * projU + vx * projV, y = opp.y + uy * projU + vy * projV)
                        h[nextIdx] = next.copy(x = opp.x + ux * projU, y = opp.y + uy * projU)
                        h[prevIdx] = prev.copy(x = opp.x + vx * projV, y = opp.y + vy * projV)
                    } else {
                        h[handleIndex] = moved.copy(x = newX, y = newY)
                    }
                    candidate.copy(handles = h)
                } else {
                    h[handleIndex] = moved.copy(x = newX, y = newY)
                    candidate.copy(handles = h)
                }
            }
            else -> {
                h[handleIndex] = moved.copy(x = newX, y = newY)
                candidate.copy(handles = h)
            }
        }
    }

    /** Lightweight outline vertices for guide overlay rendering (in document coordinates). */
    fun previewOutlinePoints(candidate: QuickShapeCandidate): List<Pair<Float, Float>> {
        val h = candidate.handles
        return when (candidate.kind) {
            QuickShapeKind.LINE -> h.map { it.x to it.y }
            QuickShapeKind.ARC -> {
                if (h.size < 3) return h.map { it.x to it.y }
                val p0 = h[0]; val apex = h[1]; val p2 = h[2]
                val ctrlX = 2f * apex.x - 0.5f * (p0.x + p2.x)
                val ctrlY = 2f * apex.y - 0.5f * (p0.y + p2.y)
                (0..36).map { i ->
                    val t = i / 36f
                    val u = 1f - t
                    val x = u * u * p0.x + 2f * u * t * ctrlX + t * t * p2.x
                    val y = u * u * p0.y + 2f * u * t * ctrlY + t * t * p2.y
                    x to y
                }
            }
            QuickShapeKind.CIRCLE -> {
                if (h.size < 2) return emptyList()
                val cx = h[0].x; val cy = h[0].y
                val r = hypot(h[1].x - cx, h[1].y - cy).coerceAtLeast(4f)
                (0 until 64).map { i ->
                    val a = (i / 64f) * (2f * PI.toFloat())
                    (cx + cos(a) * r) to (cy + sin(a) * r)
                }
            }
            QuickShapeKind.ELLIPSE -> {
                if (h.size < 3) return emptyList()
                val cx = h[0].x; val cy = h[0].y
                val rx = hypot(h[1].x - cx, h[1].y - cy).coerceAtLeast(4f)
                val ry = hypot(h[2].x - cx, h[2].y - cy).coerceAtLeast(4f)
                val ang = atan2(h[1].y - cy, h[1].x - cx)
                val cosA = cos(ang); val sinA = sin(ang)
                (0 until 72).map { i ->
                    val t = (i / 72f) * (2f * PI.toFloat())
                    val lx = cos(t) * rx
                    val ly = sin(t) * ry
                    (cx + lx * cosA - ly * sinA) to (cy + lx * sinA + ly * cosA)
                }
            }
            QuickShapeKind.RECTANGLE, QuickShapeKind.TRIANGLE, QuickShapeKind.POLYLINE -> {
                h.map { it.x to it.y }
            }
        }
    }

    /** Generates dense equidistant [StabilizedPoint] samples so any brush preset stamps cleanly. */
    fun samplePointsForBrush(
        candidate: QuickShapeCandidate,
        pressure: Float = 0.78f,
        tiltX: Float = 0f,
        tiltY: Float = 0f,
        stepPx: Float = 3.5f,
    ): List<StabilizedPoint> {
        val outline = previewOutlinePoints(candidate)
        if (outline.size < 2) return emptyList()
        val ring = if (candidate.closed) outline + outline.first() else outline
        val step = stepPx.coerceIn(1.5f, 12f)
        val out = ArrayList<StabilizedPoint>(128)
        var tCursor = 0.0

        val pStart = ring.first()
        out += StabilizedPoint(
            x = pStart.first,
            y = pStart.second,
            pressure = pressure,
            tiltX = tiltX,
            tiltY = tiltY,
            orientation = 0f,
            timeSec = tCursor,
        )

        for (i in 0 until ring.lastIndex) {
            val (ax, ay) = ring[i]
            val (bx, by) = ring[i + 1]
            val dist = hypot(bx - ax, by - ay)
            val steps = max(1, (dist / step).roundToInt())
            for (k in 1..steps) {
                val frac = k.toFloat() / steps.toFloat()
                tCursor += 0.002
                out += StabilizedPoint(
                    x = ax + (bx - ax) * frac,
                    y = ay + (by - ay) * frac,
                    pressure = pressure,
                    tiltX = tiltX,
                    tiltY = tiltY,
                    orientation = 0f,
                    timeSec = tCursor,
                )
            }
        }
        return out
    }

    private fun pathLength(pts: List<QuickShapePoint>): Float {
        var total = 0f
        for (i in 1 until pts.size) {
            total += hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
        }
        return total
    }

    private fun pointToSegmentDist(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-6f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0f, 1f)
        return hypot(px - (ax + dx * t), py - (ay + dy * t))
    }

    private fun rdpSimplify(pts: List<QuickShapePoint>, epsilon: Float): List<QuickShapePoint> {
        if (pts.size <= 2) return pts
        var maxDist = -1f
        var maxIdx = 0
        val start = pts.first()
        val end = pts.last()
        for (i in 1 until pts.lastIndex) {
            val d = pointToSegmentDist(pts[i].x, pts[i].y, start.x, start.y, end.x, end.y)
            if (d > maxDist) {
                maxDist = d
                maxIdx = i
            }
        }
        return if (maxDist > epsilon) {
            val left = rdpSimplify(pts.subList(0, maxIdx + 1), epsilon)
            val right = rdpSimplify(pts.subList(maxIdx, pts.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }

    private fun mergeCloseVertices(pts: List<QuickShapePoint>, minDist: Float, closed: Boolean): List<QuickShapePoint> {
        if (pts.size <= 2) return pts
        val out = mutableListOf<QuickShapePoint>()
        for (p in pts) {
            if (out.isEmpty() || hypot(p.x - out.last().x, p.y - out.last().y) >= minDist) {
                out += p
            }
        }
        if (closed && out.size > 3 && hypot(out.first().x - out.last().x, out.first().y - out.last().y) < minDist) {
            out.removeAt(out.lastIndex)
        }
        return out
    }

    private fun resampleLoopUniform(pts: List<QuickShapePoint>, count: Int): List<QuickShapePoint> {
        val loop = pts + pts.first()
        val cumDist = FloatArray(loop.size)
        for (i in 1 until loop.size) {
            cumDist[i] = cumDist[i - 1] + hypot(loop[i].x - loop[i - 1].x, loop[i].y - loop[i - 1].y)
        }
        val total = cumDist.last().coerceAtLeast(1f)
        val out = ArrayList<QuickShapePoint>(count)
        var seg = 0
        for (k in 0 until count) {
            val target = (k.toFloat() / count) * total
            while (seg + 1 < cumDist.lastIndex && cumDist[seg + 1] < target) seg++
            val segLen = (cumDist[seg + 1] - cumDist[seg]).coerceAtLeast(1e-4f)
            val frac = ((target - cumDist[seg]) / segLen).coerceIn(0f, 1f)
            val a = loop[seg]
            val b = loop[seg + 1]
            out += a.copy(
                x = a.x + (b.x - a.x) * frac,
                y = a.y + (b.y - a.y) * frac,
            )
        }
        return out
    }

    private fun meanDistanceToPolyline(pts: List<QuickShapePoint>, outline: List<Pair<Float, Float>>, closed: Boolean): Float {
        if (outline.size < 2 || pts.isEmpty()) return Float.POSITIVE_INFINITY
        val poly = if (closed) outline + outline.first() else outline
        var sum = 0f
        for (p in pts) {
            var best = Float.POSITIVE_INFINITY
            for (i in 0 until poly.lastIndex) {
                val d = pointToSegmentDist(p.x, p.y, poly[i].first, poly[i].second, poly[i + 1].first, poly[i + 1].second)
                if (d < best) best = d
            }
            sum += best
        }
        return sum / pts.size
    }
}
