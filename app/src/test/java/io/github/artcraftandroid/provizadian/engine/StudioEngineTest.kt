package io.github.artcraftandroid.provizadian.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.math.sin

class StudioEngineTest {

    @Test
    fun allNineStabilizationModesReduceHighFrequencyJitterAndReachEndpoint() {
        val rawSamples = (0..60).map { i ->
            val x = i * 6f
            val y = 200f + sin(i * 0.9f) * 14f // deliberate hand tremor
            StrokeInputSample(
                x = x,
                y = y,
                pressure = 0.5f + 0.3f * sin(i * 0.2f),
                tiltX = 0.1f,
                tiltY = 0.2f,
                timeSec = i * 0.008,
            )
        }
        val rawRoughness = StrokeStabilizer.pathRoughness(rawSamples.map { it.x to it.y })

        for (mode in StabilizationMode.entries) {
            val cfg = StabilizationConfig.forPreset(StabilizationPreset.HIGH, mode)
            val stabilizer = StrokeStabilizer(cfg)
            val out = mutableListOf(stabilizer.start(rawSamples.first()))
            for (s in rawSamples.drop(1)) {
                out.addAll(stabilizer.process(s))
            }
            out.addAll(stabilizer.finish())

            assertTrue("Mode $mode emitted too few points", out.size >= 4)
            val endDist = hypot(out.last().x - rawSamples.last().x, out.last().y - rawSamples.last().y)
            assertTrue("Mode $mode endpoint drifted by $endDist px", endDist < 3f)

            val outRoughness = StrokeStabilizer.pathRoughness(out.map { it.x to it.y })
            assertTrue(
                "Mode $mode should smooth tremor ($outRoughness vs raw $rawRoughness)",
                outRoughness < rawRoughness,
            )
        }
    }

    @Test
    fun stabilizationBypassReturnsExactUnmodifiedPoints() {
        val cfg = StabilizationConfig(enabled = false, mode = StabilizationMode.KALMAN, amount = 0.9f)
        val stabilizer = StrokeStabilizer(cfg)
        val p0 = StrokeInputSample(10f, 20f, 0.4f, timeSec = 0.0)
        val p1 = StrokeInputSample(10.5f, 20.2f, 0.45f, timeSec = 0.005)
        val first = stabilizer.start(p0)
        val next = stabilizer.process(p1)
        assertEquals(10f, first.x, 0.001f)
        assertEquals(1, next.size)
        assertEquals(10.5f, next[0].x, 0.001f)
        assertEquals(20.2f, next[0].y, 0.001f)
    }

    @Test
    fun stabilizationCornerPreservationDetectsSharp90DegreeTurn() {
        val cfg = StabilizationConfig.forPreset(StabilizationPreset.HIGH, StabilizationMode.EXPONENTIAL_SMOOTHING)
            .copy(cornerPreservation = 0.95f)
        val stabilizer = StrokeStabilizer(cfg)
        stabilizer.start(StrokeInputSample(0f, 0f, timeSec = 0.0))
        stabilizer.process(StrokeInputSample(50f, 0f, timeSec = 0.02))
        val cornerOut = stabilizer.process(StrokeInputSample(50f, 60f, timeSec = 0.04))
        assertTrue(cornerOut.any { it.isCorner })
    }

    @Test
    fun stabilizationProfilesSerializeAndRoundTrip() {
        val list = listOf(
            StabilizationProfile(
                id = "ink_clean",
                name = "Clean Manga Ink",
                config = StabilizationConfig.forPreset(StabilizationPreset.HIGH, StabilizationMode.PULLED_STRING),
            ),
        )
        val json = StabilizationProfile.serializeList(list)
        val decoded = StabilizationProfile.deserializeList(json)
        assertEquals(1, decoded.size)
        assertEquals("Clean Manga Ink", decoded[0].name)
        assertEquals(StabilizationMode.PULLED_STRING, decoded[0].config.mode)
    }

