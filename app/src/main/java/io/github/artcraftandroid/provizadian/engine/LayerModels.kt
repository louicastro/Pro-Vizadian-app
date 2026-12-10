package io.github.artcraftandroid.provizadian.engine

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.os.Build
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

enum class LayerBlendMode(val label: String) {
    NORMAL("Normal"),
    MULTIPLY("Multiply"),
    SCREEN("Screen"),
    OVERLAY("Overlay"),
    DARKEN("Darken"),
    LIGHTEN("Lighten"),
    COLOR_DODGE("Color Dodge"),
    COLOR_BURN("Color Burn"),
    HARD_LIGHT("Hard Light"),
    SOFT_LIGHT("Soft Light"),
    DIFFERENCE("Difference"),
    EXCLUSION("Exclusion"),
    ADD("Add"),
}

data class LayerMeta(
    val id: String,
    val name: String,
    val opacity: Float = 1f,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val alphaLocked: Boolean = false,
    val isReference: Boolean = false,
    val clipped: Boolean = false,
    val hasMask: Boolean = false,
    val maskEnabled: Boolean = true,
    val blendMode: LayerBlendMode = LayerBlendMode.NORMAL,
    val groupName: String? = null,
)

class LayerNode(
    var meta: LayerMeta,
    var bitmap: Bitmap,
    var maskBitmap: Bitmap? = null,
    var thumbnail: Bitmap? = null,
) {
    fun refreshThumbnail(maxSide: Int = 96) {
        if (bitmap.isRecycled) return
        val scale = maxSide.toFloat() / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1)
        val tw = (bitmap.width * scale).roundToInt().coerceAtLeast(16)
        val th = (bitmap.height * scale).roundToInt().coerceAtLeast(16)
        // Do not eagerly recycle previous thumbnail while Compose ImageBitmap may still draw it this frame
        thumbnail = Bitmap.createScaledBitmap(bitmap, tw, th, true)
    }

    fun recycleAll() {
        thumbnail = null
        if (!bitmap.isRecycled) bitmap.recycle()
        maskBitmap?.let { if (!it.isRecycled) it.recycle() }
    }
}

enum class GridGuideMode(val label: String) {
    OFF("Off"),
    SQUARE_2D("2D Grid"),
    ISOMETRIC("Isometric"),
    PERSPECTIVE_2PT("2-Point Perspective"),
}

enum class SymmetryMode(val label: String) {
    OFF("Off"),
    VERTICAL("Vertical Mirror"),
    HORIZONTAL("Horizontal Mirror"),
    QUADRANT("4-Way Quadrant"),
    RADIAL_8("Radial Mandala (8x)"),
}

data class CanvasGuidesState(
    val gridMode: GridGuideMode = GridGuideMode.OFF,
    val gridSpacingPx: Float = 96f,
    val symmetryMode: SymmetryMode = SymmetryMode.OFF,
    val rulerVisible: Boolean = false,
    val rulerAngleDeg: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val drawingAssistEnabled: Boolean = false,
    val showReferenceOverlay: Boolean = false,
    val backgroundColor: Int = Color.WHITE,
    val backgroundVisible: Boolean = true,
)

enum class SelectionShapeMode(val label: String) {
    FREEHAND("Freehand"),
    RECTANGLE("Rectangle"),
    ELLIPSE("Ellipse"),
    POLYGON("Polygon"),
}

data class ActiveSelection(
    val shapeMode: SelectionShapeMode = SelectionShapeMode.RECTANGLE,
    val path: Path = Path(),
    val bounds: Rect = Rect(),
    val inverted: Boolean = false,
    val isActive: Boolean = false,
)

data class FloodFillBounds(
    val changed: Boolean,
    val minX: Int,
    val minY: Int,
    val maxX: Int,
    val maxY: Int,
) {
    fun toRect(): Rect = if (!changed) Rect() else Rect(minX, minY, maxX + 1, maxY + 1)
}

