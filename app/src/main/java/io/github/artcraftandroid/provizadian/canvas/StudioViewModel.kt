package io.github.artcraftandroid.provizadian.canvas

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.Rect
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.artcraftandroid.provizadian.engine.ActiveSelection
import io.github.artcraftandroid.provizadian.engine.BrushCategory
import io.github.artcraftandroid.provizadian.engine.BrushPreset
import io.github.artcraftandroid.provizadian.engine.BrushRenderer
import io.github.artcraftandroid.provizadian.engine.CanvasGuidesState
import io.github.artcraftandroid.provizadian.engine.ColorMath
import io.github.artcraftandroid.provizadian.engine.ColorPalette
import io.github.artcraftandroid.provizadian.engine.ExportFormat
import io.github.artcraftandroid.provizadian.engine.FormatsExporter
import io.github.artcraftandroid.provizadian.engine.GradientPreset
import io.github.artcraftandroid.provizadian.engine.GridGuideMode
import io.github.artcraftandroid.provizadian.engine.HsvColor
import io.github.artcraftandroid.provizadian.engine.LayerBlendMode
import io.github.artcraftandroid.provizadian.engine.LayerCompositor
import io.github.artcraftandroid.provizadian.engine.LayerMeta
import io.github.artcraftandroid.provizadian.engine.LayerNode
import io.github.artcraftandroid.provizadian.engine.OraDocumentData
import io.github.artcraftandroid.provizadian.engine.OraLayerMeta
import io.github.artcraftandroid.provizadian.engine.OraPackageCodec
import io.github.artcraftandroid.provizadian.engine.PixelOperations
import io.github.artcraftandroid.provizadian.engine.PluginCategory
import io.github.artcraftandroid.provizadian.engine.PluginExecutionOutcome
import io.github.artcraftandroid.provizadian.engine.PluginSandboxManager
import io.github.artcraftandroid.provizadian.engine.QuickMenuAction
import io.github.artcraftandroid.provizadian.engine.QuickMenuConfig
import io.github.artcraftandroid.provizadian.engine.QuickShapeCandidate
import io.github.artcraftandroid.provizadian.engine.QuickShapeFitter
import io.github.artcraftandroid.provizadian.engine.QuickShapePoint
import io.github.artcraftandroid.provizadian.engine.StabilizationConfig
import io.github.artcraftandroid.provizadian.engine.StabilizationPreset
import io.github.artcraftandroid.provizadian.engine.StabilizationProfile
import io.github.artcraftandroid.provizadian.engine.StabilizedPoint
import io.github.artcraftandroid.provizadian.engine.StrokeInputSample
import io.github.artcraftandroid.provizadian.engine.StrokeStabilizer
import io.github.artcraftandroid.provizadian.engine.StudioPluginDescriptor
import io.github.artcraftandroid.provizadian.engine.StylusCalibrationConfig
import io.github.artcraftandroid.provizadian.engine.StylusHardware
import io.github.artcraftandroid.provizadian.engine.StylusHardwareInfo
import io.github.artcraftandroid.provizadian.engine.StylusTelemetrySnapshot
import io.github.artcraftandroid.provizadian.engine.SymmetryMode
import io.github.artcraftandroid.provizadian.engine.UndoSnapshot
import io.github.artcraftandroid.provizadian.ui.PvTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

enum class ToolMode {
    BRUSH,
    SMUDGE,
    ERASER,
    EYEDROPPER,
    FLOOD_FILL,
    SELECTION,
    TRANSFORM,
}

enum class StudioPanel {
    NONE,
    ACTIONS,
    ADJUSTMENTS,
    SELECTION_BAR,
    TRANSFORM_BAR,
    BRUSH_LIBRARY,
    BRUSH_STUDIO,
    LAYERS,
    COLOR,
    GRADIENT_EDITOR,
    STABILIZATION,
    STYLUS_DIAGNOSTICS,
    PLUGIN_MANAGER,
}

data class ArtworkEntry(
    val id: String,
    val title: String,
    val width: Int,
    val height: Int,
    val dpi: Int,
    val modifiedAtMs: Long,
    val thumbnailPath: String,
    val oraPath: String,
)

data class CanvasPresetSpec(
    val name: String,
    val width: Int,
    val height: Int,
    val dpi: Int,
)

data class QuickShapeSession(
    val layerId: String,
    val candidates: List<QuickShapeCandidate>,
    val selectedIndex: Int,
    val meanPressure: Float,
    val meanTiltX: Float,
    val meanTiltY: Float,
    val brushSnapshot: BrushPreset,
) {
    val current: QuickShapeCandidate get() = candidates[selectedIndex.coerceIn(0, candidates.lastIndex)]
}

data class ColorDropDragState(
    val active: Boolean = false,
    val screenX: Float = 0f,
    val screenY: Float = 0f,
    val canvasX: Float = 0f,
    val canvasY: Float = 0f,
    val scrubbingThreshold: Boolean = false,
    val threshold: Float = 0.18f,
    val anchorScreenX: Float = 0f,
    val anchorCanvasX: Float = 0f,
    val anchorCanvasY: Float = 0f,
)