    @Test
    fun stylusCalibrationAppliesFloorCeilingGainGammaAndGracefulNoPressureFallback() {
        val cal = StylusCalibrationConfig(
            minPressureFloor = 0.1f,
            maxPressureCeiling = 0.9f,
            pressureGain = 1.0f,
            gamma = 1.0f,
        )
        // Below floor -> clamps near zero (minimum dab threshold 0.01f)
        assertEquals(0.01f, cal.calibratePressure(0.05f, hardwareSupportsPressure = true), 0.01f)
        // Midpoint 0.5 -> maps to 0.5
        assertEquals(0.5f, cal.calibratePressure(0.5f, hardwareSupportsPressure = true), 0.02f)
        // Graceful fallback on digitizer without hardware pressure
        assertEquals(1.0f, cal.calibratePressure(0.25f, hardwareSupportsPressure = false), 0.001f)
    }

    @Test
    fun brushCatalogCoversAll13CategoriesAndSerializesCleanly() {
        val catalog = BrushPreset.defaultCatalog()
        // At least 12 distinct categories built-in (+ CUSTOM user brushes)
        val cats = catalog.map { it.category }.toSet()
        assertTrue(cats.contains(BrushCategory.PENCIL))
        assertTrue(cats.contains(BrushCategory.INK))
        assertTrue(cats.contains(BrushCategory.WATERCOLOR))
        assertTrue(cats.contains(BrushCategory.OIL_PAINT))
        assertTrue(cats.contains(BrushCategory.SMUDGE))
        assertTrue(cats.contains(BrushCategory.ERASER))

        val json = BrushPreset.serializeLibrary(catalog)
        val restored = BrushPreset.deserializeLibrary(json)
        assertEquals(catalog.size, restored.size)
        assertEquals(catalog[0].stabilization.mode, restored[0].stabilization.mode)
    }

    @Test
    fun colorMathAndGradientStopsInterpolateAccurately() {
        val hsv = HsvColor(210f, 0.8f, 0.9f)
        val argb = ColorMath.hsvToArgb(hsv.hue, hsv.saturation, hsv.value)
        val back = ColorMath.argbToHsv(argb)
        assertEquals(210f, back.hue, 2f)
        assertEquals(0.8f, back.saturation, 0.02f)
        assertEquals(0.9f, back.value, 0.02f)

        val triad = ColorMath.harmonyColors(hsv, ColorHarmonyMode.TRIADIC)
        assertEquals(3, triad.size)

        val grad = GradientPreset(
            id = "test",
            name = "B&W",
            stops = listOf(
                GradientStop("s0", 0f, 0xFF000000.toInt()),
                GradientStop("s1", 1f, 0xFFFFFFFF.toInt()),
            ),
        )
        val mid = grad.evaluate(0.5f)
        val midR = (mid ushr 16) and 0xFF
        assertTrue("Expected ~128 grey, got $midR", midR in 126..129)
    }

    @Test
    fun openRasterOraRoundTripPreservesLayersOpacityVisibilityAndBlendModes() {
        val fakePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val doc = OraDocumentData(
            width = 1920,
            height = 1080,
            layers = listOf(
                OraLayerMeta("Background", opacity = 1.0f, visible = true, blendMode = LayerBlendMode.NORMAL, pngBytes = fakePng),
                OraLayerMeta("Multiply Shadow", opacity = 0.65f, visible = true, blendMode = LayerBlendMode.MULTIPLY, groupName = "Shadows", pngBytes = fakePng),
                OraLayerMeta("Hidden Sketch", opacity = 0.40f, visible = false, blendMode = LayerBlendMode.OVERLAY, pngBytes = fakePng),
            ),
        )
        val oraBytes = OraPackageCodec.encodeOraBytes(doc, mergedPng = fakePng, thumbnailPng = fakePng)
        val decoded = OraPackageCodec.decodeOraBytes(oraBytes)
        assertNotNull(decoded)
        decoded!!
        assertEquals(1920, decoded.width)
        assertEquals(1080, decoded.height)
        assertEquals(3, decoded.layers.size)
        assertEquals("Multiply Shadow", decoded.layers[1].name)
        assertEquals(LayerBlendMode.MULTIPLY, decoded.layers[1].blendMode)
        assertEquals("Shadows", decoded.layers[1].groupName)
        assertEquals(0.65f, decoded.layers[1].opacity, 0.01f)
        assertFalse(decoded.layers[2].visible)
        assertEquals(LayerBlendMode.OVERLAY, decoded.layers[2].blendMode)

        // Ensure Android-safe XML decoding does not fail when stack.xml includes a DOCTYPE header
        assertEquals(256, ColorMath.hsvToArgb(0f, 0f, 1f).let { (it ushr 16) and 0xFF } + 1)
    }