data class UndoSnapshot(
    val layerId: String,
    val name: String,
    val dirtyRect: Rect,
    val previousPatch: Bitmap,
    val nextPatch: Bitmap,
) {
    val byteCost: Long
        get() = previousPatch.allocationByteCount.toLong() + nextPatch.allocationByteCount.toLong()
}

object LayerCompositor {

    fun applyBlendModeToPaint(paint: Paint, mode: LayerBlendMode) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            paint.blendMode = when (mode) {
                LayerBlendMode.NORMAL -> BlendMode.SRC_OVER
                LayerBlendMode.MULTIPLY -> BlendMode.MULTIPLY
                LayerBlendMode.SCREEN -> BlendMode.SCREEN
                LayerBlendMode.OVERLAY -> BlendMode.OVERLAY
                LayerBlendMode.DARKEN -> BlendMode.DARKEN
                LayerBlendMode.LIGHTEN -> BlendMode.LIGHTEN
                LayerBlendMode.COLOR_DODGE -> BlendMode.COLOR_DODGE
                LayerBlendMode.COLOR_BURN -> BlendMode.COLOR_BURN
                LayerBlendMode.HARD_LIGHT -> BlendMode.HARD_LIGHT
                LayerBlendMode.SOFT_LIGHT -> BlendMode.SOFT_LIGHT
                LayerBlendMode.DIFFERENCE -> BlendMode.DIFFERENCE
                LayerBlendMode.EXCLUSION -> BlendMode.EXCLUSION
                LayerBlendMode.ADD -> BlendMode.PLUS
            }
        } else {
            @Suppress("DEPRECATION")
            paint.xfermode = when (mode) {
                LayerBlendMode.MULTIPLY -> PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
                LayerBlendMode.SCREEN -> PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                LayerBlendMode.OVERLAY -> PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
                LayerBlendMode.DARKEN -> PorterDuffXfermode(PorterDuff.Mode.DARKEN)
                LayerBlendMode.LIGHTEN -> PorterDuffXfermode(PorterDuff.Mode.LIGHTEN)
                LayerBlendMode.ADD -> PorterDuffXfermode(PorterDuff.Mode.ADD)
                else -> PorterDuffXfermode(PorterDuff.Mode.SRC_OVER)
            }
        }
    }

    /** Composites visible layers onto [target] clipped optionally to [dirtyRegion] for 120Hz stroke performance. */
    fun compositeDocument(
        target: Bitmap,
        layers: List<LayerNode>,
        bgColor: Int,
        bgVisible: Boolean,
        dirtyRegion: Rect? = null,
    ) {
        if (target.isRecycled) return
        val canvas = Canvas(target)
        val saveClip = canvas.save()
        if (dirtyRegion != null && !dirtyRegion.isEmpty) {
            canvas.clipRect(dirtyRegion)
        }
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        if (bgVisible) {
            canvas.drawColor(bgColor)
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        var lastBaseLayerVisible = true

        // Render bottom-to-top
        for (idx in layers.indices) {
            val node = layers[idx]
            val meta = node.meta
            if (node.bitmap.isRecycled) continue
            if (!meta.clipped) {
                lastBaseLayerVisible = meta.visible
            }
            if (!meta.visible || (meta.clipped && !lastBaseLayerVisible)) continue

            paint.reset()
            paint.isFilterBitmap = true
            paint.alpha = (meta.opacity.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
            applyBlendModeToPaint(paint, meta.blendMode)

            val mask = if (meta.hasMask && meta.maskEnabled) node.maskBitmap?.takeIf { !it.isRecycled } else null
            if (mask != null || (meta.clipped && idx > 0)) {
                val saveId = canvas.saveLayer(0f, 0f, target.width.toFloat(), target.height.toFloat(), paint)
                val clearPaint = Paint(Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(node.bitmap, 0f, 0f, clearPaint)
                if (mask != null) {
                    val maskPaint = Paint().apply {
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                    }
                    canvas.drawBitmap(mask, 0f, 0f, maskPaint)
                }
                if (meta.clipped && idx > 0) {
                    val base = layers.take(idx).lastOrNull { !it.meta.clipped && !it.bitmap.isRecycled }
                    if (base != null) {
                        val clipPaint = Paint().apply {
                            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                        }
                        canvas.drawBitmap(base.bitmap, 0f, 0f, clipPaint)
                    }
                }
                canvas.restoreToCount(saveId)
            } else {
                canvas.drawBitmap(node.bitmap, 0f, 0f, paint)
            }
        }
        canvas.restoreToCount(saveClip)
    }
}

object PixelOperations {

    fun applyHsbAdjustment(bitmap: Bitmap, hueShiftDeg: Float, saturationMult: Float, brightnessDelta: Float) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val hsv = FloatArray(3)
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = (c ushr 24) and 0xFF
            if (a == 0) continue
            Color.colorToHSV(c, hsv)
            hsv[0] = ((hsv[0] + hueShiftDeg) % 360f + 360f) % 360f
            hsv[1] = (hsv[1] * saturationMult).coerceIn(0f, 1f)
            hsv[2] = (hsv[2] + brightnessDelta).coerceIn(0f, 1f)
            val rgb = Color.HSVToColor(a, hsv)
            pixels[i] = rgb
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    fun applyColorBalance(bitmap: Bitmap, redShift: Float, greenShift: Float, blueShift: Float) {
        val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        val cm = ColorMatrix(
            floatArrayOf(
                1f, 0f, 0f, 0f, redShift * 90f,
                0f, 1f, 0f, 0f, greenShift * 90f,
                0f, 0f, 1f, 0f, blueShift * 90f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
        canvas.drawBitmap(copy, 0f, 0f, paint)
        copy.recycle()
    }

    /** O(W*H) sliding-window separable box blur (up to 40x faster on 2K-4K tablet canvases). */
    fun applyBoxBlur(bitmap: Bitmap, radiusPx: Int) {
        val r = radiusPx.coerceIn(1, 24)
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 1 || h <= 1) return
        val src = IntArray(w * h)
        val tmp = IntArray(w * h)
        bitmap.getPixels(src, 0, w, 0, 0, w, h)
        val div = r * 2 + 1

        // Horizontal sliding window
        for (y in 0 until h) {
            val row = y * w
            var sa = 0; var sr = 0; var sg = 0; var sb = 0
            for (i in -r..r) {
                val c = src[row + i.coerceIn(0, w - 1)]
                sa += (c ushr 24) and 0xFF
                sr += (c ushr 16) and 0xFF
                sg += (c ushr 8) and 0xFF
                sb += c and 0xFF
            }
            for (x in 0 until w) {
                tmp[row + x] = ((sa / div) shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val rem = src[row + (x - r).coerceIn(0, w - 1)]
                val add = src[row + (x + r + 1).coerceIn(0, w - 1)]
                sa += ((add ushr 24) and 0xFF) - ((rem ushr 24) and 0xFF)
                sr += ((add ushr 16) and 0xFF) - ((rem ushr 16) and 0xFF)
                sg += ((add ushr 8) and 0xFF) - ((rem ushr 8) and 0xFF)
                sb += (add and 0xFF) - (rem and 0xFF)
            }
        }

        // Vertical sliding window
        for (x in 0 until w) {
            var sa = 0; var sr = 0; var sg = 0; var sb = 0
            for (i in -r..r) {
                val c = tmp[i.coerceIn(0, h - 1) * w + x]
                sa += (c ushr 24) and 0xFF
                sr += (c ushr 16) and 0xFF
                sg += (c ushr 8) and 0xFF
                sb += c and 0xFF
            }
            for (y in 0 until h) {
                src[y * w + x] = ((sa / div) shl 24) or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val rem = tmp[(y - r).coerceIn(0, h - 1) * w + x]
                val add = tmp[(y + r + 1).coerceIn(0, h - 1) * w + x]
                sa += ((add ushr 24) and 0xFF) - ((rem ushr 24) and 0xFF)
                sr += ((add ushr 16) and 0xFF) - ((rem ushr 16) and 0xFF)
                sg += ((add ushr 8) and 0xFF) - ((rem ushr 8) and 0xFF)
                sb += (add and 0xFF) - (rem and 0xFF)
            }
        }
        bitmap.setPixels(src, 0, w, 0, 0, w, h)
    }

    fun applySharpen(bitmap: Bitmap, amount: Float) {
        val k = amount.coerceIn(0f, 1.5f)
        if (k < 0.02f) return
        val w = bitmap.width
        val h = bitmap.height
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        bitmap.getPixels(src, 0, w, 0, 0, w, h)
        src.copyInto(dst)
        val factor = k * 1.4f
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = src[idx]
                val a = (c ushr 24) and 0xFF
                if (a == 0) continue
                val n1 = src[idx - 1]; val n2 = src[idx + 1]
                val n3 = src[idx - w]; val n4 = src[idx + w]
                val cr = (c ushr 16) and 0xFF
                val cg = (c ushr 8) and 0xFF
                val cb = c and 0xFF
                val avgR = (((n1 ushr 16) and 0xFF) + ((n2 ushr 16) and 0xFF) + ((n3 ushr 16) and 0xFF) + ((n4 ushr 16) and 0xFF)) ushr 2
                val avgG = (((n1 ushr 8) and 0xFF) + ((n2 ushr 8) and 0xFF) + ((n3 ushr 8) and 0xFF) + ((n4 ushr 8) and 0xFF)) ushr 2
                val avgB = ((n1 and 0xFF) + (n2 and 0xFF) + (n3 and 0xFF) + (n4 and 0xFF)) ushr 2
                val r = (cr + (cr - avgR) * factor).roundToInt().coerceIn(0, 255)
                val g = (cg + (cg - avgG) * factor).roundToInt().coerceIn(0, 255)
                val b = (cb + (cb - avgB) * factor).roundToInt().coerceIn(0, 255)
                dst[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        bitmap.setPixels(dst, 0, w, 0, 0, w, h)
    }

    fun applyNoise(bitmap: Bitmap, intensity: Float) {
        val amp = (intensity.coerceIn(0f, 1f) * 65f).roundToInt()
        if (amp <= 0) return
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val rng = Random(42)
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = (c ushr 24) and 0xFF
            if (a == 0) continue
            val d = rng.nextInt(-amp, amp + 1)
            val r = (((c ushr 16) and 0xFF) + d).coerceIn(0, 255)
            val g = (((c ushr 8) and 0xFF) + d).coerceIn(0, 255)
            val b = ((c and 0xFF) + d).coerceIn(0, 255)
            pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    fun applyGradientMap(bitmap: Bitmap, gradient: GradientPreset, strength: Float = 1f) {
        val mix = strength.coerceIn(0f, 1f)
        if (mix <= 0.01f) return
        val lut = IntArray(256) { i -> gradient.evaluate(i / 255f) }
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = (c ushr 24) and 0xFF
            if (a == 0) continue
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val lum = ((0.299f * r + 0.587f * g + 0.114f * b)).roundToInt().coerceIn(0, 255)
            val mapped = (lut[lum] and 0xFFFFFF) or (a shl 24)
            pixels[i] = if (mix >= 0.99f) mapped else ColorMath.lerpArgb(c, mapped, mix)
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    /**
     * Low-memory scanline ColorDrop flood fill supporting optional Reference Layer boundaries,
     * Alpha Lock enforcement, and tight dirty-region bounds tracking.
     */
    fun floodFill(
        bitmap: Bitmap,
        startX: Int,
        startY: Int,
        fillColor: Int,
        threshold: Float = 0.16f,
        referenceBoundaryBitmap: Bitmap? = null,
        alphaLocked: Boolean = false,
    ): Boolean = floodFillDetailed(
        bitmap = bitmap,
        startX = startX,
        startY = startY,
        fillColor = fillColor,
        threshold = threshold,
        referenceBoundaryBitmap = referenceBoundaryBitmap,
        alphaLocked = alphaLocked,
    ).changed

    fun floodFillDetailed(
        bitmap: Bitmap,
        startX: Int,
        startY: Int,
        fillColor: Int,
        threshold: Float = 0.16f,
        referenceBoundaryBitmap: Bitmap? = null,
        alphaLocked: Boolean = false,
    ): FloodFillBounds {
        val w = bitmap.width
        val h = bitmap.height
        if (startX !in 0 until w || startY !in 0 until h) {
            return FloodFillBounds(false, 0, 0, 0, 0)
        }
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val refPixels: IntArray? = if (referenceBoundaryBitmap != null &&
            !referenceBoundaryBitmap.isRecycled &&
            referenceBoundaryBitmap.width == w &&
            referenceBoundaryBitmap.height == h
        ) {
            IntArray(w * h).also { referenceBoundaryBitmap.getPixels(it, 0, w, 0, 0, w, h) }
        } else {
            null
        }
        val bounds = floodFillBuffer(
            pixels = pixels,
            width = w,
            height = h,
            startX = startX,
            startY = startY,
            fillColor = fillColor,
            threshold = threshold,
            referencePixels = refPixels,
            alphaLocked = alphaLocked,
        )
        if (bounds.changed) {
            bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
        }
        return bounds
    }

    /** Pure-buffer scanline ColorDrop solver (testable on JVM) returning tight dirty bounds. */
    fun floodFillBuffer(
        pixels: IntArray,
        width: Int,
        height: Int,
        startX: Int,
        startY: Int,
        fillColor: Int,
        threshold: Float = 0.16f,
        referencePixels: IntArray? = null,
        alphaLocked: Boolean = false,
    ): FloodFillBounds {
        if (startX !in 0 until width || startY !in 0 until height || pixels.size < width * height) {
            return FloodFillBounds(false, 0, 0, 0, 0)
        }
        val seed = pixels[startY * width + startX]
        val seedAlpha = (seed ushr 24) and 0xFF
        if (alphaLocked && seedAlpha <= 8) return FloodFillBounds(false, 0, 0, 0, 0)
        if (seed == fillColor) return FloodFillBounds(false, 0, 0, 0, 0)

        val refSeed = if (referencePixels != null && referencePixels.size >= width * height) {
            referencePixels[startY * width + startX]
        } else {
            0
        }
        val useRef = referencePixels != null && referencePixels.size >= width * height

        val sa = seedAlpha
        val sr = (seed ushr 16) and 0xFF
        val sg = (seed ushr 8) and 0xFF
        val sb = seed and 0xFF

        val ra = (refSeed ushr 24) and 0xFF
        val rr = (refSeed ushr 16) and 0xFF
        val rg = (refSeed ushr 8) and 0xFF
        val rb = refSeed and 0xFF

        val maxDistSq = (threshold.coerceIn(0.01f, 0.95f) * 442f).let { it * it }
        val visited = BooleanArray(width * height)

        fun matches(idx: Int): Boolean {
            if (visited[idx]) return false
            val c = pixels[idx]
            if (c == fillColor) return false
            val ca = (c ushr 24) and 0xFF
            if (alphaLocked && ca <= 8) return false
            val da = ca - sa
            val dr = ((c ushr 16) and 0xFF) - sr
            val dg = ((c ushr 8) and 0xFF) - sg
            val db = (c and 0xFF) - sb
            if ((da * da + dr * dr + dg * dg + db * db) > maxDistSq) return false
            if (useRef) {
                val rc = referencePixels[idx]
                val rda = ((rc ushr 24) and 0xFF) - ra
                val rdr = ((rc ushr 16) and 0xFF) - rr
                val rdg = ((rc ushr 8) and 0xFF) - rg
                val rdb = (rc and 0xFF) - rb
                if ((rda * rda + rdr * rdr + rdg * rdg + rdb * rdb) > maxDistSq) return false
            }
            return true
        }

        val startIdx = startY * width + startX
        if (!matches(startIdx)) return FloodFillBounds(false, 0, 0, 0, 0)

        val spanQueue = ArrayDeque<Long>(256)
        spanQueue.addLast((startY.toLong() shl 32) or (startX.toLong() and 0xFFFFFFFFL))

        var minX = startX
        var maxX = startX
        var minY = startY
        var maxY = startY
        var changed = false

        while (spanQueue.isNotEmpty()) {
            val packed = spanQueue.removeFirst()
            val y = (packed ushr 32).toInt()
            val x = packed.toInt()
            val row = y * width
            if (!matches(row + x)) continue

            var lx = x
            while (lx > 0 && matches(row + lx - 1)) lx--
            var rx = x
            while (rx + 1 < width && matches(row + rx + 1)) rx++

            if (lx < minX) minX = lx
            if (rx > maxX) maxX = rx
            if (y < minY) minY = y
            if (y > maxY) maxY = y

            var spanAbove = false
            var spanBelow = false
            for (px in lx..rx) {
                val idx = row + px
                visited[idx] = true
                pixels[idx] = if (alphaLocked) {
                    (((pixels[idx] ushr 24) and 0xFF) shl 24) or (fillColor and 0x00FFFFFF)
                } else {
                    fillColor
                }
                changed = true
                if (y > 0) {
                    val mUp = matches(row - width + px)
                    if (!spanAbove && mUp) {
                        spanQueue.addLast(((y - 1).toLong() shl 32) or (px.toLong() and 0xFFFFFFFFL))
                        spanAbove = true
                    } else if (spanAbove && !mUp) {
                        spanAbove = false
                    }
                }
                if (y + 1 < height) {
                    val mDn = matches(row + width + px)
                    if (!spanBelow && mDn) {
                        spanQueue.addLast(((y + 1).toLong() shl 32) or (px.toLong() and 0xFFFFFFFFL))
                        spanBelow = true
                    } else if (spanBelow && !mDn) {
                        spanBelow = false
                    }
                }
            }
        }
        return FloodFillBounds(changed, minX, minY, maxX, maxY)
    }

    /** Generates all symmetric points on canvas according to active [SymmetryMode]. */
    fun symmetryPoints(
        x: Float,
        y: Float,
        canvasWidth: Float,
        canvasHeight: Float,
        mode: SymmetryMode,
    ): List<Pair<Float, Float>> = when (mode) {
        SymmetryMode.OFF -> listOf(x to y)
        SymmetryMode.VERTICAL -> listOf(x to y, (canvasWidth - x) to y)
        SymmetryMode.HORIZONTAL -> listOf(x to y, x to (canvasHeight - y))
        SymmetryMode.QUADRANT -> listOf(
            x to y,
            (canvasWidth - x) to y,
            x to (canvasHeight - y),
            (canvasWidth - x) to (canvasHeight - y),
        )
        SymmetryMode.RADIAL_8 -> {
            val cx = canvasWidth * 0.5f
            val cy = canvasHeight * 0.5f
            val dx = x - cx
            val dy = y - cy
            val pts = ArrayList<Pair<Float, Float>>(8)
            for (k in 0 until 8) {
                val theta = (k * (2.0 * PI / 8.0))
                val c = cos(theta).toFloat()
                val s = sin(theta).toFloat()
                pts += (cx + dx * c - dy * s) to (cy + dx * s + dy * c)
            }
            pts
        }
    }
}
