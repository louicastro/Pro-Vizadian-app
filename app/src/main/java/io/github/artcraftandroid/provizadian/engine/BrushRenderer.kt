package io.github.artcraftandroid.provizadian.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.util.LruCache
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Hardware-friendly procedural + texture-modulated stamp brush renderer supporting
 * dynamic spacing, pressure/tilt/velocity curves, scatter/jitter, smudge color pickup,
 * wetness pigment dilution, alpha lock, active selection clipping, and symmetry.
 */
class BrushRenderer {

    private data class TipKey(
        val shape: BrushShape,
        val texture: BrushTexture,
        val hardnessBucket: Int,
    )

    private val tipCache = object : LruCache<TipKey, Bitmap>(32) {
        override fun sizeOf(key: TipKey, value: Bitmap): Int = 1
    }

    private val dabMatrix = Matrix()
    private val dabPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val eraserXfer = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    private val srcAtopXfer = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    private var lastFilterColor = 0
    private var lastColorFilter: PorterDuffColorFilter? = null

    private var lastCarryDist = 0f
    private var prevPoint: StabilizedPoint? = null
    private var carriedSmudgeColor: Int = Color.TRANSPARENT
    private var rng = Random(1337)

    fun beginStroke() {
        lastCarryDist = 0f
        prevPoint = null
        carriedSmudgeColor = Color.TRANSPARENT
        rng = Random(System.nanoTime())
    }