data class EyedropperLoupeState(
    val active: Boolean = false,
    val screenX: Float = 0f,
    val screenY: Float = 0f,
    val canvasX: Float = 0f,
    val canvasY: Float = 0f,
    val sampledArgb: Int = 0xFF000000.toInt(),
    val previousArgb: Int = 0xFF1A73E8.toInt(),
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("provizadian_studio", Context.MODE_PRIVATE)
    private val artworksDir = File(application.filesDir, "artworks").apply { mkdirs() }
    private val indexFile = File(artworksDir, "gallery_index.json")

    // Navigation & panels
    var inGallery by mutableStateOf(true)
    var isGalleryLoading by mutableStateOf(true)
    var isBusyMessage by mutableStateOf<String?>(null)
    var activePanel by mutableStateOf(StudioPanel.NONE)
    var activeTool by mutableStateOf(ToolMode.BRUSH)
    var statusBanner by mutableStateOf<String?>(null)
    var showNewCanvasSheet by mutableStateOf(false)
    var actionsTabIndex by mutableIntStateOf(0)

    // Gallery
    val artworks = mutableStateListOf<ArtworkEntry>()
    var currentArtworkId by mutableStateOf<String?>(null)
    var currentArtworkTitle by mutableStateOf("Untitled Artwork")
    var canvasWidth by mutableIntStateOf(2048)
    var canvasHeight by mutableIntStateOf(2048)
    var canvasDpi by mutableIntStateOf(300)

    val canvasPresets = listOf(
        CanvasPresetSpec("Tablet Screen", 2560, 1600, 264),
        CanvasPresetSpec("Square 2K", 2048, 2048, 300),
        CanvasPresetSpec("HD Sketch", 1920, 1200, 200),
        CanvasPresetSpec("4K Cinema", 3840, 2160, 300),
        CanvasPresetSpec("A4 Print (300 DPI)", 2480, 3508, 300),
    )

    // Viewport transform
    var zoomScale by mutableFloatStateOf(1f)
    var panX by mutableFloatStateOf(0f)
    var panY by mutableFloatStateOf(0f)
    var canvasRotationDeg by mutableFloatStateOf(0f)
    var fitRequestTrigger by mutableIntStateOf(0)

    // Document & layers
    val layers = mutableStateListOf<LayerNode>()
    var activeLayerIndex by mutableIntStateOf(0)
    var compositedBitmap: Bitmap? = null
        private set
    var documentRevision by mutableIntStateOf(0)
    var guides by mutableStateOf(CanvasGuidesState())
    var referenceBitmap by mutableStateOf<Bitmap?>(null)

    // Selection & Transform
    var activeSelection by mutableStateOf(ActiveSelection())
    var transformOffsetX by mutableFloatStateOf(0f)
    var transformOffsetY by mutableFloatStateOf(0f)
    var transformScale by mutableFloatStateOf(1f)
    var transformRotationDeg by mutableFloatStateOf(0f)
    private var transformBackup: Bitmap? = null

    // Undo / Redo (dirty-region compressed patches bounded to tablet RAM)
    private val undoStack = ArrayDeque<UndoSnapshot>()
    private val redoStack = ArrayDeque<UndoSnapshot>()
    var canUndo by mutableStateOf(false)
    var canRedo by mutableStateOf(false)
    private var strokeStartBackup: Bitmap? = null
    private val strokeDirtyRect = Rect()
    private var totalStrokesCount = 0

    // Brushes
    val brushes = mutableStateListOf<BrushPreset>()
    var selectedBrushId by mutableStateOf("studio_ink_pen")
    var selectedBrushCategory by mutableStateOf(BrushCategory.INK)
    var editingBrush by mutableStateOf<BrushPreset?>(null)

    // Color & Gradients
    var activeColorArgb by mutableIntStateOf(0xFF1A73E8.toInt())
    var activeHsv by mutableStateOf(ColorMath.argbToHsv(0xFF1A73E8.toInt()))
    var colorTabIndex by mutableIntStateOf(0)
    val palettes = mutableStateListOf<ColorPalette>()
    val gradients = mutableStateListOf<GradientPreset>()
    var selectedGradientId by mutableStateOf("venice")
    val recentColors = mutableStateListOf(
        0xFF141414.toInt(), 0xFFFFFFFF.toInt(), 0xFF0076FD.toInt(),
        0xFFE53935.toInt(), 0xFFFFB300.toInt(), 0xFF43A047.toInt(),
    )

    // Stabilization + Profiles
    var globalStabilizerOverride by mutableStateOf(false)
    var activeStabilization by mutableStateOf(StabilizationConfig.forPreset(StabilizationPreset.MEDIUM))
    val customStabilizationProfiles = mutableStateListOf<StabilizationProfile>()
    val stabilizer = StrokeStabilizer()
    private val brushRenderer = BrushRenderer()

    // Stylus hardware & calibration
    var stylusHardware by mutableStateOf(StylusHardwareInfo())
    var stylusCalibration by mutableStateOf(StylusCalibrationConfig())
    var stylusTelemetry by mutableStateOf(StylusTelemetrySnapshot())

    // Tactile Drawing UX: QuickShape, ColorDrop Drag, Loupe Eyedropper & QuickMenu
    private val strokeRawSamples = ArrayList<QuickShapePoint>(128)
    private var quickShapeBackup: Bitmap? = null
    private val quickShapeDirtyRect = Rect()
    var activeQuickShape by mutableStateOf<QuickShapeSession?>(null)
    var colorDropState by mutableStateOf(ColorDropDragState())
    var colorDropPreviewBitmap: Bitmap? = null
        private set
    private var colorDropPreviewJob: Job? = null
    var lastColorDropThreshold by mutableFloatStateOf(0.18f)
    var eyedropperLoupe by mutableStateOf(EyedropperLoupeState())
    var isModifierHeld by mutableStateOf(false)
    var preModifierTool: ToolMode? = null
    var quickMenuConfig by mutableStateOf(QuickMenuConfig())
    var showQuickMenu by mutableStateOf(false)
    var quickMenuCenterScreen by mutableStateOf<Pair<Float, Float>?>(null)
    var quickMenuEditingSlot by mutableStateOf<Int?>(null)
    var fitCanvasCallback: (() -> Unit)? = null

    // Plugin Manager
    var restrictedPluginMode by mutableStateOf(true)
    var selectedPluginCategory by mutableStateOf<PluginCategory?>(null)
    var pluginSearchQuery by mutableStateOf("")
    val plugins = mutableStateListOf<StudioPluginDescriptor>()

    val currentBrush: BrushPreset
        get() = brushes.firstOrNull { it.id == selectedBrushId }
            ?: brushes.firstOrNull()
            ?: BrushPreset.defaultCatalog().first()

    val currentLayer: LayerNode?
        get() = layers.getOrNull(activeLayerIndex)

    val selectedGradient: GradientPreset
        get() = gradients.firstOrNull { it.id == selectedGradientId }
            ?: gradients.firstOrNull()
            ?: GradientPreset.defaultLibrary().first()

    val heapBudgetMb: Int
        get() {
            val am = getApplication<Application>().getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            return (am?.largeMemoryClass ?: am?.memoryClass ?: 512).coerceAtLeast(128)
        }

    val adaptiveMaxCanvasPx: Int
        get() = when {
            heapBudgetMb <= 256 -> 2560
            heapBudgetMb <= 512 -> 4096
            else -> 6144
        }

    val estimatedLayerMemoryMb: Float
        get() = layers.sumOf {
            if (it.bitmap.isRecycled) 0L else it.bitmap.allocationByteCount.toLong()
        } / (1024f * 1024f)

    init {
        // Restore visual theme fast & synchronously so first frame has zero flicker
        PvTheme.dark = runCatching { prefs.getBoolean("dark_ui", true) }.getOrDefault(true)
        PvTheme.rightHandedLayout = runCatching { prefs.getBoolean("right_handed", true) }.getOrDefault(true)

        stylusHardware = runCatching { StylusHardware.probeStylusCapabilities(application) }
            .getOrDefault(StylusHardwareInfo())
        stylusCalibration = StylusCalibrationConfig.fromJson(prefs.getString("stylus_calibration_v1", "") ?: "")
        quickMenuConfig = QuickMenuConfig.deserialize(prefs.getString("quick_menu_slots_v1", "") ?: "")
        lastColorDropThreshold = prefs.getFloat("colordrop_threshold_v1", 0.18f).coerceIn(0.02f, 0.90f)

        loadPersistedBrushes()
        loadPersistedProfiles()
        loadPersistedGradients()
        palettes.addAll(ColorPalette.defaultPalettes())
        plugins.addAll(PluginSandboxManager.builtInCatalog())
        syncBrushToActiveTool(ToolMode.BRUSH)

        // Hydrate gallery & starter showcase asynchronously on IO dispatcher so onCreate renders in <15ms!
        viewModelScope.launch {
            loadGalleryAsync()
        }
    }

    // -------------------------------------------------------------------------
    // GALLERY & DOCUMENT LIFECYCLE
    // -------------------------------------------------------------------------

    private suspend fun loadGalleryAsync() {
        isGalleryLoading = true
        val loaded = withContext(Dispatchers.IO) {
            val items = mutableListOf<ArtworkEntry>()
            if (indexFile.exists()) {
                runCatching {
                    val arr = JSONArray(indexFile.readText())
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        items += ArtworkEntry(
                            id = o.getString("id"),
                            title = o.getString("title"),
                            width = o.getInt("width"),
                            height = o.getInt("height"),
                            dpi = o.optInt("dpi", 300),
                            modifiedAtMs = o.optLong("modifiedAtMs", System.currentTimeMillis()),
                            thumbnailPath = o.getString("thumbnailPath"),
                            oraPath = o.getString("oraPath"),
                        )
                    }
                }
            }
            if (items.isEmpty()) {
                createDefaultShowcaseArtworkOnIo()?.let { items += it }
            }
            items
        }
        artworks.clear()
        artworks.addAll(loaded)
        if (loaded.isNotEmpty() && !indexFile.exists()) {
            withContext(Dispatchers.IO) { saveGalleryIndexInternal(loaded) }
        }
        isGalleryLoading = false
    }

    private fun saveGalleryIndex() {
        val snapshot = artworks.toList()
        viewModelScope.launch(Dispatchers.IO) {
            saveGalleryIndexInternal(snapshot)
        }
    }

    private fun saveGalleryIndexInternal(items: List<ArtworkEntry>) {
        runCatching {
            val arr = JSONArray().apply {
                items.forEach { a ->
                    put(
                        JSONObject().apply {
                            put("id", a.id)
                            put("title", a.title)
                            put("width", a.width)
                            put("height", a.height)
                            put("dpi", a.dpi)
                            put("modifiedAtMs", a.modifiedAtMs)
                            put("thumbnailPath", a.thumbnailPath)
                            put("oraPath", a.oraPath)
                        },
                    )
                }
            }
            indexFile.writeText(arr.toString())
        }
    }

    private fun createDefaultShowcaseArtworkOnIo(): ArtworkEntry? = runCatching {
        val id = "welcome_studio"
        // Compact default dimensions fit cleanly within all Android tablet heaps (2GB - 16GB)
        val w = if (heapBudgetMb <= 256) 1280 else 1920
        val h = if (heapBudgetMb <= 256) 960 else 1440
        val bg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bg)
        val sky = Paint().apply {
            shader = android.graphics.LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(0xFF0E162B.toInt(), 0xFF1F4E78.toInt(), 0xFF3E8EB8.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                android.graphics.Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), sky)
        val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55FF9F0A.toInt() }
        c.drawCircle(w * 0.72f, h * 0.34f, w * 0.14f, accent)

        val fg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 12f
            strokeCap = Paint.Cap.ROUND
        }
        val path = Path().apply {
            moveTo(w * 0.16f, h * 0.62f)
            cubicTo(w * 0.32f, h * 0.28f, w * 0.58f, h * 0.74f, w * 0.84f, h * 0.34f)
        }
        Canvas(fg).drawPath(path, inkPaint)

        val thumb = Bitmap.createScaledBitmap(bg, 420, 315, true)
        Canvas(thumb).drawBitmap(fg, Rect(0, 0, w, h), Rect(0, 0, 420, 315), null)
        val thumbFile = File(artworksDir, "$id.png")
        thumbFile.outputStream().use { thumb.compress(Bitmap.CompressFormat.PNG, 90, it) }

        val oraFile = File(artworksDir, "$id.ora")
        val merged = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            Canvas(this).apply {
                drawBitmap(bg, 0f, 0f, null)
                drawBitmap(fg, 0f, 0f, null)
            }
        }
        FormatsExporter.exportToFile(
            file = oraFile,
            format = ExportFormat.OPENRASTER,
            mergedBitmap = merged,
            layers = listOf(
                LayerMeta("bg", "Backdrop") to bg,
                LayerMeta("fg", "Brush Ink") to fg,
            ),
        )
        bg.recycle(); fg.recycle(); thumb.recycle(); merged.recycle()

        val entry = ArtworkEntry(
            id = id,
            title = "Pro Vizadian Welcome",
            width = w,
            height = h,
            dpi = 300,
            modifiedAtMs = System.currentTimeMillis(),
            thumbnailPath = thumbFile.absolutePath,
            oraPath = oraFile.absolutePath,
        )
        saveGalleryIndexInternal(listOf(entry))
        entry
    }.getOrNull()

    fun createNewCanvas(title: String, width: Int, height: Int, dpi: Int) {
        val maxDim = adaptiveMaxCanvasPx
        val safeW = width.coerceIn(256, maxDim)
        val safeH = height.coerceIn(256, maxDim)
        if (safeW != width || safeH != height) {
            statusBanner = "Adjusted canvas to ${safeW}x$safeH to fit device tablet memory (${heapBudgetMb}MB)."
        }

        val allocated = runCatching {
            val b1 = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
            val bComp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
            b1 to bComp
        }.getOrElse {
            statusBanner = "Insufficient tablet RAM for ${safeW}x$safeH canvas."
            return
        }

        val id = "art_${UUID.randomUUID().toString().take(8)}"
        closeDocumentAndRecycle()
        currentArtworkId = id
        currentArtworkTitle = title.ifBlank { "Untitled ${artworks.size + 1}" }
        canvasWidth = safeW
        canvasHeight = safeH
        canvasDpi = dpi.coerceIn(72, 600)
        guides = CanvasGuidesState()
        undoStack.clear()
        redoStack.clear()
        updateUndoFlags()

        val l1 = LayerNode(
            meta = LayerMeta(id = "layer_1", name = "Layer 1"),
            bitmap = allocated.first,
        ).apply { refreshThumbnail() }
        layers.add(l1)
        activeLayerIndex = 0
        compositedBitmap = allocated.second
        recompositeDocument()
        inGallery = false
        activePanel = StudioPanel.NONE
        fitRequestTrigger++
        saveCurrentArtwork(async = true)
    }

    fun openArtwork(entry: ArtworkEntry) {
        if (isBusyMessage != null) return
        isBusyMessage = "Opening '${entry.title}'..."
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val oraFile = File(entry.oraPath)
                    val loaded = if (oraFile.exists()) {
                        OraPackageCodec.decodeOraBytes(oraFile.readBytes())
                    } else null

                    val targetW = (loaded?.width ?: entry.width).coerceIn(256, adaptiveMaxCanvasPx)
                    val targetH = (loaded?.height ?: entry.height).coerceIn(256, adaptiveMaxCanvasPx)
                    val nodes = mutableListOf<LayerNode>()

                    if (loaded != null && loaded.layers.isNotEmpty()) {
                        loaded.layers.forEachIndexed { idx, meta ->
                            val decoded = FormatsExporter.decodePngBytes(meta.pngBytes)
                            val full = if (decoded != null && decoded.width == targetW && decoded.height == targetH) {
                                decoded
                            } else {
                                Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).also { b ->
                                    if (decoded != null) {
                                        Canvas(b).drawBitmap(decoded, null, Rect(0, 0, targetW, targetH), Paint(Paint.FILTER_BITMAP_FLAG))
                                        decoded.recycle()
                                    }
                                }
                            }
                            nodes += LayerNode(
                                meta = LayerMeta(
                                    id = "layer_${idx}_${System.nanoTime()}",
                                    name = meta.name,
                                    opacity = meta.opacity,
                                    visible = meta.visible,
                                    blendMode = meta.blendMode,
                                    groupName = meta.groupName,
                                ),
                                bitmap = full,
                            ).apply { refreshThumbnail() }
                        }
                    } else {
                        nodes += LayerNode(
                            meta = LayerMeta(id = "layer_1", name = "Layer 1"),
                            bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888),
                        ).apply { refreshThumbnail() }
                    }
                    val comp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                    Triple(targetW to targetH, nodes, comp)
                }
            }

            isBusyMessage = null
            result.onSuccess { (dims, nodes, comp) ->
                closeDocumentAndRecycle()
                currentArtworkId = entry.id
                currentArtworkTitle = entry.title
                canvasWidth = dims.first
                canvasHeight = dims.second
                canvasDpi = entry.dpi
                undoStack.clear()
                redoStack.clear()
                updateUndoFlags()
                layers.addAll(nodes)
                activeLayerIndex = (layers.size - 1).coerceAtLeast(0)
                compositedBitmap = comp
                recompositeDocument()
                inGallery = false
                activePanel = StudioPanel.NONE
                fitRequestTrigger++
            }.onFailure { err ->
                statusBanner = "Could not open '${entry.title}': ${err.message}"
            }
        }
    }

    fun saveAndReturnToGallery() {
        saveCurrentArtwork(async = true)
        inGallery = true
        activePanel = StudioPanel.NONE
    }

    fun saveCurrentArtwork(async: Boolean = true) {
        val id = currentArtworkId ?: return
        val mergedSrc = compositedBitmap ?: return
        if (mergedSrc.isRecycled) return
        val title = currentArtworkTitle
        val w = canvasWidth
        val h = canvasHeight
        val dpi = canvasDpi

        val mergedCopy = runCatching { mergedSrc.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return
        val layerSnapshots = layers.mapNotNull { node ->
            if (node.bitmap.isRecycled) null
            else runCatching { node.meta to node.bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        }

        val writeWork: () -> ArtworkEntry? = {
            runCatching {
                val oraFile = File(artworksDir, "$id.ora")
                val thumbFile = File(artworksDir, "$id.png")
                val scale = 420f / maxOf(mergedCopy.width, mergedCopy.height).coerceAtLeast(1)
                val thumb = Bitmap.createScaledBitmap(
                    mergedCopy,
                    (mergedCopy.width * scale).roundToInt().coerceAtLeast(32),
                    (mergedCopy.height * scale).roundToInt().coerceAtLeast(32),
                    true,
                )
                thumbFile.outputStream().use { thumb.compress(Bitmap.CompressFormat.PNG, 90, it) }
                thumb.recycle()

                FormatsExporter.exportToFile(
                    file = oraFile,
                    format = ExportFormat.OPENRASTER,
                    mergedBitmap = mergedCopy,
                    layers = layerSnapshots,
                )
                mergedCopy.recycle()
                layerSnapshots.forEach { it.second.recycle() }

                ArtworkEntry(
                    id = id,
                    title = title,
                    width = w,
                    height = h,
                    dpi = dpi,
                    modifiedAtMs = System.currentTimeMillis(),
                    thumbnailPath = thumbFile.absolutePath,
                    oraPath = oraFile.absolutePath,
                )
            }.getOrElse {
                mergedCopy.recycle()
                layerSnapshots.forEach { it.second.recycle() }
                null
            }
        }

        if (async) {
            viewModelScope.launch {
                val updated = withContext(Dispatchers.IO) { writeWork() } ?: return@launch
                val idx = artworks.indexOfFirst { it.id == id }
                if (idx >= 0) artworks[idx] = updated else artworks.add(0, updated)
                saveGalleryIndex()
            }
        } else {
            val updated = writeWork() ?: return
            val idx = artworks.indexOfFirst { it.id == id }
            if (idx >= 0) artworks[idx] = updated else artworks.add(0, updated)
            saveGalleryIndex()
        }
    }

    fun renameArtwork(id: String, newTitle: String) {
        val idx = artworks.indexOfFirst { it.id == id }
        if (idx >= 0 && newTitle.isNotBlank()) {
            artworks[idx] = artworks[idx].copy(title = newTitle.trim())
            if (currentArtworkId == id) currentArtworkTitle = newTitle.trim()
            saveGalleryIndex()
        }
    }

    fun duplicateArtwork(entry: ArtworkEntry) {
        val newId = "art_${UUID.randomUUID().toString().take(8)}"
        val newOra = File(artworksDir, "$newId.ora")
        val newThumb = File(artworksDir, "$newId.png")
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                File(entry.oraPath).takeIf { it.exists() }?.copyTo(newOra, overwrite = true)
                File(entry.thumbnailPath).takeIf { it.exists() }?.copyTo(newThumb, overwrite = true)
            }
            artworks.add(
                0,
                entry.copy(
                    id = newId,
                    title = "${entry.title} Copy",
                    modifiedAtMs = System.currentTimeMillis(),
                    oraPath = newOra.absolutePath,
                    thumbnailPath = newThumb.absolutePath,
                ),
            )
            saveGalleryIndex()
        }
    }

    fun deleteArtwork(id: String) {
        val idx = artworks.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val e = artworks.removeAt(idx)
            viewModelScope.launch(Dispatchers.IO) {
                File(e.oraPath).delete()
                File(e.thumbnailPath).delete()
                saveGalleryIndexInternal(artworks.toList())
            }
        }
    }

    private fun closeDocumentAndRecycle() {
        clearQuickShapeBackup()
        clearColorDropPreview()
        layers.forEach { it.recycleAll() }
        layers.clear()
        val oldComp = compositedBitmap
        compositedBitmap = null
        oldComp?.let { if (!it.isRecycled) it.recycle() }
        undoStack.forEach {
            if (!it.previousPatch.isRecycled) it.previousPatch.recycle()
            if (!it.nextPatch.isRecycled) it.nextPatch.recycle()
        }
        undoStack.clear()
        redoStack.forEach {
            if (!it.previousPatch.isRecycled) it.previousPatch.recycle()
            if (!it.nextPatch.isRecycled) it.nextPatch.recycle()
        }
        redoStack.clear()
    }

    fun recompositeDocument(dirtyRegion: Rect? = null, notifyCompose: Boolean = true) {
        val dst = compositedBitmap ?: return
        LayerCompositor.compositeDocument(dst, layers, guides.backgroundColor, guides.backgroundVisible, dirtyRegion)
        if (notifyCompose) {
            documentRevision++
        }
    }

    // -------------------------------------------------------------------------
    // DRAWING, STABILIZATION & UNDO/REDO
    // -------------------------------------------------------------------------

    fun selectTool(tool: ToolMode) {
        if (activeQuickShape != null) commitQuickShape()
        if (activeTool == ToolMode.TRANSFORM && tool != ToolMode.TRANSFORM) {
            // Cancel uncommitted live transform backup cleanly if user switches tools
            transformBackup?.let { if (!it.isRecycled) it.recycle() }
            transformBackup = null
        }
        activeTool = tool
        syncBrushToActiveTool(tool)
        if (tool == ToolMode.SELECTION) {
            activePanel = StudioPanel.SELECTION_BAR
        } else if (tool == ToolMode.TRANSFORM) {
            beginTransformSession()
            activePanel = StudioPanel.TRANSFORM_BAR
        } else if (activePanel == StudioPanel.SELECTION_BAR || activePanel == StudioPanel.TRANSFORM_BAR) {
            activePanel = StudioPanel.NONE
        }
    }

    private fun syncBrushToActiveTool(tool: ToolMode) {
        val targetCat = when (tool) {
            ToolMode.SMUDGE -> BrushCategory.SMUDGE
            ToolMode.ERASER -> BrushCategory.ERASER
            else -> null
        }
        if (targetCat != null && currentBrush.category != targetCat) {
            brushes.firstOrNull { it.category == targetCat }?.let { selectBrush(it) }
        }
    }

    fun selectBrush(brush: BrushPreset) {
        selectedBrushId = brush.id
        selectedBrushCategory = brush.category
        if (!globalStabilizerOverride) {
            activeStabilization = brush.stabilization
        }
        stabilizer.config = activeStabilization
        if (brush.isEraser && activeTool != ToolMode.ERASER) {
            activeTool = ToolMode.ERASER
        } else if (brush.category == BrushCategory.SMUDGE && activeTool != ToolMode.SMUDGE) {
            activeTool = ToolMode.SMUDGE
        } else if (!brush.isEraser && brush.category != BrushCategory.SMUDGE &&
            (activeTool == ToolMode.ERASER || activeTool == ToolMode.SMUDGE)
        ) {
            activeTool = ToolMode.BRUSH
        }
    }

    fun updateBrushSizeNormalized(norm: Float) {
        val b = currentBrush
        val px = (2f + norm.coerceIn(0f, 1f) * norm * 320f).coerceIn(1f, 360f)
        updateBrush(b.copy(sizePx = px))
    }

    fun brushSizeNormalized(): Float {
        val p = ((currentBrush.sizePx - 2f) / 320f).coerceIn(0f, 1f)
        return kotlin.math.sqrt(p)
    }

    fun updateBrushOpacity(opacity: Float) {
        updateBrush(currentBrush.copy(opacity = opacity.coerceIn(0.02f, 1f)))
    }

    fun updateBrush(updated: BrushPreset) {
        val idx = brushes.indexOfFirst { it.id == updated.id }
        if (idx >= 0) {
            brushes[idx] = updated
            if (editingBrush?.id == updated.id) editingBrush = updated
            if (selectedBrushId == updated.id && !globalStabilizerOverride) {
                activeStabilization = updated.stabilization
                stabilizer.config = updated.stabilization
            }
            persistBrushes()
        }
    }

    fun updateStabilization(newConfig: StabilizationConfig, applyToCurrentBrush: Boolean = true) {
        val clean = newConfig.clamped()
        activeStabilization = clean
        stabilizer.config = clean
        if (applyToCurrentBrush) {
            updateBrush(currentBrush.copy(stabilization = clean))
        }
    }

    fun saveCustomStabilizationProfile(name: String) {
        val profile = StabilizationProfile(
            id = "prof_${System.nanoTime()}",
            name = name.ifBlank { "Custom ${customStabilizationProfiles.size + 1}" },
            config = activeStabilization.copy(preset = StabilizationPreset.CUSTOM),
        )
        customStabilizationProfiles.add(0, profile)
        prefs.edit().putString("stab_profiles", StabilizationProfile.serializeList(customStabilizationProfiles)).apply()
        statusBanner = "Saved profile '${profile.name}'"
    }

    fun deleteCustomStabilizationProfile(id: String) {
        customStabilizationProfiles.removeAll { it.id == id }
        prefs.edit().putString("stab_profiles", StabilizationProfile.serializeList(customStabilizationProfiles)).apply()
    }

    private fun loadPersistedProfiles() {
        val raw = prefs.getString("stab_profiles", "") ?: ""
        runCatching { customStabilizationProfiles.addAll(StabilizationProfile.deserializeList(raw)) }
    }

    fun onBeginStroke(sample: StrokeInputSample, snapshotTelemetry: StylusTelemetrySnapshot) {
        if (activeQuickShape != null) commitQuickShape()
        stylusTelemetry = snapshotTelemetry
        val layer = currentLayer ?: return
        if (layer.bitmap.isRecycled) return
        if (layer.meta.locked) {
            statusBanner = "Active layer '${layer.meta.name}' is locked."
            return
        }
        strokeStartBackup?.let { if (!it.isRecycled) it.recycle() }
        strokeStartBackup = runCatching { layer.bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        strokeDirtyRect.setEmpty()
        strokeRawSamples.clear()
        strokeRawSamples += QuickShapePoint(sample.x, sample.y, sample.pressure, sample.tiltX, sample.tiltY, sample.timeSec)
        stabilizer.config = activeStabilization
        brushRenderer.beginStroke()
        val first = stabilizer.start(sample)
        renderDabs(listOf(first), notifyCompose = false)
        totalStrokesCount++
    }

    fun onMoveStroke(sample: StrokeInputSample, snapshotTelemetry: StylusTelemetrySnapshot) {
        stylusTelemetry = snapshotTelemetry
        val layer = currentLayer ?: return
        if (layer.meta.locked || strokeStartBackup == null || layer.bitmap.isRecycled) return
        if (activeQuickShape != null) return
        val lastRaw = strokeRawSamples.lastOrNull()
        if (lastRaw == null || kotlin.math.hypot(sample.x - lastRaw.x, sample.y - lastRaw.y) >= 1.5f) {
            strokeRawSamples += QuickShapePoint(sample.x, sample.y, sample.pressure, sample.tiltX, sample.tiltY, sample.timeSec)
        }
        val pts = stabilizer.process(sample)
        if (pts.isNotEmpty()) renderDabs(pts, notifyCompose = false)
    }

    fun onEndStroke() {
        val layer = currentLayer ?: return
        val backup = strokeStartBackup ?: return
        strokeStartBackup = null
        if (activeQuickShape != null) {
            // Stroke already snapped live via stroke-end hold; transfer backup to quickShapeBackup for handle editing
            clearQuickShapeBackup()
            quickShapeBackup = backup
            layer.refreshThumbnail()
            documentRevision++
            return
        }
        val tail = stabilizer.finish()
        if (tail.isNotEmpty()) renderDabs(tail, notifyCompose = false)
        layer.refreshThumbnail()
        if (!strokeDirtyRect.isEmpty) {
            commitUndoSnapshot(layer.meta.id, "${activeTool.name} Stroke", backup, Rect(strokeDirtyRect))
        } else {
            if (!backup.isRecycled) backup.recycle()
        }
        documentRevision++
    }

    // -------------------------------------------------------------------------
    // QUICKSHAPE GEOMETRIC SNAP & LIVE HANDLE EDITING
    // -------------------------------------------------------------------------

    fun trySnapActiveStrokeToQuickShape(): Boolean {
        if (!stylusCalibration.quickShapeEnabled || activeQuickShape != null) return false
        val layer = currentLayer ?: return false
        val backup = strokeStartBackup ?: return false
        if (layer.bitmap.isRecycled || backup.isRecycled) return false
        val candidates = QuickShapeFitter.analyze(strokeRawSamples)
        if (candidates.isEmpty()) return false

        val meanP = strokeRawSamples.map { it.pressure }.average().toFloat().coerceIn(0.15f, 1f)
        val meanTx = strokeRawSamples.map { it.tiltX }.average().toFloat()
        val meanTy = strokeRawSamples.map { it.tiltY }.average().toFloat()
        val brushSnapshot = when (activeTool) {
            ToolMode.ERASER -> currentBrush.copy(isEraser = true)
            ToolMode.SMUDGE -> currentBrush.copy(smudgePull = maxOf(currentBrush.smudgePull, 0.72f))
            else -> currentBrush
        }

        val session = QuickShapeSession(
            layerId = layer.meta.id,
            candidates = candidates,
            selectedIndex = 0,
            meanPressure = meanP,
            meanTiltX = meanTx,
            meanTiltY = meanTy,
            brushSnapshot = brushSnapshot,
        )
        clearQuickShapeBackup()
        quickShapeBackup = runCatching { backup.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        quickShapeDirtyRect.set(strokeDirtyRect)
        activeQuickShape = session
        redrawQuickShapeSession(session)
        statusBanner = "QuickShape: ${session.current.kind.label} snapped — drag handles or release & Edit Shape"
        return true
    }

    fun updateQuickShapeHandle(handleIndex: Int, canvasX: Float, canvasY: Float) {
        val session = activeQuickShape ?: return
        val updatedCand = QuickShapeFitter.moveHandle(session.current, handleIndex, canvasX, canvasY)
        val newList = session.candidates.toMutableList().apply { set(session.selectedIndex, updatedCand) }
        val updated = session.copy(candidates = newList)
        activeQuickShape = updated
        redrawQuickShapeSession(updated)
    }

    fun switchQuickShapeCandidate(index: Int) {
        val session = activeQuickShape ?: return
        if (index !in session.candidates.indices || index == session.selectedIndex) return
        val updated = session.copy(selectedIndex = index)
        activeQuickShape = updated
        redrawQuickShapeSession(updated)
    }

    private fun redrawQuickShapeSession(session: QuickShapeSession) {
        val layer = layers.firstOrNull { it.meta.id == session.layerId } ?: return
        val backup = quickShapeBackup ?: strokeStartBackup ?: return
        if (layer.bitmap.isRecycled || backup.isRecycled) return

        val prevDirty = Rect(quickShapeDirtyRect)
        // Restore clean pre-stroke layer bitmap (clipped when previous dirty rect is known for speed)
        val restoreCanvas = Canvas(layer.bitmap)
        if (!prevDirty.isEmpty) {
            restoreCanvas.save()
            restoreCanvas.clipRect(prevDirty)
            restoreCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            restoreCanvas.drawBitmap(backup, 0f, 0f, null)
            restoreCanvas.restore()
        } else {
            restoreCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            restoreCanvas.drawBitmap(backup, 0f, 0f, null)
        }

        val stepPx = maxOf(2.5f, session.brushSnapshot.sizePx * session.brushSnapshot.spacing.coerceIn(0.06f, 0.8f) * 0.65f)
        val pts = QuickShapeFitter.samplePointsForBrush(
            candidate = session.current,
            pressure = session.meanPressure,
            tiltX = session.meanTiltX,
            tiltY = session.meanTiltY,
            stepPx = stepPx,
        )
        brushRenderer.beginStroke()
        val sel = if (activeSelection.isActive) activeSelection else null
        val newDirty = Rect()
        pts.forEach { pt ->
            val r = brushRenderer.stampPoint(
                target = layer.bitmap,
                point = pt,
                brush = session.brushSnapshot,
                activeColorArgb = activeColorArgb,
                alphaLock = layer.meta.alphaLocked,
                selection = sel,
                symmetry = guides.symmetryMode,
            )
            if (r != null && !r.isEmpty) newDirty.union(r)
        }
        val combinedDirty = Rect(prevDirty).apply { union(newDirty) }
        quickShapeDirtyRect.set(newDirty)
        recompositeDocument(
            dirtyRegion = if (combinedDirty.isEmpty) null else combinedDirty,
            notifyCompose = false,
        )
    }

    fun commitQuickShape() {
        val session = activeQuickShape ?: return
        activeQuickShape = null
        val backup = quickShapeBackup
        quickShapeBackup = null
        val layer = layers.firstOrNull { it.meta.id == session.layerId }
        if (layer != null && backup != null && !backup.isRecycled && !quickShapeDirtyRect.isEmpty) {
            layer.refreshThumbnail()
            commitUndoSnapshot(
                layer.meta.id,
                "QuickShape ${session.current.kind.label}",
                backup,
                Rect(quickShapeDirtyRect),
            )
        } else {
            backup?.let { if (!it.isRecycled) it.recycle() }
        }
        quickShapeDirtyRect.setEmpty()
        recompositeDocument(notifyCompose = true)
    }

    fun cancelQuickShape() {
        val session = activeQuickShape ?: return
        activeQuickShape = null
        val backup = quickShapeBackup
        quickShapeBackup = null
        val layer = layers.firstOrNull { it.meta.id == session.layerId }
        if (layer != null && backup != null && !backup.isRecycled && !layer.bitmap.isRecycled) {
            Canvas(layer.bitmap).apply {
                drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                drawBitmap(backup, 0f, 0f, null)
            }
            layer.refreshThumbnail()
        }
        backup?.let { if (!it.isRecycled) it.recycle() }
        quickShapeDirtyRect.setEmpty()
        recompositeDocument(notifyCompose = true)
    }

    private fun clearQuickShapeBackup() {
        quickShapeBackup?.let { if (!it.isRecycled) it.recycle() }
        quickShapeBackup = null
        quickShapeDirtyRect.setEmpty()
    }

    private fun renderDabs(pts: List<StabilizedPoint>, notifyCompose: Boolean) {
        val layer = currentLayer ?: return
        if (layer.bitmap.isRecycled) return
        val brush = when (activeTool) {
            ToolMode.ERASER -> currentBrush.copy(isEraser = true)
            ToolMode.SMUDGE -> currentBrush.copy(smudgePull = maxOf(currentBrush.smudgePull, 0.72f))
            else -> currentBrush
        }
        val sel = if (activeSelection.isActive) activeSelection else null
        val batchDirty = Rect()
        pts.forEach { pt ->
            val r = brushRenderer.stampPoint(
                target = layer.bitmap,
                point = pt,
                brush = brush,
                activeColorArgb = activeColorArgb,
                alphaLock = layer.meta.alphaLocked,
                selection = sel,
                symmetry = guides.symmetryMode,
            )
            if (r != null && !r.isEmpty) {
                batchDirty.union(r)
                strokeDirtyRect.union(r)
            }
        }
        if (!batchDirty.isEmpty) {
            recompositeDocument(dirtyRegion = batchDirty, notifyCompose = notifyCompose)
        }
    }

    fun samplePixelColorAt(canvasX: Float, canvasY: Float): Int? {
        val bmp = compositedBitmap ?: return null
        if (bmp.isRecycled) return null
        val x = canvasX.roundToInt().coerceIn(0, bmp.width - 1)
        val y = canvasY.roundToInt().coerceIn(0, bmp.height - 1)
        val pixel = bmp.getPixel(x, y)
        return if (Color.alpha(pixel) > 0) (pixel or (0xFF shl 24)) else guides.backgroundColor
    }

    fun sampleEyedropperAt(canvasX: Float, canvasY: Float) {
        val picked = samplePixelColorAt(canvasX, canvasY) ?: return
        setActiveColor(picked)
        statusBanner = "Sampled ${ColorMath.toHexRgb(picked)}"
    }

    fun beginEyedropperLoupe(screenX: Float, screenY: Float, canvasX: Float, canvasY: Float) {
        val prev = activeColorArgb
        val picked = samplePixelColorAt(canvasX, canvasY) ?: prev
        eyedropperLoupe = EyedropperLoupeState(
            active = true,
            screenX = screenX,
            screenY = screenY,
            canvasX = canvasX,
            canvasY = canvasY,
            sampledArgb = picked,
            previousArgb = prev,
        )
    }

    fun moveEyedropperLoupe(screenX: Float, screenY: Float, canvasX: Float, canvasY: Float) {
        val prev = if (eyedropperLoupe.active) eyedropperLoupe.previousArgb else activeColorArgb
        val picked = samplePixelColorAt(canvasX, canvasY) ?: prev
        eyedropperLoupe = eyedropperLoupe.copy(
            active = true,
            screenX = screenX,
            screenY = screenY,
            canvasX = canvasX,
            canvasY = canvasY,
            sampledArgb = picked,
            previousArgb = prev,
        )
    }

    fun finishEyedropperLoupe(commit: Boolean = true, restoreTool: ToolMode? = null) {
        if (eyedropperLoupe.active && commit) {
            setActiveColor(eyedropperLoupe.sampledArgb)
            statusBanner = "Picked ${ColorMath.toHexRgb(eyedropperLoupe.sampledArgb)}"
        }
        eyedropperLoupe = eyedropperLoupe.copy(active = false)
        if (restoreTool != null && restoreTool != activeTool) {
            selectTool(restoreTool)
        }
    }

    private fun resolveReferenceBoundaryBitmap(targetLayer: LayerNode): Bitmap? {
        return layers.firstOrNull {
            it.meta.isReference && it.meta.visible && !it.bitmap.isRecycled && it.meta.id != targetLayer.meta.id
        }?.bitmap
    }

    fun applyColorDropAt(canvasX: Float, canvasY: Float, threshold: Float = lastColorDropThreshold) {
        if (activeQuickShape != null) commitQuickShape()
        val layer = currentLayer ?: return
        if (layer.meta.locked) {
            statusBanner = "Layer '${layer.meta.name}' is locked."
            return
        }
        if (layer.bitmap.isRecycled) return
        val before = runCatching { layer.bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return
        val refBmp = resolveReferenceBoundaryBitmap(layer)
        val bounds = runCatching {
            PixelOperations.floodFillDetailed(
                bitmap = layer.bitmap,
                startX = canvasX.roundToInt(),
                startY = canvasY.roundToInt(),
                fillColor = activeColorArgb,
                threshold = threshold,
                referenceBoundaryBitmap = refBmp,
                alphaLocked = layer.meta.alphaLocked,
            )
        }.getOrNull()
        if (bounds != null && bounds.changed) {
            lastColorDropThreshold = threshold.coerceIn(0.02f, 0.90f)
            prefs.edit().putFloat("colordrop_threshold_v1", lastColorDropThreshold).apply()
            layer.refreshThumbnail()
            commitUndoSnapshot(
                layer.meta.id,
                if (refBmp != null) "ColorDrop (Ref Layer)" else "ColorDrop Fill",
                before,
                bounds.toRect(),
            )
            recompositeDocument(dirtyRegion = bounds.toRect(), notifyCompose = true)
        } else {
            if (!before.isRecycled) before.recycle()
        }
    }

    fun updateColorDropThresholdPreview(canvasX: Float, canvasY: Float, threshold: Float) {
        val layer = currentLayer ?: return
        if (layer.meta.locked || layer.bitmap.isRecycled) return
        val clampedT = threshold.coerceIn(0.02f, 0.90f)
        lastColorDropThreshold = clampedT
        val fillColor = activeColorArgb
        val alphaLocked = layer.meta.alphaLocked
        val w = layer.bitmap.width
        val h = layer.bitmap.height
        val sx = canvasX.roundToInt()
        val sy = canvasY.roundToInt()
        if (sx !in 0 until w || sy !in 0 until h) return

        // Snapshot arrays fast on UI thread before dispatching scanline flood fill off-thread
        val targetPixels = IntArray(w * h).also { layer.bitmap.getPixels(it, 0, w, 0, 0, w, h) }
        val refBmp = resolveReferenceBoundaryBitmap(layer)
        val refPixels = refBmp?.let { IntArray(w * h).also { arr -> it.getPixels(arr, 0, w, 0, 0, w, h) } }

        colorDropPreviewJob?.cancel()
        colorDropPreviewJob = viewModelScope.launch(Dispatchers.Default) {
            val origPixels = targetPixels.clone()
            val bounds = PixelOperations.floodFillBuffer(
                pixels = targetPixels,
                width = w,
                height = h,
                startX = sx,
                startY = sy,
                fillColor = fillColor,
                threshold = clampedT,
                referencePixels = refPixels,
                alphaLocked = alphaLocked,
            )
            val preview = if (bounds.changed) {
                // Keep ONLY newly filled pixels in preview overlay so canvas composite stays untouched!
                val maskPixels = IntArray(w * h)
                val x0 = bounds.minX; val x1 = bounds.maxX
                val y0 = bounds.minY; val y1 = bounds.maxY
                for (yy in y0..y1) {
                    val row = yy * w
                    for (xx in x0..x1) {
                        val idx = row + xx
                        if (targetPixels[idx] != origPixels[idx]) {
                            maskPixels[idx] = targetPixels[idx]
                        }
                    }
                }
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                    setPixels(maskPixels, 0, w, 0, 0, w, h)
                }
            } else {
                null
            }
            withContext(Dispatchers.Main) {
                clearColorDropPreview()
                colorDropPreviewBitmap = preview
                documentRevision++
            }
        }
    }

    fun clearColorDropPreview() {
        colorDropPreviewJob?.cancel()
        colorDropPreviewJob = null
        colorDropPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
        colorDropPreviewBitmap = null
    }

    fun commitColorDropFromDrag() {
        val st = colorDropState
        clearColorDropPreview()
        val threshold = st.threshold.coerceIn(0.02f, 0.90f)
        val cx = if (st.scrubbingThreshold) st.anchorCanvasX else st.canvasX
        val cy = if (st.scrubbingThreshold) st.anchorCanvasY else st.canvasY
        colorDropState = ColorDropDragState(threshold = threshold)
        applyColorDropAt(cx, cy, threshold)
    }

    fun cancelColorDropDrag() {
        clearColorDropPreview()
        colorDropState = ColorDropDragState(threshold = lastColorDropThreshold)
        documentRevision++
    }

    /**
     * Crops ONLY the dirty bounding box for low memory usage across budget & flagship tablets,
     * keeping undo stack strictly under 25% of tablet RAM budget.
     */
    private fun commitUndoSnapshot(
        layerId: String,
        label: String,
        previousFullBitmap: Bitmap,
        dirtyBounds: Rect,
    ) {
        val layer = layers.firstOrNull { it.meta.id == layerId }
        if (layer == null || layer.bitmap.isRecycled || previousFullBitmap.isRecycled) {
            if (!previousFullBitmap.isRecycled) previousFullBitmap.recycle()
            return
        }
        val clamped = Rect(
            dirtyBounds.left.coerceIn(0, layer.bitmap.width - 1),
            dirtyBounds.top.coerceIn(0, layer.bitmap.height - 1),
            dirtyBounds.right.coerceIn(1, layer.bitmap.width),
            dirtyBounds.bottom.coerceIn(1, layer.bitmap.height),
        )
        if (clamped.width() <= 0 || clamped.height() <= 0) {
            previousFullBitmap.recycle()
            return
        }

        val patches = runCatching {
            val prevPatch = Bitmap.createBitmap(
                previousFullBitmap,
                clamped.left,
                clamped.top,
                clamped.width(),
                clamped.height(),
            )
            val nextPatch = Bitmap.createBitmap(
                layer.bitmap,
                clamped.left,
                clamped.top,
                clamped.width(),
                clamped.height(),
            )
            prevPatch to nextPatch
        }.getOrNull()
        previousFullBitmap.recycle()
        if (patches == null) return

        redoStack.forEach {
            if (!it.previousPatch.isRecycled) it.previousPatch.recycle()
            if (!it.nextPatch.isRecycled) it.nextPatch.recycle()
        }
        redoStack.clear()

        undoStack.addLast(UndoSnapshot(layerId, label, clamped, patches.first, patches.second))

        // Enforce 25% heap memory cap + max 48 history steps
        val maxUndoBytes = (heapBudgetMb.toLong() * 1024L * 1024L) / 4L
        var totalBytes = undoStack.sumOf { it.byteCost }
        while (undoStack.size > 48 || (undoStack.size > 1 && totalBytes > maxUndoBytes)) {
            val dropped = undoStack.removeFirst()
            totalBytes -= dropped.byteCost
            if (!dropped.previousPatch.isRecycled) dropped.previousPatch.recycle()
            if (!dropped.nextPatch.isRecycled) dropped.nextPatch.recycle()
        }
        updateUndoFlags()
    }

    private fun applyPatchToLayer(layer: LayerNode, patch: Bitmap, rect: Rect) {
        if (layer.bitmap.isRecycled || patch.isRecycled) return
        val canvas = Canvas(layer.bitmap)
        canvas.save()
        canvas.clipRect(rect)
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        canvas.drawBitmap(patch, rect.left.toFloat(), rect.top.toFloat(), null)
        canvas.restore()
    }

    fun undo() {
        if (activeQuickShape != null) commitQuickShape()
        val snap = undoStack.removeLastOrNull() ?: return
        val layer = layers.firstOrNull { it.meta.id == snap.layerId }
        if (layer != null) {
            applyPatchToLayer(layer, snap.previousPatch, snap.dirtyRect)
            layer.refreshThumbnail()
        }
        redoStack.addLast(snap)
        updateUndoFlags()
        recompositeDocument(dirtyRegion = snap.dirtyRect, notifyCompose = true)
    }

    fun redo() {
        if (activeQuickShape != null) commitQuickShape()
        val snap = redoStack.removeLastOrNull() ?: return
        val layer = layers.firstOrNull { it.meta.id == snap.layerId }
        if (layer != null) {
            applyPatchToLayer(layer, snap.nextPatch, snap.dirtyRect)
            layer.refreshThumbnail()
        }
        undoStack.addLast(snap)
        updateUndoFlags()
        recompositeDocument(dirtyRegion = snap.dirtyRect, notifyCompose = true)
    }

    private fun updateUndoFlags() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
    }

    // -------------------------------------------------------------------------
    // LAYER MANAGEMENT
    // -------------------------------------------------------------------------

    fun addLayer(name: String = "Layer ${layers.size + 1}", groupName: String? = null) {
        val estNext = estimatedLayerMemoryMb + (canvasWidth * canvasHeight * 4f) / (1024f * 1024f)
        if (estNext > heapBudgetMb * 0.78f) {
            statusBanner = "Approaching tablet RAM limit ($heapBudgetMb MB); merge or lower layer count."
            return
        }
        val bmp = runCatching { Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888) }.getOrNull()
        if (bmp == null) {
            statusBanner = "Not enough tablet memory for a new layer."
            return
        }
        val insertIdx = (activeLayerIndex + 1).coerceIn(0, layers.size)
        val node = LayerNode(
            meta = LayerMeta(id = "layer_${System.nanoTime()}", name = name, groupName = groupName),
            bitmap = bmp,
        ).apply { refreshThumbnail() }
        layers.add(insertIdx, node)
        activeLayerIndex = insertIdx
        recompositeDocument()
    }

    fun duplicateActiveLayer() {
        val src = currentLayer ?: return
        if (src.bitmap.isRecycled) return
        val copyBmp = runCatching { src.bitmap.copy(Bitmap.Config.ARGB_8888, true) }.getOrNull() ?: return
        val node = LayerNode(
            meta = src.meta.copy(id = "layer_${System.nanoTime()}", name = "${src.meta.name} Copy"),
            bitmap = copyBmp,
            maskBitmap = src.maskBitmap?.takeIf { !it.isRecycled }?.copy(Bitmap.Config.ARGB_8888, true),
        ).apply { refreshThumbnail() }
        val idx = (activeLayerIndex + 1).coerceIn(0, layers.size)
        layers.add(idx, node)
        activeLayerIndex = idx
        recompositeDocument()
    }

    fun deleteActiveLayer() {
        if (layers.size <= 1) {
            clearActiveLayer()
            return
        }
        val removed = layers.removeAt(activeLayerIndex)
        removed.recycleAll()
        activeLayerIndex = activeLayerIndex.coerceIn(0, layers.size - 1)
        recompositeDocument()
    }

    fun clearActiveLayer() {
        val l = currentLayer ?: return
        if (l.bitmap.isRecycled) return
        val before = runCatching { l.bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return
        l.bitmap.eraseColor(Color.TRANSPARENT)
        l.refreshThumbnail()
        commitUndoSnapshot(l.meta.id, "Clear Layer", before, Rect(0, 0, l.bitmap.width, l.bitmap.height))
        recompositeDocument()
    }

    fun mergeDownActiveLayer() {
        if (activeLayerIndex <= 0 || activeLayerIndex >= layers.size) return
        val top = layers[activeLayerIndex]
        val bottom = layers[activeLayerIndex - 1]
        if (top.bitmap.isRecycled || bottom.bitmap.isRecycled) return
        val before = runCatching { bottom.bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return
        val p = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (top.meta.opacity * 255f).roundToInt().coerceIn(0, 255)
            LayerCompositor.applyBlendModeToPaint(this, top.meta.blendMode)
        }
        Canvas(bottom.bitmap).drawBitmap(top.bitmap, 0f, 0f, p)
        bottom.refreshThumbnail()
        layers.removeAt(activeLayerIndex)
        top.recycleAll()
        activeLayerIndex--
        commitUndoSnapshot(bottom.meta.id, "Merge Down", before, Rect(0, 0, bottom.bitmap.width, bottom.bitmap.height))
        recompositeDocument()
    }

    fun moveLayer(from: Int, to: Int) {
        if (from !in layers.indices || to !in layers.indices || from == to) return
        val item = layers.removeAt(from)
        layers.add(to, item)
        activeLayerIndex = to
        recompositeDocument()
    }

    fun updateLayerMeta(index: Int, transform: (LayerMeta) -> LayerMeta) {
        val node = layers.getOrNull(index) ?: return
        node.meta = transform(node.meta)
        recompositeDocument()
    }

    fun toggleReferenceLayer(index: Int) {
        val target = layers.getOrNull(index) ?: return
        val nextRef = !target.meta.isReference
        for (i in layers.indices) {
            layers[i].meta = layers[i].meta.copy(isReference = (i == index && nextRef))
        }
        statusBanner = if (nextRef) "Reference Layer set: '${target.meta.name}'" else "Reference Layer cleared"
        recompositeDocument()
    }

    fun updateStylusCalibration(updated: StylusCalibrationConfig) {
        stylusCalibration = updated
        prefs.edit().putString("stylus_calibration_v1", updated.toJson().toString()).apply()
    }

    fun openQuickMenu(screenX: Float? = null, screenY: Float? = null) {
        activePanel = StudioPanel.NONE
        quickMenuEditingSlot = null
        quickMenuCenterScreen = if (screenX != null && screenY != null) screenX to screenY else null
        showQuickMenu = true
    }

    fun updateQuickMenuSlot(slotIndex: Int, action: QuickMenuAction) {
        val next = quickMenuConfig.withSlotUpdated(slotIndex, action)
        quickMenuConfig = next
        prefs.edit().putString("quick_menu_slots_v1", next.serialize()).apply()
    }

    fun executeQuickMenuAction(action: QuickMenuAction) {
        showQuickMenu = false
        quickMenuEditingSlot = null
        when (action) {
            QuickMenuAction.FLIP_HORIZONTAL -> {
                guides = guides.copy(flipHorizontal = !guides.flipHorizontal)
                statusBanner = if (guides.flipHorizontal) "Canvas Flipped Horizontally" else "Flip Horizontal Reset"
            }
            QuickMenuAction.FLIP_VERTICAL -> {
                guides = guides.copy(flipVertical = !guides.flipVertical)
                statusBanner = if (guides.flipVertical) "Canvas Flipped Vertically" else "Flip Vertical Reset"
            }
            QuickMenuAction.CLEAR_LAYER -> clearActiveLayer()
            QuickMenuAction.ALPHA_LOCK -> {
                val l = currentLayer ?: return
                updateLayerMeta(activeLayerIndex) { it.copy(alphaLocked = !it.alphaLocked) }
                statusBanner = if (l.meta.alphaLocked) "Alpha Lock On" else "Alpha Lock Off"
            }
            QuickMenuAction.MERGE_DOWN -> mergeDownActiveLayer()
            QuickMenuAction.REFERENCE_LAYER -> toggleReferenceLayer(activeLayerIndex)
            QuickMenuAction.FIT_SCREEN -> fitCanvasCallback?.invoke() ?: run { fitRequestTrigger++ }
            QuickMenuAction.UNDO -> undo()
            QuickMenuAction.REDO -> redo()
            QuickMenuAction.NEW_LAYER -> addLayer()
            QuickMenuAction.DUPLICATE_LAYER, QuickMenuAction.COPY_LAYER -> duplicateActiveLayer()
            QuickMenuAction.EYEDROPPER_LOUPE -> selectTool(ToolMode.EYEDROPPER)
            QuickMenuAction.TOGGLE_ERASER -> selectTool(if (activeTool == ToolMode.ERASER) ToolMode.BRUSH else ToolMode.ERASER)
            QuickMenuAction.SELECTION_TOOL -> selectTool(if (activeTool == ToolMode.SELECTION) ToolMode.BRUSH else ToolMode.SELECTION)
            QuickMenuAction.TRANSFORM_TOOL -> {
                if (activeTool == ToolMode.TRANSFORM) commitTransformSession() else selectTool(ToolMode.TRANSFORM)
            }
            QuickMenuAction.SYMMETRY_TOGGLE -> {
                val nextSym = if (guides.symmetryMode == SymmetryMode.OFF) SymmetryMode.VERTICAL else SymmetryMode.OFF
                guides = guides.copy(symmetryMode = nextSym)
                statusBanner = "Symmetry: ${nextSym.label}"
            }
        }
    }

    fun toggleLayerMask(index: Int) {
        val node = layers.getOrNull(index) ?: return
        if (!node.meta.hasMask) {
            val mask = runCatching {
                Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888).apply {
                    eraseColor(Color.WHITE)
                }
            }.getOrNull() ?: return
            node.maskBitmap = mask
            node.meta = node.meta.copy(hasMask = true, maskEnabled = true)
        } else {
            node.meta = node.meta.copy(maskEnabled = !node.meta.maskEnabled)
        }
        recompositeDocument()
    }

    // -------------------------------------------------------------------------
    // BRUSHES, COLOR & GRADIENTS PERSISTENCE
    // -------------------------------------------------------------------------

    private fun loadPersistedBrushes() {
        val raw = prefs.getString("custom_brushes_v1", "") ?: ""
        val loaded = runCatching { BrushPreset.deserializeLibrary(raw) }.getOrNull()
        brushes.clear()
        if (!loaded.isNullOrEmpty()) {
            brushes.addAll(loaded)
        } else {
            brushes.addAll(BrushPreset.defaultCatalog())
        }
        selectedBrushId = brushes.firstOrNull { it.id == "studio_ink_pen" }?.id ?: brushes.first().id
    }

    private fun persistBrushes() {
        val copy = brushes.toList()
        viewModelScope.launch(Dispatchers.IO) {
            prefs.edit().putString("custom_brushes_v1", BrushPreset.serializeLibrary(copy)).apply()
        }
    }

    fun createNewCustomBrush(name: String, category: BrushCategory = BrushCategory.CUSTOM): BrushPreset {
        val created = currentBrush.copy(
            id = "custom_${System.nanoTime()}",
            name = name.ifBlank { "Custom Brush ${brushes.size + 1}" },
            category = category,
            folder = category.displayName,
            isBuiltIn = false,
            isFavorite = true,
        )
        brushes.add(0, created)
        persistBrushes()
        selectBrush(created)
        return created
    }

    fun duplicateBrush(src: BrushPreset) {
        val dup = src.copy(
            id = "dup_${System.nanoTime()}",
            name = "${src.name} Copy",
            isBuiltIn = false,
        )
        brushes.add(0, dup)
        persistBrushes()
        selectBrush(dup)
    }

    fun deleteBrush(id: String) {
        if (brushes.size <= 1) return
        val target = brushes.firstOrNull { it.id == id } ?: return
        if (target.isBuiltIn) {
            statusBanner = "Built-in studio brushes can be duplicated or edited, not deleted."
            return
        }
        brushes.removeAll { it.id == id }
        if (selectedBrushId == id) selectBrush(brushes.first())
        persistBrushes()
    }

    fun setActiveColor(argb: Int) {
        val opaque = argb or (0xFF shl 24)
        activeColorArgb = opaque
        activeHsv = ColorMath.argbToHsv(opaque)
        if (recentColors.firstOrNull() != opaque) {
            recentColors.remove(opaque)
            recentColors.add(0, opaque)
            if (recentColors.size > 14) recentColors.removeAt(recentColors.lastIndex)
        }
    }

    fun setActiveHsv(h: Float, s: Float, v: Float) {
        val clean = HsvColor(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
        activeHsv = clean
        activeColorArgb = ColorMath.hsvToArgb(clean.hue, clean.saturation, clean.value)
    }

    private fun loadPersistedGradients() {
        val raw = prefs.getString("gradients_v1", "") ?: ""
        val parsed = runCatching { GradientPreset.deserializeList(raw) }.getOrNull()
        gradients.clear()
        if (!parsed.isNullOrEmpty()) {
            gradients.addAll(parsed)
        } else {
            gradients.addAll(GradientPreset.defaultLibrary())
        }
        selectedGradientId = gradients.first().id
    }

    fun saveGradientPreset(preset: GradientPreset) {
        val idx = gradients.indexOfFirst { it.id == preset.id }
        if (idx >= 0) gradients[idx] = preset else gradients.add(0, preset)
        selectedGradientId = preset.id
        val snapshot = gradients.toList()
        viewModelScope.launch(Dispatchers.IO) {
            prefs.edit().putString("gradients_v1", GradientPreset.serializeList(snapshot)).apply()
        }
    }

    // -------------------------------------------------------------------------
    // ADJUSTMENTS, SELECTION ACTIONS, TRANSFORM, IMPORT/EXPORT & PLUGINS
    // -------------------------------------------------------------------------

    fun applyImageAdjustment(kind: String, paramA: Float = 0f, paramB: Float = 1f, paramC: Float = 0f) {
        val l = currentLayer ?: return
        if (l.meta.locked || l.bitmap.isRecycled || isBusyMessage != null) return
        val before = runCatching { l.bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return
        val workBmp = runCatching { l.bitmap.copy(Bitmap.Config.ARGB_8888, true) }.getOrElse {
            before.recycle()
            return
        }
        val activeGrad = selectedGradient
        isBusyMessage = "Applying $kind..."
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    when (kind) {
                        "hsb" -> PixelOperations.applyHsbAdjustment(workBmp, paramA, paramB, paramC)
                        "balance" -> PixelOperations.applyColorBalance(workBmp, paramA, paramB, paramC)
                        "blur" -> PixelOperations.applyBoxBlur(workBmp, paramA.roundToInt())
                        "sharpen" -> PixelOperations.applySharpen(workBmp, paramA)
                        "noise" -> PixelOperations.applyNoise(workBmp, paramA)
                        "gradient_map" -> PixelOperations.applyGradientMap(workBmp, activeGrad, paramA.coerceIn(0.1f, 1f))
                    }
                    true
                }.getOrDefault(false)
            }
            isBusyMessage = null
            if (ok && !l.bitmap.isRecycled) {
                Canvas(l.bitmap).apply {
                    drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                    drawBitmap(workBmp, 0f, 0f, null)
                }
                workBmp.recycle()
                l.refreshThumbnail()
                commitUndoSnapshot(l.meta.id, "Adjustment: $kind", before, Rect(0, 0, l.bitmap.width, l.bitmap.height))
                recompositeDocument()
                statusBanner = "Applied $kind to '${l.meta.name}'"
            } else {
                before.recycle()
                workBmp.recycle()
                statusBanner = "Adjustment failed due to memory constraints."
            }
        }
    }

    fun fillActiveSelectionWithActiveColor() {
        val l = currentLayer ?: return
        if (l.meta.locked || l.bitmap.isRecycled) return
        val before = runCatching { l.bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return
        val c = Canvas(l.bitmap)
        if (activeSelection.isActive) {
            c.save()
            c.clipPath(activeSelection.path)
            c.drawColor(activeColorArgb)
            c.restore()
        } else {
            c.drawColor(activeColorArgb)
        }
        l.refreshThumbnail()
        commitUndoSnapshot(l.meta.id, "Selection Fill", before, Rect(0, 0, l.bitmap.width, l.bitmap.height))
        recompositeDocument()
    }

    fun clearActiveSelection() {
        val l = currentLayer ?: return
        if (l.meta.locked || l.bitmap.isRecycled) return
        val before = runCatching { l.bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return
        val c = Canvas(l.bitmap)
        if (activeSelection.isActive) {
            val clearP = Paint().apply { xfermode = android.graphics.PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
            c.drawPath(activeSelection.path, clearP)
        } else {
            l.bitmap.eraseColor(Color.TRANSPARENT)
        }
        l.refreshThumbnail()
        commitUndoSnapshot(l.meta.id, "Clear Selection", before, Rect(0, 0, l.bitmap.width, l.bitmap.height))
        recompositeDocument()
    }

    fun beginTransformSession() {
        val l = currentLayer ?: return
        if (l.bitmap.isRecycled) return
        transformOffsetX = 0f
        transformOffsetY = 0f
        transformScale = 1f
        transformRotationDeg = 0f
        transformBackup?.let { if (!it.isRecycled) it.recycle() }
        transformBackup = runCatching { l.bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
    }

    fun applyTransformPreview() {
        val l = currentLayer ?: return
        val src = transformBackup ?: return
        if (l.bitmap.isRecycled || src.isRecycled) return
        val c = Canvas(l.bitmap)
        c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val m = Matrix().apply {
            val cx = l.bitmap.width * 0.5f
            val cy = l.bitmap.height * 0.5f
            postTranslate(-cx, -cy)
            postScale(transformScale, transformScale)
            postRotate(transformRotationDeg)
            postTranslate(cx + transformOffsetX, cy + transformOffsetY)
        }
        c.drawBitmap(src, m, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        recompositeDocument(notifyCompose = false)
    }

    fun commitTransformSession() {
        val l = currentLayer ?: return
        val backup = transformBackup ?: return
        transformBackup = null
        l.refreshThumbnail()
        commitUndoSnapshot(l.meta.id, "Transform Layer", backup, Rect(0, 0, l.bitmap.width, l.bitmap.height))
        recompositeDocument()
        selectTool(ToolMode.BRUSH)
    }

    fun cancelTransformSession() {
        val l = currentLayer ?: return
        val backup = transformBackup ?: return
        transformBackup = null
        if (!l.bitmap.isRecycled && !backup.isRecycled) {
            Canvas(l.bitmap).apply {
                drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                drawBitmap(backup, 0f, 0f, null)
            }
        }
        backup.recycle()
        recompositeDocument()
        selectTool(ToolMode.BRUSH)
    }

    fun runPlugin(plugin: StudioPluginDescriptor) {
        if (isBusyMessage != null) return
        val l = currentLayer
        val w = l?.bitmap?.width ?: 0
        val h = l?.bitmap?.height ?: 0
        val before = if (l != null && !l.bitmap.isRecycled) {
            runCatching { l.bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        } else null
        val summary = "Canvas: ${canvasWidth}x$canvasHeight | Layers: ${layers.size} | Strokes: $totalStrokesCount | RAM: ${"%.1f".format(estimatedLayerMemoryMb)}/$heapBudgetMb MB"

        isBusyMessage = "Running ${plugin.name}..."
        viewModelScope.launch {
            val (outcome, pixels) = withContext(Dispatchers.IO) {
                val buf = if (before != null) {
                    runCatching {
                        IntArray(w * h).also { before.getPixels(it, 0, w, 0, 0, w, h) }
                    }.getOrNull()
                } else null
                val out = PluginSandboxManager.executePixelPlugin(
                    plugin = plugin,
                    restrictedMode = restrictedPluginMode,
                    pixels = buf,
                    width = w,
                    height = h,
                    telemetrySummary = summary,
                )
                out to buf
            }
            isBusyMessage = null

            when (outcome) {
                is PluginExecutionOutcome.PixelBufferModified -> {
                    if (l != null && pixels != null && before != null && !l.bitmap.isRecycled) {
                        l.bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
                        l.refreshThumbnail()
                        commitUndoSnapshot(l.meta.id, "Plugin: ${plugin.name}", before, Rect(0, 0, w, h))
                        recompositeDocument()
                    } else {
                        before?.recycle()
                    }
                    statusBanner = "${outcome.description} (${outcome.elapsedMs} ms)"
                }
                is PluginExecutionOutcome.BrushAdded -> {
                    before?.recycle()
                    brushes.add(0, outcome.preset)
                    persistBrushes()
                    selectBrush(outcome.preset)
                    statusBanner = "Added brush '${outcome.preset.name}' to Plugin Brushes."
                }
                is PluginExecutionOutcome.PaletteGenerated -> {
                    before?.recycle()
                    palettes.add(0, outcome.palette)
                    colorTabIndex = 4
                    statusBanner = "Created palette '${outcome.palette.name}'."
                }
                is PluginExecutionOutcome.InfoMessage -> {
                    before?.recycle()
                    if (plugin.id == "golden_composition_assistant") {
                        guides = guides.copy(gridMode = GridGuideMode.SQUARE_2D)
                    }
                    statusBanner = "${outcome.title}: ${outcome.body}"
                }
                is PluginExecutionOutcome.BlockedOrFailed -> {
                    before?.recycle()
                    statusBanner = outcome.reason
                }
            }
        }
    }

    fun togglePluginInstalled(id: String) {
        val idx = plugins.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val p = plugins[idx]
            plugins[idx] = p.copy(installed = !p.installed, enabled = !p.installed)
        }
    }

    fun togglePluginEnabled(id: String) {
        val idx = plugins.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val p = plugins[idx]
            if (p.installed) plugins[idx] = p.copy(enabled = !p.enabled)
        }
    }

    fun exportAndShareArtwork(context: Context, format: ExportFormat) {
        val mergedSrc = compositedBitmap ?: return
        if (mergedSrc.isRecycled || isBusyMessage != null) return
        saveCurrentArtwork(async = true)
        val mergedCopy = runCatching { mergedSrc.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return
        val layerCopies = layers.mapNotNull { node ->
            if (node.bitmap.isRecycled) null
            else runCatching { node.meta to node.bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        }
        val safeTitle = currentArtworkTitle.replace(Regex("[^A-Za-z0-9_.-]"), "_")
        val appCtx = context.applicationContext
        isBusyMessage = "Exporting ${format.label}..."

        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                val exportsDir = File(appCtx.cacheDir, "exports").apply { mkdirs() }
                val outFile = File(exportsDir, "$safeTitle.${format.extension}")
                val outcome = FormatsExporter.exportToFile(
                    file = outFile,
                    format = format,
                    mergedBitmap = mergedCopy,
                    layers = layerCopies,
                )
                mergedCopy.recycle()
                layerCopies.forEach { it.second.recycle() }
                outcome
            }
            isBusyMessage = null
            res.onSuccess { f ->
                runCatching {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = format.mimeType
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(share, "Export ${format.label}"))
                }.onFailure { err ->
                    statusBanner = "Saved ${f.name}, share sheet failed: ${err.message}"
                }
                statusBanner = "Exported ${f.name} (${f.length() / 1024} KB)"
            }.onFailure { err ->
                statusBanner = "Export failed: ${err.message}"
            }
        }
    }

    fun importFileFromUri(context: Context, uri: Uri) {
        val appCtx = context.applicationContext
        isBusyMessage = "Importing file..."
        viewModelScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                runCatching {
                    var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "import"
                    appCtx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) displayName = c.getString(idx) ?: displayName
                        }
                    }
                    val mime = appCtx.contentResolver.getType(uri)
                    var ext = displayName.substringAfterLast('.', "").lowercase()
                    if (ext.isEmpty() || ext == displayName.lowercase()) {
                        ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)?.lowercase() ?: ""
                    }
                    val bytes = appCtx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Could not open URI")
                    Triple(displayName, ext, bytes)
                }
            }
            isBusyMessage = null

            val (name, ext, bytes) = resolved.getOrElse { err ->
                statusBanner = "Import failed: ${err.message}"
                return@launch
            }

            when (ext) {
                "ora" -> {
                    val ora = withContext(Dispatchers.IO) {
                        runCatching { OraPackageCodec.decodeOraBytes(bytes) }.getOrNull()
                    }
                    if (ora != null) {
                        val id = "ora_${UUID.randomUUID().toString().take(8)}"
                        val oraFile = File(artworksDir, "$id.ora")
                        val thumbFile = File(artworksDir, "$id.png")
                        withContext(Dispatchers.IO) {
                            oraFile.writeBytes(bytes)
                            val mergedBmp = ora.mergedPngBytes?.let { FormatsExporter.decodePngBytes(it) }
                                ?: Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
                            thumbFile.outputStream().use { mergedBmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
                            mergedBmp.recycle()
                        }
                        val entry = ArtworkEntry(
                            id = id,
                            title = name.substringBeforeLast('.'),
                            width = ora.width,
                            height = ora.height,
                            dpi = 300,
                            modifiedAtMs = System.currentTimeMillis(),
                            thumbnailPath = thumbFile.absolutePath,
                            oraPath = oraFile.absolutePath,
                        )
                        artworks.add(0, entry)
                        saveGalleryIndex()
                        openArtwork(entry)
                        statusBanner = "Imported OpenRaster '$name' (${ora.layers.size} layers)"
                    } else {
                        statusBanner = "Invalid or unsupported .ora archive."
                    }
                }
                "pvbrush", "json" -> {
                    val imported = runCatching { BrushPreset.deserializeLibrary(bytes.toString(Charsets.UTF_8)) }.getOrNull()
                    if (!imported.isNullOrEmpty()) {
                        brushes.addAll(0, imported)
                        persistBrushes()
                        selectBrush(imported.first())
                        statusBanner = "Imported ${imported.size} brush preset(s)."
                    }
                }
                "gbr", "abr" -> {
                    val tip = BrushPreset.fromLegacyTipBytes(name.substringBeforeLast('.'), bytes, ext)
                    if (tip != null) {
                        brushes.add(0, tip)
                        persistBrushes()
                        selectBrush(tip)
                        statusBanner = "Imported legacy .$ext tip '${tip.name}'."
                    }
                }
                "aco" -> {
                    val pal = ColorPalette.fromAdobeAco(bytes, name.substringBeforeLast('.'))
                    if (pal != null) {
                        palettes.add(0, pal)
                        colorTabIndex = 4
                        statusBanner = "Imported Adobe swatch '${pal.name}' (${pal.colors.size} colours)."
                    }
                }
                "swatches" -> {
                    val pal = ColorPalette.fromSwatchesJson(bytes.toString(Charsets.UTF_8))
                    if (pal != null) {
                        palettes.add(0, pal)
                        colorTabIndex = 4
                        statusBanner = "Imported swatches '${pal.name}'."
                    }
                }
                "pvplugin", "procraft-plugin" -> {
                    StudioPluginDescriptor.fromPackageManifestJson(bytes.toString(Charsets.UTF_8)).onSuccess { desc ->
                        plugins.add(0, desc)
                        statusBanner = "Installed plugin '${desc.name}' v${desc.version}"
                    }.onFailure {
                        statusBanner = "Rejected malformed plugin package: ${it.message}"
                    }
                }
                else -> {
                    // Safely decode & downsample large images so 12MP camera photos cannot OOM tablet heap
                    val bmp = withContext(Dispatchers.IO) { decodeSampledBitmap(bytes, adaptiveMaxCanvasPx) }
                    if (bmp != null) {
                        if (inGallery) {
                            val id = "img_${UUID.randomUUID().toString().take(8)}"
                            val thumbFile = File(artworksDir, "$id.png")
                            val oraFile = File(artworksDir, "$id.ora")
                            withContext(Dispatchers.IO) {
                                thumbFile.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
                                FormatsExporter.exportToFile(
                                    file = oraFile,
                                    format = ExportFormat.OPENRASTER,
                                    mergedBitmap = bmp,
                                    layers = listOf(LayerMeta("img", "Image") to bmp),
                                )
                            }
                            val entry = ArtworkEntry(
                                id = id,
                                title = name.substringBeforeLast('.'),
                                width = bmp.width,
                                height = bmp.height,
                                dpi = 300,
                                modifiedAtMs = System.currentTimeMillis(),
                                thumbnailPath = thumbFile.absolutePath,
                                oraPath = oraFile.absolutePath,
                            )
                            bmp.recycle()
                            artworks.add(0, entry)
                            saveGalleryIndex()
                            openArtwork(entry)
                        } else {
                            val target = currentLayer
                            if (target != null && !target.bitmap.isRecycled) {
                                val before = runCatching { target.bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
                                val destRect = Rect(0, 0, target.bitmap.width, target.bitmap.height)
                                Canvas(target.bitmap).drawBitmap(bmp, null, destRect, Paint(Paint.FILTER_BITMAP_FLAG))
                                target.refreshThumbnail()
                                if (before != null) {
                                    commitUndoSnapshot(target.meta.id, "Import Image", before, destRect)
                                }
                                recompositeDocument()
                            }
                            bmp.recycle()
                        }
                        statusBanner = "Imported '$name'"
                    } else {
                        statusBanner = "Unsupported file format ($name)"
                    }
                }
            }
        }
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
            sample *= 2
        }
        val decOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decOpts)
    }

    fun toggleDarkMode(dark: Boolean) {
        PvTheme.dark = dark
        prefs.edit().putBoolean("dark_ui", dark).apply()
    }

    fun toggleRightHanded(rightHanded: Boolean) {
        PvTheme.rightHandedLayout = rightHanded
        prefs.edit().putBoolean("right_handed", rightHanded).apply()
    }

    override fun onCleared() {
        closeDocumentAndRecycle()
        referenceBitmap?.let { if (!it.isRecycled) it.recycle() }
        super.onCleared()
    }
}