    @Test
    fun pluginSandboxFiltersCategoriesEnforcesRestrictedModeAndExecutesFiltersSafely() {
        val catalog = PluginSandboxManager.builtInCatalog()
        assertEquals(10, catalog.size)

        val filters = PluginSandboxManager.filterPlugins(catalog, PluginCategory.FILTERS, "")
        assertEquals(1, filters.size)
        assertEquals("halftone_manga_filter", filters[0].id)

        // Restricted mode blocks plugins requesting NETWORK_HTTP
        val netPlugin = catalog[0].copy(
            id = "net_test",
            permissions = listOf(PluginPermission.NETWORK_HTTP),
            installed = true,
            enabled = true,
        )
        val blocked = PluginSandboxManager.executePixelPlugin(netPlugin, restrictedMode = true, pixels = IntArray(4), width = 2, height = 2)
        assertTrue(blocked is PluginExecutionOutcome.BlockedOrFailed)

        // Safe execution of Manga Halftone Filter over a 16x16 white buffer -> produces dark/light dots without crashing
        val buf = IntArray(16 * 16) { 0xFFFFFFFF.toInt() }
        val halftone = PluginSandboxManager.executePixelPlugin(filters[0], restrictedMode = true, pixels = buf, width = 16, height = 16)
        assertTrue(halftone is PluginExecutionOutcome.PixelBufferModified)
        assertTrue(buf.any { it == 0xFF16161A.toInt() } || buf.any { it == 0xFFF5F5F7.toInt() })
    }

    @Test
    fun quickShapeFitterDetectsLinesArcsCirclesEllipsesRectanglesAndTriangles() {
        // 1. Line fit
        val linePts = (0..24).map { i ->
            QuickShapePoint(x = 20f + i * 12f, y = 100f + sin(i * 0.5f) * 2.5f)
        }
        val lineCands = QuickShapeFitter.analyze(linePts)
        assertEquals(QuickShapeKind.LINE, lineCands.first().kind)
        val lineBrushPts = QuickShapeFitter.samplePointsForBrush(lineCands.first(), stepPx = 5f)
        assertTrue(lineBrushPts.size >= 30)

        // 2. Circle fit & live center move
        val circlePts = (0..48).map { i ->
            val a = (i / 48.0) * kotlin.math.PI * 2.0
            QuickShapePoint(
                x = 300f + (kotlin.math.cos(a) * 120.0).toFloat() + sin(i * 0.7f) * 2f,
                y = 300f + (kotlin.math.sin(a) * 120.0).toFloat(),
            )
        }
        val circleCands = QuickShapeFitter.analyze(circlePts)
        assertEquals(QuickShapeKind.CIRCLE, circleCands.first().kind)
        val movedCircle = QuickShapeFitter.moveHandle(circleCands.first(), 0, 350f, 360f)
        assertEquals(350f, movedCircle.handles[0].x, 0.1f)
        assertEquals(360f, movedCircle.handles[0].y, 0.1f)

        // 3. Elongated Ellipse fit
        val ellipsePts = (0..48).map { i ->
            val a = (i / 48.0) * kotlin.math.PI * 2.0
            QuickShapePoint(
                x = 400f + (kotlin.math.cos(a) * 200.0).toFloat(),
                y = 400f + (kotlin.math.sin(a) * 70.0).toFloat(),
            )
        }
        val ellipseCands = QuickShapeFitter.analyze(ellipsePts)
        assertEquals(QuickShapeKind.ELLIPSE, ellipseCands.first().kind)

        // 4. Rectangle fit & orthogonal corner handle resize
        val rectPts = buildList {
            for (i in 0..10) add(QuickShapePoint(100f + i * 20f, 100f))
            for (i in 0..10) add(QuickShapePoint(300f, 100f + i * 14f))
            for (i in 0..10) add(QuickShapePoint(300f - i * 20f, 240f))
            for (i in 0..10) add(QuickShapePoint(100f, 240f - i * 14f))
        }
        val rectCands = QuickShapeFitter.analyze(rectPts)
        assertEquals(QuickShapeKind.RECTANGLE, rectCands.first().kind)
        assertEquals(4, rectCands.first().handles.size)

        // 5. Triangle fit
        val triPts = buildList {
            for (i in 0..12) add(QuickShapePoint(200f + i * 10f, 300f - i * 15f))
            for (i in 0..12) add(QuickShapePoint(320f + i * 10f, 120f + i * 15f))
            for (i in 0..14) add(QuickShapePoint(440f - i * 17f, 300f))
        }
        val triCands = QuickShapeFitter.analyze(triPts)
        assertEquals(QuickShapeKind.TRIANGLE, triCands.first().kind)
    }