    fun stampPoint(
        target: Bitmap,
        point: StabilizedPoint,
        brush: BrushPreset,
        activeColorArgb: Int,
        alphaLock: Boolean,
        selection: ActiveSelection?,
        symmetry: SymmetryMode,
    ): Rect? {
        if (target.isRecycled) return null
        val dirty = RectF()
        val prev = prevPoint
        prevPoint = point

        val pts = PixelOperations.symmetryPoints(
            point.x,
            point.y,
            target.width.toFloat(),
            target.height.toFloat(),
            symmetry,
        )

        if (prev == null) {
            pts.forEachIndexed { idx, (sx, sy) ->
                val pSym = if (idx == 0) point else point.copy(x = sx, y = sy)
                drawSingleDab(target, pSym, 0f, brush, activeColorArgb, alphaLock, selection, dirty)
            }
            return if (dirty.isEmpty) null else Rect(
                dirty.left.toInt().coerceAtLeast(0),
                dirty.top.toInt().coerceAtLeast(0),
                dirty.right.toInt().coerceAtMost(target.width),
                dirty.bottom.toInt().coerceAtMost(target.height),
            )
        }

        val prevPts = PixelOperations.symmetryPoints(
            prev.x,
            prev.y,
            target.width.toFloat(),
            target.height.toFloat(),
            symmetry,
        )

        val primaryDx = point.x - prev.x
        val primaryDy = point.y - prev.y
        val segDist = hypot(primaryDx, primaryDy)
        val dt = (point.timeSec - prev.timeSec).coerceAtLeast(0.001).toFloat()
        val speed = segDist / dt

        val avgPressure = (prev.pressure + point.pressure) * 0.5f
        val dabsDia = computeDynamicDiameter(brush, avgPressure, point.tiltX, point.tiltY, speed)
        val stepDist = max(1.2f, dabsDia * brush.spacing.coerceIn(0.02f, 1.5f))

        if (segDist + lastCarryDist < stepDist) {
            lastCarryDist += segDist
            return null
        }

        var d = stepDist - lastCarryDist
        while (d <= segDist) {
            val t = (d / segDist.coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
            val interpPressure = prev.pressure + (point.pressure - prev.pressure) * t
            val interpTiltX = prev.tiltX + (point.tiltX - prev.tiltX) * t
            val interpTiltY = prev.tiltY + (point.tiltY - prev.tiltY) * t

            for (i in pts.indices) {
                val (ax, ay) = prevPts[i]
                val (bx, by) = pts[i]
                val sx = ax + (bx - ax) * t
                val sy = ay + (by - ay) * t
                val dabPt = point.copy(
                    x = sx,
                    y = sy,
                    pressure = interpPressure,
                    tiltX = interpTiltX,
                    tiltY = interpTiltY,
                )
                drawSingleDab(target, dabPt, speed, brush, activeColorArgb, alphaLock, selection, dirty)
            }
            d += stepDist
        }
        lastCarryDist = segDist - (d - stepDist)

        return if (dirty.isEmpty) null else Rect(
            (dirty.left - 2).toInt().coerceAtLeast(0),
            (dirty.top - 2).toInt().coerceAtLeast(0),
            (dirty.right + 2).toInt().coerceAtMost(target.width),
            (dirty.bottom + 2).toInt().coerceAtMost(target.height),
        )
    }

    private fun computeDynamicDiameter(
        brush: BrushPreset,
        pressure: Float,
        tiltX: Float,
        tiltY: Float,
        speed: Float,
    ): Float {
        val base = brush.sizePx.coerceIn(1f, 600f)
        val pFactor = 1f - brush.pressureSize + brush.pressureSize * pressure.coerceIn(0.02f, 1f)
        val tiltMag = hypot(tiltX, tiltY).coerceIn(0f, 1.3f)
        val tFactor = 1f + brush.tiltSize * tiltMag * 0.85f
        val vNorm = (speed / 2200f).coerceIn(0f, 1f)
        val vFactor = (1f + brush.velocitySize * vNorm * 0.55f).coerceIn(0.25f, 1.85f)
        val minSize = base * brush.minSizePct.coerceIn(0.02f, 1f)
        val maxSize = base * brush.maxSizePct.coerceIn(0.2f, 2f)
        return (base * pFactor * tFactor * vFactor).coerceIn(minSize, max(minSize, maxSize))
    }

    private fun drawSingleDab(
        target: Bitmap,
        pt: StabilizedPoint,
        speed: Float,
        brush: BrushPreset,
        activeColorArgb: Int,
        alphaLock: Boolean,
        selection: ActiveSelection?,
        dirty: RectF,
    ) {
        var dia = computeDynamicDiameter(brush, pt.pressure, pt.tiltX, pt.tiltY, speed)
        if (brush.jitter > 0.01f) {
            dia *= (1f + (rng.nextFloat() * 2f - 1f) * 0.45f * brush.jitter)
        }
        val radius = max(0.75f, dia * 0.5f)

        var dabX = pt.x
        var dabY = pt.y
        if (brush.scattering > 0.01f) {
            val spread = dia * brush.scattering * 1.15f
            dabX += (rng.nextFloat() * 2f - 1f) * spread
            dabY += (rng.nextFloat() * 2f - 1f) * spread
        }

        // Smudge / Wetness pigment pickup directly from target bitmap
        val effectiveRgb: Int = if (brush.smudgePull > 0.05f || brush.wetness > 0.15f) {
            val px = dabX.roundToInt().coerceIn(0, target.width - 1)
            val py = dabY.roundToInt().coerceIn(0, target.height - 1)
            val under = target.getPixel(px, py)
            val underAlpha = Color.alpha(under)
            if (carriedSmudgeColor == Color.TRANSPARENT) {
                carriedSmudgeColor = if (underAlpha > 8) under else activeColorArgb
            }
            if (brush.category == BrushCategory.SMUDGE || brush.smudgePull > 0.5f) {
                if (underAlpha > 8) {
                    carriedSmudgeColor = ColorMath.lerpArgb(carriedSmudgeColor, under, 1f - brush.smudgePull * 0.65f)
                }
                carriedSmudgeColor
            } else {
                // Wet paint blends active pigment with underlying canvas color
                val mixed = if (underAlpha > 10) {
                    ColorMath.lerpArgb(activeColorArgb, under, brush.wetness * 0.45f)
                } else {
                    activeColorArgb
                }
                mixed
            }
        } else {
            activeColorArgb
        }

        if (Color.alpha(effectiveRgb) == 0 && brush.category == BrushCategory.SMUDGE) return

        val pOpacity = 1f - brush.pressureOpacity + brush.pressureOpacity * pt.pressure.coerceIn(0.02f, 1f)
        val finalAlpha = (brush.opacity * brush.flow * pOpacity * 255f).roundToInt().coerceIn(1, 255)

        val tipKey = TipKey(
            shape = brush.shape,
            texture = brush.texture,
            hardnessBucket = (brush.hardness * 10f).roundToInt(),
        )
        var tip = tipCache.get(tipKey)
        if (tip == null || tip.isRecycled) {
            tip = buildProceduralTip(tipKey)
            tipCache.put(tipKey, tip)
        }

        val canvas = Canvas(target)
        val saveId = canvas.save()
        if (selection != null && selection.isActive) {
            if (selection.inverted) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    canvas.clipOutPath(selection.path)
                }
            } else {
                canvas.clipPath(selection.path)
            }
        }

        val angleDeg = brush.rotationDeg +
            (if (brush.tiltAngle) atan2(pt.tiltY, pt.tiltX) * (180f / PI.toFloat()) else 0f) +
            (if (brush.jitter > 0.01f) (rng.nextFloat() * 360f) * brush.jitter else 0f)

        dabMatrix.reset()
        val scale = dia / tip.width.toFloat()
        dabMatrix.postTranslate(-tip.width * 0.5f, -tip.height * 0.5f)
        dabMatrix.postScale(scale, scale)
        if (abs(angleDeg) > 0.25f && brush.shape != BrushShape.ROUND && brush.shape != BrushShape.SQUARE_PIXEL) {
            dabMatrix.postRotate(angleDeg)
        }
        dabMatrix.postTranslate(dabX, dabY)

