package io.github.artcraftandroid.provizadian.canvas

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import androidx.input.motionprediction.MotionEventPredictor
import io.github.artcraftandroid.provizadian.engine.GridGuideMode
import io.github.artcraftandroid.provizadian.engine.PointerToolKind
import io.github.artcraftandroid.provizadian.engine.SelectionShapeMode
import io.github.artcraftandroid.provizadian.engine.StrokeInputSample
import io.github.artcraftandroid.provizadian.engine.StylusButtonAction
import io.github.artcraftandroid.provizadian.engine.StylusHardware
import io.github.artcraftandroid.provizadian.engine.StylusTelemetrySnapshot
import io.github.artcraftandroid.provizadian.engine.SymmetryMode
import io.github.artcraftandroid.provizadian.ui.PvTheme
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Hardware-accelerated tablet painting view featuring:
 * - Unbuffered stylus dispatch + AndroidX MotionEventPredictor + batched historical points
 * - Zero-Compose-recomposition stroke rendering with partial dirty-region compositing
 * - Strict palm rejection + optional Stylus-Only drawing & Finger Navigation
 * - Two-finger pinch-zoom, pan & rotation + two-finger tap Undo
 * - Symmetry axes, 2D/Isometric/Perspective guides, Protractor Ruler, Selection & Transform overlays
 */