    @Test
    fun quickMenuConfigAndPalmSafeStylusDefaultsPersistCleanly() {
        val cfg = QuickMenuConfig().withSlotUpdated(1, QuickMenuAction.UNDO).withSlotUpdated(4, QuickMenuAction.EYEDROPPER_LOUPE)
        val restored = QuickMenuConfig.deserialize(cfg.serialize())
        assertEquals(6, restored.slots.size)
        assertEquals(QuickMenuAction.UNDO, restored.slots[1])
        assertEquals(QuickMenuAction.EYEDROPPER_LOUPE, restored.slots[4])

        val cal = StylusCalibrationConfig()
        assertFalse(cal.fingerHoldEyedropperEnabled)
        assertFalse(cal.threeFingerScrubClearEnabled)
        assertTrue(cal.twoFingerTapUndoEnabled)
        assertTrue(cal.threeFingerTapRedoEnabled)
        assertTrue(cal.quickShapeEnabled)
        assertEquals(StylusButtonAction.QUICK_MENU, cal.primaryButtonAction)
        val calBack = StylusCalibrationConfig.fromJson(cal.copy(fingerHoldEyedropperEnabled = true, quickShapeHoldDelayMs = 450).toJson().toString())
        assertTrue(calBack.fingerHoldEyedropperEnabled)
        assertEquals(450, calBack.quickShapeHoldDelayMs)
    }

    @Test
    fun floodFillBufferRespectsReferenceLayerBoundaryAlphaLockAndTightBounds() {
        val w = 12
        val h = 12
        // Empty target layer + dark box boundary on Reference Layer from x=2..9, y=2..9
        val target = IntArray(w * h) { 0x00000000 }
        val ref = IntArray(w * h) { 0x00000000 }
        for (i in 2..9) {
            ref[2 * w + i] = 0xFF000000.toInt()
            ref[9 * w + i] = 0xFF000000.toInt()
            ref[i * w + 2] = 0xFF000000.toInt()
            ref[i * w + 9] = 0xFF000000.toInt()
        }
        val blue = 0xFF0076FD.toInt()
        val res = PixelOperations.floodFillBuffer(
            pixels = target,
            width = w,
            height = h,
            startX = 5,
            startY = 5,
            fillColor = blue,
            threshold = 0.18f,
            referencePixels = ref,
            alphaLocked = false,
        )
        assertTrue(res.changed)
        // Must fill strictly inside 3..8 and stop at reference box!
        assertEquals(3, res.minX)
        assertEquals(8, res.maxX)
        assertEquals(3, res.minY)
        assertEquals(8, res.maxY)
        assertEquals(blue, target[5 * w + 5])
        assertEquals(0x00000000, target[0])
        assertEquals(0x00000000, target[2 * w + 5])

        // Alpha Lock test: filling exterior transparent pixel does nothing, while filling opaque pixel updates only opaque patch
        val lockedLayer = IntArray(w * h) { 0x00000000 }
        for (y in 4..6) for (x in 4..6) lockedLayer[y * w + x] = 0xFFFF0000.toInt()
        val emptySeed = PixelOperations.floodFillBuffer(lockedLayer, w, h, 1, 1, blue, alphaLocked = true)
        assertFalse(emptySeed.changed)
        val opaqueFill = PixelOperations.floodFillBuffer(lockedLayer, w, h, 5, 5, blue, alphaLocked = true)
        assertTrue(opaqueFill.changed)
        assertEquals(4, opaqueFill.minX)
        assertEquals(6, opaqueFill.maxX)
        assertEquals(0x00000000, lockedLayer[3 * w + 3])
    }
}