        dabPaint.alpha = finalAlpha
        if (brush.isEraser) {
            dabPaint.colorFilter = null
            dabPaint.xfermode = eraserXfer
        } else {
            val rgbOpaque = (effectiveRgb and 0xFFFFFF) or (0xFF shl 24)
            if (lastFilterColor != rgbOpaque || lastColorFilter == null) {
                lastFilterColor = rgbOpaque
                lastColorFilter = PorterDuffColorFilter(rgbOpaque, PorterDuff.Mode.SRC_IN)
            }
            dabPaint.colorFilter = lastColorFilter
            dabPaint.xfermode = if (alphaLock) srcAtopXfer else null
        }
        canvas.drawBitmap(tip, dabMatrix, dabPaint)
        canvas.restoreToCount(saveId)

        dirty.union(dabX - radius - 2f, dabY - radius - 2f, dabX + radius + 2f, dabY + radius + 2f)
    }

    private fun buildProceduralTip(key: TipKey): Bitmap {
        val sz = 128
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(sz * sz)
        val hardness = (key.hardnessBucket / 10f).coerceIn(0.02f, 1f)
        val half = sz * 0.5f
        val localRng = Random(key.shape.ordinal * 31 + key.texture.ordinal)

        for (y in 0 until sz) {
            val ny = (y + 0.5f - half) / half
            for (x in 0 until sz) {
                val nx = (x + 0.5f - half) / half
                var mask = when (key.shape) {
                    BrushShape.ROUND -> {
                        val d = hypot(nx, ny)
                        radialFalloff(d, hardness)
                    }
                    BrushShape.FLAT_CHISEL -> {
                        val d = hypot(nx * 0.92f, ny * 2.35f)
                        radialFalloff(d, max(hardness, 0.72f))
                    }
                    BrushShape.TAPERED_INK -> {
                        val dx = abs(nx)
                        val dy = abs(ny)
                        val d = hypot(dx * 1.15f, dy * 1.05f)
                        radialFalloff(d, max(hardness, 0.85f))
                    }
                    BrushShape.CHARCOAL_GRAIN -> {
                        val d = hypot(nx, ny)
                        val base = radialFalloff(d, hardness * 0.85f)
                        val grain = 0.45f + 0.55f * ((sin(x * 0.85f) * cos(y * 0.85f)) * 0.5f + 0.5f)
                        val speckle = if (localRng.nextFloat() < 0.22f) 0.35f else 1f
                        base * grain * speckle
                    }
                    BrushShape.SPLATTER -> {
                        val d = hypot(nx, ny)
                        val burst = radialFalloff(d * (0.65f + 0.7f * abs(sin(atan2(ny, nx) * 5f))), 0.65f)
                        if (localRng.nextFloat() < 0.35f && d < 0.9f) max(burst, 0.8f) else burst * 0.4f
                    }
                    BrushShape.SQUARE_PIXEL -> {
                        if (abs(nx) <= 0.95f && abs(ny) <= 0.95f) 1f else 0f
                    }
                    BrushShape.STIPPLE -> {
                        val d = hypot(nx, ny)
                        if (d < 0.95f && localRng.nextFloat() < (1f - d) * 0.85f) 1f else 0f
                    }
                    BrushShape.WATERCOLOR_EDGE -> {
                        val d = hypot(nx, ny)
                        val core = radialFalloff(d, hardness * 0.4f) * 0.55f
                        val ring = if (d in 0.65f..0.96f) (1f - abs(d - 0.82f) / 0.17f) * 0.95f else 0f
                        max(core, ring)
                    }
                }

                // Modulate mask by selected brush texture grain
                if (mask > 0.01f && key.texture != BrushTexture.NONE) {
                    val texFactor = when (key.texture) {
                        BrushTexture.PAPER_COLD_PRESS -> 0.58f + 0.42f * (sin(x * 0.4f) * sin(y * 0.4f) * 0.5f + 0.5f)
                        BrushTexture.CANVAS_LINEN -> {
                            val weave = max(abs(sin(x * 0.55f)), abs(sin(y * 0.55f)))
                            0.45f + 0.55f * weave
                        }
                        BrushTexture.NOISE_FINE -> 0.35f + 0.65f * localRng.nextFloat()
                        BrushTexture.CHARCOAL_TOOTH -> if (localRng.nextFloat() < 0.42f) 0.25f else 1.0f
                        BrushTexture.HALFTONE_DOTS -> {
                            val gx = ((x % 12) - 6) / 6f
                            val gy = ((y % 12) - 6) / 6f
                            if (hypot(gx, gy) < 0.72f) 1f else 0.15f
                        }
                        BrushTexture.NONE -> 1f
                    }
                    mask *= texFactor
                }

                val a = (mask.coerceIn(0f, 1f) * 255f).roundToInt()
                pixels[y * sz + x] = (a shl 24) or 0xFFFFFF
            }
        }
        bmp.setPixels(pixels, 0, sz, 0, 0, sz, sz)
        return bmp
    }

    private fun radialFalloff(d: Float, hardness: Float): Float {
        if (d >= 1f) return 0f
        if (d <= hardness * 0.92f) return 1f
        val norm = ((d - hardness * 0.92f) / (1f - hardness * 0.92f).coerceAtLeast(0.02f)).coerceIn(0f, 1f)
        return (1f - norm).pow(1.75f)
    }
}