@SuppressLint("ViewConstructor")
class CanvasSurfaceView(
    context: Context,
    private val vm: StudioViewModel,
) : View(context) {

    private val predictor: MotionEventPredictor? = runCatching {
        MotionEventPredictor.newInstance(this)
    }.getOrNull()

    private val inverseMatrix = Matrix()
    private val docMatrix = Matrix()
    private val mapPointsScratch = FloatArray(2)

    private val surroundPaint = Paint()
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val checkerPaint = Paint().apply { color = 0xFF2C2C30.toInt() }
    private val rulerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xBB34C759.toInt()
        strokeWidth = 4f
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = 0x55FFFFFF
    }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f
        color = 0x6632B5FF
    }
    private val symmetryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = 0x99FF9F0A.toInt()
        pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
    }
    private val selectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
        color = 0xFF0076FD.toInt()
        pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
    }

    private var activeStrokePointerId = -1
    private var isMultiTouchNav = false
    private var prevSpan = 0f
    private var prevAngle = 0f
    private var prevMidX = 0f
    private var prevMidY = 0f
    private var multiTouchStartMs = 0L
    private var multiTouchMoved = false

    // Selection gesture build state
    private var selStartX = 0f
    private var selStartY = 0f
    private var selPath = Path()
    private var polyActive = false

    // Transform gesture drag state
    private var lastTransformX = 0f
    private var lastTransformY = 0f

    // Telemetry rate estimator
    private var sampleCounter = 0L
    private var rateWindowStartNs = 0L
    private var rateWindowCount = 0
    private var measuredHz = 0
    private var peakPressure = 0f

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    fun fitCanvasToViewport() {
        if (width <= 0 || height <= 0 || vm.canvasWidth <= 0 || vm.canvasHeight <= 0) return
        val margin = if (minOf(width, height) < 700) 56f else 120f
        val availW = (width - margin).coerceAtLeast(100f)
        val availH = (height - margin).coerceAtLeast(100f)
        val sx = availW / vm.canvasWidth.toFloat()
        val sy = availH / vm.canvasHeight.toFloat()
        vm.zoomScale = minOf(sx, sy).coerceIn(0.15f, 8f)
        vm.panX = width * 0.5f
        vm.panY = height * 0.5f
        vm.canvasRotationDeg = 0f
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (oldw == 0 || oldh == 0) {
            fitCanvasToViewport()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val dark = PvTheme.dark
        surroundPaint.color = if (dark) Color.BLACK else 0xFFCCCCCC.toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), surroundPaint)

        val bmp = vm.compositedBitmap
        if (bmp == null || bmp.isRecycled) return

        buildDocumentMatrix()
        canvas.save()
        canvas.concat(docMatrix)

        if (!vm.guides.backgroundVisible) {
            canvas.drawRect(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat(), checkerPaint)
        }
        canvas.drawBitmap(bmp, 0f, 0f, bitmapPaint)
        canvas.drawRect(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat(), borderPaint)

        drawGuidesOverlay(canvas, bmp.width.toFloat(), bmp.height.toFloat())
        if (vm.activeSelection.isActive) {
            canvas.drawPath(vm.activeSelection.path, selectionPaint)
        }
        canvas.restore()
    }

    private fun buildDocumentMatrix() {
        docMatrix.reset()
        val cw = vm.canvasWidth * 0.5f
        val ch = vm.canvasHeight * 0.5f
        docMatrix.postTranslate(-cw, -ch)
        val fx = if (vm.guides.flipHorizontal) -1f else 1f
        val fy = if (vm.guides.flipVertical) -1f else 1f
        docMatrix.postScale(vm.zoomScale * fx, vm.zoomScale * fy)
        docMatrix.postRotate(vm.canvasRotationDeg)
        docMatrix.postTranslate(vm.panX, vm.panY)
        docMatrix.invert(inverseMatrix)
    }

    private fun screenToCanvas(sx: Float, sy: Float): Pair<Float, Float> {
        buildDocumentMatrix()
        mapPointsScratch[0] = sx
        mapPointsScratch[1] = sy
        inverseMatrix.mapPoints(mapPointsScratch)
        return mapPointsScratch[0] to mapPointsScratch[1]
    }

    private fun drawGuidesOverlay(canvas: Canvas, w: Float, h: Float) {
        val g = vm.guides
        val step = g.gridSpacingPx.coerceIn(24f, 400f)
        when (g.gridMode) {
            GridGuideMode.SQUARE_2D -> {
                var x = step
                while (x < w) {
                    canvas.drawLine(x, 0f, x, h, guidePaint)
                    x += step
                }
                var y = step
                while (y < h) {
                    canvas.drawLine(0f, y, w, y, guidePaint)
                    y += step
                }
            }
            GridGuideMode.ISOMETRIC -> {
                var x = -h
                while (x < w + h) {
                    canvas.drawLine(x, 0f, x + h * 0.577f, h, guidePaint)
                    canvas.drawLine(x, h, x + h * 0.577f, 0f, guidePaint)
                    x += step * 1.2f
                }
            }
            GridGuideMode.PERSPECTIVE_2PT -> {
                val horizonY = h * 0.45f
                canvas.drawLine(0f, horizonY, w, horizonY, guidePaint)
                for (i in 0..8) {
                    val tx = w * (i / 8f)
                    canvas.drawLine(0f, horizonY, tx, 0f, guidePaint)
                    canvas.drawLine(0f, horizonY, tx, h, guidePaint)
                    canvas.drawLine(w, horizonY, tx, 0f, guidePaint)
                    canvas.drawLine(w, horizonY, tx, h, guidePaint)
                }
            }
            GridGuideMode.OFF -> {}
        }

        when (g.symmetryMode) {
            SymmetryMode.VERTICAL -> canvas.drawLine(w * 0.5f, 0f, w * 0.5f, h, symmetryPaint)
            SymmetryMode.HORIZONTAL -> canvas.drawLine(0f, h * 0.5f, w, h * 0.5f, symmetryPaint)
            SymmetryMode.QUADRANT -> {
                canvas.drawLine(w * 0.5f, 0f, w * 0.5f, h, symmetryPaint)
                canvas.drawLine(0f, h * 0.5f, w, h * 0.5f, symmetryPaint)
            }
            SymmetryMode.RADIAL_8 -> {
                val cx = w * 0.5f; val cy = h * 0.5f
                val radius = maxOf(w, h)
                for (k in 0 until 4) {
                    val ang = k * (PI / 4.0)
                    val dx = (cos(ang) * radius).toFloat()
                    val dy = (sin(ang) * radius).toFloat()
                    canvas.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, symmetryPaint)
                }
            }
            SymmetryMode.OFF -> {}
        }

        if (g.rulerVisible) {
            val cx = w * 0.5f; val cy = h * 0.5f
            val rad = g.rulerAngleDeg * PI.toFloat() / 180f
            val len = maxOf(w, h)
            val dx = cos(rad) * len
            val dy = sin(rad) * len
            canvas.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, rulerPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        runCatching { requestUnbufferedDispatch(event) }
        runCatching { predictor?.record(event) }

        if (vm.inGallery || vm.compositedBitmap == null) return false
        val cal = vm.stylusCalibration
        val action = event.actionMasked

        // Dismiss transient studio popovers automatically when user begins drawing on canvas
        if (action == MotionEvent.ACTION_DOWN &&
            vm.activePanel != StudioPanel.NONE &&
            vm.activePanel != StudioPanel.SELECTION_BAR &&
            vm.activePanel != StudioPanel.TRANSFORM_BAR
        ) {
            vm.activePanel = StudioPanel.NONE
        }

        if (event.pointerCount >= 2) {
            if (activeStrokePointerId != -1) {
                vm.onEndStroke()
                activeStrokePointerId = -1
            }
            if (cal.fingerNavigationEnabled) {
                handleMultiTouch(event)
                return true
            }
        }

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                val idx = event.actionIndex
                if (StylusHardware.isPalmEvent(event, idx, cal.palmRejectionStrict)) return false
                val tool = StylusHardware.mapToolType(event.getToolType(idx))
                if (cal.stylusOnlyDrawing && tool == PointerToolKind.FINGER) {
                    isMultiTouchNav = false
                    // Return true on ACTION_DOWN so 2nd finger pointer events still deliver for pan/pinch!
                    return cal.fingerNavigationEnabled
                }

                val btnMask = event.buttonState
                if ((btnMask and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0) {
                    if (triggerStylusButton(cal.primaryButtonAction, event.getX(idx), event.getY(idx))) {
                        return true
                    }
                }
                if ((btnMask and MotionEvent.BUTTON_STYLUS_SECONDARY) != 0) {
                    if (triggerStylusButton(cal.secondaryButtonAction, event.getX(idx), event.getY(idx))) {
                        return true
                    }
                }

                val (cx, cy) = screenToCanvas(event.getX(idx), event.getY(idx))
                when (vm.activeTool) {
                    ToolMode.EYEDROPPER -> {
                        vm.sampleEyedropperAt(cx, cy)
                        return true
                    }
                    ToolMode.FLOOD_FILL -> {
                        vm.applyColorDropAt(cx, cy)
                        return true
                    }
                    ToolMode.SELECTION -> {
                        if (vm.activeSelection.shapeMode == SelectionShapeMode.POLYGON) {
                            if (!polyActive) {
                                selPath = Path().apply { moveTo(cx, cy) }
                                polyActive = true
                            } else {
                                selPath.lineTo(cx, cy)
                            }
                            val copyPath = Path(selPath)
                            val rf = RectF()
                            copyPath.computeBounds(rf, true)
                            vm.activeSelection = vm.activeSelection.copy(
                                path = copyPath,
                                bounds = Rect(rf.left.toInt(), rf.top.toInt(), rf.right.toInt(), rf.bottom.toInt()),
                                isActive = true,
                            )
                            invalidate()
                        } else {
                            polyActive = false
                            selStartX = cx; selStartY = cy
                            selPath = Path().apply { moveTo(cx, cy) }
                        }
                        return true
                    }
                    ToolMode.TRANSFORM -> {
                        lastTransformX = cx; lastTransformY = cy
                        return true
                    }
                    else -> {
                        polyActive = false
                        activeStrokePointerId = event.getPointerId(idx)
                        val sample = extractSample(event, idx, cx, cy)
                        val snap = updateTelemetry(event, idx, tool, sample.pressure)
                        vm.onBeginStroke(sample, snap)
                        invalidate()
                        return true
                    }
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (isMultiTouchNav && event.pointerCount >= 2) {
                    handleMultiTouch(event)
                    return true
                }
                if (vm.activeTool == ToolMode.SELECTION) {
                    if (vm.activeSelection.shapeMode == SelectionShapeMode.POLYGON) return true
                    val (cx, cy) = screenToCanvas(event.x, event.y)
                    val updated = Path()
                    val r = RectF(
                        minOf(selStartX, cx),
                        minOf(selStartY, cy),
                        maxOf(selStartX, cx),
                        maxOf(selStartY, cy),
                    )
                    when (vm.activeSelection.shapeMode) {
                        SelectionShapeMode.RECTANGLE -> updated.addRect(r, Path.Direction.CW)
                        SelectionShapeMode.ELLIPSE -> updated.addOval(r, Path.Direction.CW)
                        SelectionShapeMode.FREEHAND -> {
                            selPath.lineTo(cx, cy)
                            updated.set(selPath)
                        }
                        SelectionShapeMode.POLYGON -> {}
                    }
                    val rf = RectF()
                    updated.computeBounds(rf, true)
                    val bounds = Rect(rf.left.toInt(), rf.top.toInt(), rf.right.toInt(), rf.bottom.toInt())
                    vm.activeSelection = vm.activeSelection.copy(path = updated, bounds = bounds, isActive = true)
                    invalidate()
                    return true
                }
                if (vm.activeTool == ToolMode.TRANSFORM) {
                    val (cx, cy) = screenToCanvas(event.x, event.y)
                    vm.transformOffsetX += (cx - lastTransformX)
                    vm.transformOffsetY += (cy - lastTransformY)
                    lastTransformX = cx; lastTransformY = cy
                    vm.applyTransformPreview()
                    invalidate()
                    return true
                }
                if (vm.activeTool == ToolMode.EYEDROPPER) {
                    val (cx, cy) = screenToCanvas(event.x, event.y)
                    vm.sampleEyedropperAt(cx, cy)
                    return true
                }

                if (activeStrokePointerId == -1) return isMultiTouchNav
                val pIdx = event.findPointerIndex(activeStrokePointerId)
                if (pIdx < 0) return false
                val tool = StylusHardware.mapToolType(event.getToolType(pIdx))
                if (tool == PointerToolKind.ERASER_TIP && vm.activeTool != ToolMode.ERASER) {
                    vm.selectTool(ToolMode.ERASER)
                }

                for (h in 0 until event.historySize) {
                    val (hx, hy) = screenToCanvas(event.getHistoricalX(pIdx, h), event.getHistoricalY(pIdx, h))
                    val rawP = event.getHistoricalPressure(pIdx, h)
                    val hTilt = event.getHistoricalAxisValue(MotionEvent.AXIS_TILT, pIdx, h)
                    val hOrient = event.getHistoricalAxisValue(MotionEvent.AXIS_ORIENTATION, pIdx, h)
                    val hSample = makeCalibratedSample(
                        hx, hy, rawP, hTilt, hOrient,
                        event.getHistoricalEventTime(h) / 1000.0,
                        tool,
                    )
                    val snap = updateTelemetry(event, pIdx, tool, hSample.pressure)
                    vm.onMoveStroke(hSample, snap)
                }

                val (cx, cy) = screenToCanvas(event.getX(pIdx), event.getY(pIdx))
                val sample = extractSample(event, pIdx, cx, cy)
                val snap = updateTelemetry(event, pIdx, tool, sample.pressure)
                vm.onMoveStroke(sample, snap)
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isMultiTouchNav) {
                    if (!multiTouchMoved && (System.currentTimeMillis() - multiTouchStartMs) < 280L) {
                        vm.undo()
                    }
                    isMultiTouchNav = false
                    invalidate()
                    return true
                }
                if (activeStrokePointerId != -1) {
                    activeStrokePointerId = -1
                    vm.onEndStroke()
                    invalidate()
                }
                if (vm.activeTool == ToolMode.SELECTION &&
                    vm.activeSelection.shapeMode == SelectionShapeMode.FREEHAND &&
                    vm.activeSelection.isActive
                ) {
                    selPath.close()
                    vm.activeSelection = vm.activeSelection.copy(path = Path(selPath), isActive = true)
                    invalidate()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun handleMultiTouch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount == 2) {
                    isMultiTouchNav = true
                    multiTouchStartMs = System.currentTimeMillis()
                    multiTouchMoved = false
                    prevSpan = hypot(event.getX(1) - event.getX(0), event.getY(1) - event.getY(0)).coerceAtLeast(1f)
                    prevAngle = atan2(event.getY(1) - event.getY(0), event.getX(1) - event.getX(0))
                    prevMidX = (event.getX(0) + event.getX(1)) * 0.5f
                    prevMidY = (event.getY(0) + event.getY(1)) * 0.5f
                }
            }
            MotionEvent.ACTION_MOVE -> if (event.pointerCount >= 2) {
                val curSpan = hypot(event.getX(1) - event.getX(0), event.getY(1) - event.getY(0)).coerceAtLeast(1f)
                val curAngle = atan2(event.getY(1) - event.getY(0), event.getX(1) - event.getX(0))
                val midX = (event.getX(0) + event.getX(1)) * 0.5f
                val midY = (event.getY(0) + event.getY(1)) * 0.5f

                val spanRatio = curSpan / prevSpan
                val dMid = hypot(midX - prevMidX, midY - prevMidY)
                if (dMid > 6f || kotlin.math.abs(spanRatio - 1f) > 0.03f) {
                    multiTouchMoved = true
                }

                vm.zoomScale = (vm.zoomScale * spanRatio).coerceIn(0.15f, 12f)
                val dAngleDeg = ((curAngle - prevAngle) * 180f / PI.toFloat())
                vm.canvasRotationDeg = (vm.canvasRotationDeg + dAngleDeg) % 360f
                vm.panX += (midX - prevMidX)
                vm.panY += (midY - prevMidY)

                prevSpan = curSpan
                prevAngle = curAngle
                prevMidX = midX
                prevMidY = midY
                invalidate()
            }
            MotionEvent.ACTION_POINTER_UP -> if (event.pointerCount <= 2) {
                if (!multiTouchMoved && (System.currentTimeMillis() - multiTouchStartMs) < 280L) {
                    vm.undo()
                    invalidate()
                }
                isMultiTouchNav = false
            }
        }
    }

    private fun triggerStylusButton(action: StylusButtonAction, screenX: Float, screenY: Float): Boolean {
        val (cx, cy) = screenToCanvas(screenX, screenY)
        return when (action) {
            StylusButtonAction.EYEDROPPER -> {
                vm.sampleEyedropperAt(cx, cy); true
            }
            StylusButtonAction.ERASER_TOGGLE -> {
                vm.selectTool(if (vm.activeTool == ToolMode.ERASER) ToolMode.BRUSH else ToolMode.ERASER); true
            }
            StylusButtonAction.UNDO -> {
                vm.undo(); true
            }
            StylusButtonAction.BRUSH_SIZE_QUICK -> {
                vm.activePanel = StudioPanel.BRUSH_LIBRARY; true
            }
            StylusButtonAction.NONE -> false
        }
    }

    private fun extractSample(event: MotionEvent, pIdx: Int, canvasX: Float, canvasY: Float): StrokeInputSample {
        val tool = StylusHardware.mapToolType(event.getToolType(pIdx))
        val rawP = event.getPressure(pIdx)
        val tilt = event.getAxisValue(MotionEvent.AXIS_TILT, pIdx)
        val orient = event.getAxisValue(MotionEvent.AXIS_ORIENTATION, pIdx)
        return makeCalibratedSample(canvasX, canvasY, rawP, tilt, orient, event.eventTime / 1000.0, tool)
    }

    private fun makeCalibratedSample(
        cx: Float,
        cy: Float,
        rawPressure: Float,
        tiltRad: Float,
        orientRad: Float,
        timeSec: Double,
        tool: PointerToolKind,
    ): StrokeInputSample {
        val cal = vm.stylusCalibration
        val hwPressure = vm.stylusHardware.supportsPressure || (tool == PointerToolKind.STYLUS && rawPressure != 1f)
        val adjPressure = cal.calibratePressure(rawPressure, hwPressure)
        val tiltMag = if (cal.tiltSensitivityEnabled) sin(tiltRad) * cal.tiltStrength else 0f
        return StrokeInputSample(
            x = cx,
            y = cy,
            pressure = adjPressure,
            tiltX = tiltMag * cos(orientRad),
            tiltY = tiltMag * sin(orientRad),
            orientation = orientRad,
            timeSec = timeSec,
        )
    }

    private fun updateTelemetry(
        event: MotionEvent,
        pIdx: Int,
        tool: PointerToolKind,
        calibratedP: Float,
    ): StylusTelemetrySnapshot {
        sampleCounter++
        rateWindowCount++
        val nowNs = System.nanoTime()
        if (rateWindowStartNs == 0L) rateWindowStartNs = nowNs
        val elapsedNs = nowNs - rateWindowStartNs
        if (elapsedNs >= 500_000_000L) {
            measuredHz = ((rateWindowCount * 1_000_000_000L) / elapsedNs).toInt()
            rateWindowCount = 0
            rateWindowStartNs = nowNs
        }
        val rawP = event.getPressure(pIdx)
        peakPressure = maxOf(peakPressure, rawP)
        val tiltDeg = event.getAxisValue(MotionEvent.AXIS_TILT, pIdx) * 180f / PI.toFloat()
        val orientDeg = event.getAxisValue(MotionEvent.AXIS_ORIENTATION, pIdx) * 180f / PI.toFloat()
        val distMm = event.getAxisValue(MotionEvent.AXIS_DISTANCE, pIdx)
        return StylusTelemetrySnapshot(
            lastTool = tool,
            rawPressure = rawP,
            calibratedPressure = calibratedP,
            tiltDeg = tiltDeg,
            orientationDeg = orientDeg,
            hoverDistanceMm = distMm,
            buttonStateMask = event.buttonState,
            sampledHz = measuredHz,
            sampleCount = sampleCounter,
            peakRawPressure = peakPressure,
        )
    }
}
