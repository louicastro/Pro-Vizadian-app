package io.github.artcraftandroid.provizadian.engine

import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

enum class PluginCategory(val displayName: String) {
    BRUSHES("Brushes"),
    FILTERS("Filters"),
    EFFECTS("Effects"),
    IMAGE_PROCESSING("Image Processing"),
    PAINTING_TOOLS("Painting Tools"),
    COLOUR_TOOLS("Colour Tools"),
    TEXTURES("Textures"),
    IMPORT_EXPORT("Import / Export"),
    PRODUCTIVITY("Productivity"),
    EXPERIMENTAL("Experimental"),
}

enum class PluginPermission(val label: String, val riskNote: String) {
    READ_CANVAS("Read active layer pixels", "Reads layer pixel buffer in memory"),
    MODIFY_PIXELS("Modify layer pixels", "Applies sandboxed pixel transformation to active layer"),
    ADD_BRUSHES("Register brush presets", "Adds portable brushes into Custom folder"),
    MODIFY_PALETTE("Create colour palettes", "Adds generated colour swatches"),
    EXPORT_FILES("Export artwork packages", "Writes user-approved exports via Android share sheet"),
    NETWORK_HTTP("Network access", "Blocked automatically when Restricted Mode is active"),
}

data class PluginChangelogEntry(
    val version: String,
    val notes: String,
)

data class StudioPluginDescriptor(
    val id: String,
    val name: String,
    val summary: String,
    val developer: String,
    val verifiedPublisher: Boolean,
    val version: String,
    val minApiVersion: Int,
    val category: PluginCategory,
    val permissions: List<PluginPermission>,
    val compatibilityNotes: String,
    val installed: Boolean = true,
    val enabled: Boolean = true,
    val updateAvailableVersion: String? = null,
    val changelog: List<PluginChangelogEntry> = emptyList(),
    val runtimeType: String = "Sandboxed Kotlin Studio API",
) {
    fun isApiCompatible(currentApi: Int = PluginSandboxManager.CURRENT_PLUGIN_API): Boolean =
        minApiVersion <= currentApi

    fun toJson(): JsonMap = JsonMap().apply {
        put("id", id)
        put("name", name)
        put("summary", summary)
        put("developer", developer)
        put("verifiedPublisher", verifiedPublisher)
        put("version", version)
        put("minApiVersion", minApiVersion)
        put("category", category.name)
        put("permissions", JsonList().apply { permissions.forEach { add(it.name) } })
        put("compatibilityNotes", compatibilityNotes)
        put("installed", installed)
        put("enabled", enabled)
        put("runtimeType", runtimeType)
    }

    companion object {
        fun fromPackageManifestJson(raw: String): Result<StudioPluginDescriptor> = runCatching {
            val obj = MiniJson.parseMap(raw)
            val id = obj.getString("id").trim()
            require(id.isNotEmpty()) { "Plugin id missing" }
            val name = obj.getString("name").trim()
            val cat = PluginCategory.entries.firstOrNull { it.name == obj.optString("category") }
                ?: PluginCategory.EXPERIMENTAL
            val permsArr = obj.optJsonList("permissions") ?: JsonList()
            val perms = List(permsArr.size) { i ->
                PluginPermission.entries.firstOrNull { it.name == permsArr.optString(i) }
            }.filterNotNull()
            StudioPluginDescriptor(
                id = id,
                name = name,
                summary = obj.optString("summary", "External plugin package"),
                developer = obj.optString("developer", "Third-party Developer"),
                verifiedPublisher = obj.optBoolean("verifiedPublisher", false),
                version = obj.optString("version", "1.0.0"),
                minApiVersion = obj.optInt("minApiVersion", 1),
                category = cat,
                permissions = perms,
                compatibilityNotes = obj.optString("compatibilityNotes", "Portable JSON / Kotlin Studio API"),
                installed = true,
                enabled = true,
                runtimeType = obj.optString("runtimeType", "Manifest Extension (Sandboxed)"),
            )
        }
    }
}

sealed interface PluginExecutionOutcome {
    data class PixelBufferModified(val description: String, val elapsedMs: Long) : PluginExecutionOutcome
    data class BrushAdded(val preset: BrushPreset) : PluginExecutionOutcome
    data class PaletteGenerated(val palette: ColorPalette) : PluginExecutionOutcome
    data class InfoMessage(val title: String, val body: String) : PluginExecutionOutcome
    data class BlockedOrFailed(val reason: String) : PluginExecutionOutcome
}

/**
 * Sandboxed, capability-checked Plugin Manager covering discovery, search, category
 * filtering, API compatibility verification, Restricted Mode enforcement, and
 * crash-isolated execution over pixel buffers, brushes, and palettes.
 */
object PluginSandboxManager {

    const val CURRENT_PLUGIN_API = 2

    fun builtInCatalog(): List<StudioPluginDescriptor> = listOf(
        StudioPluginDescriptor(
            id = "halftone_manga_filter",
            name = "Manga Halftone Screen",
            summary = "Transforms active layer luminance into crisp black-and-white halftone comic dots.",
            developer = "Pro Vizadian Core Team",
            verifiedPublisher = true,
            version = "2.1.0",
            minApiVersion = 1,
            category = PluginCategory.FILTERS,
            permissions = listOf(PluginPermission.READ_CANVAS, PluginPermission.MODIFY_PIXELS),
            compatibilityNotes = "Pure Android ARGB_8888 pixel filter; tablet GPU & NEON friendly.",
            changelog = listOf(PluginChangelogEntry("2.1.0", "Added smooth luminance thresholding.")),
        ),
        StudioPluginDescriptor(
            id = "chromatic_split_fx",
            name = "Chromatic Aberration Lens",
            summary = "Applies subtle RGB channel lens offset horizontally for cinematic anime & concept art.",
            developer = "Pro Vizadian Core Team",
            verifiedPublisher = true,
            version = "1.4.2",
            minApiVersion = 1,
            category = PluginCategory.EFFECTS,
            permissions = listOf(PluginPermission.READ_CANVAS, PluginPermission.MODIFY_PIXELS),
            compatibilityNotes = "Sandboxed pixel pass; strictly bounded loop & memory.",
        ),
        StudioPluginDescriptor(
            id = "linen_canvas_tex",
            name = "Cold-Press Paper Generator",
            summary = "Procedurally weaves subtle warm paper tooth onto the current canvas layer.",
            developer = "Studio Materials Lab",
            verifiedPublisher = true,
            version = "1.2.0",
            minApiVersion = 1,
            category = PluginCategory.TEXTURES,
            permissions = listOf(PluginPermission.MODIFY_PIXELS),
            compatibilityNotes = "Deterministic procedural noise without external binaries.",
        ),
        StudioPluginDescriptor(
            id = "clean_ink_lineart",
            name = "Auto Ink Paper Cleaner",
            summary = "Removes white paper background from scanned pencil/ink sketches leaving crisp black lines.",
            developer = "MangaAssist Studio",
            verifiedPublisher = true,
            version = "1.5.0",
            minApiVersion = 1,
            category = PluginCategory.IMAGE_PROCESSING,
            permissions = listOf(PluginPermission.READ_CANVAS, PluginPermission.MODIFY_PIXELS),
            compatibilityNotes = "Converts bright luminance to alpha transparency.",
            updateAvailableVersion = "1.6.0",
        ),
        StudioPluginDescriptor(
            id = "pro_sumi_brush_pack",
            name = "Zenith Calligraphy Ink Set",
            summary = "Installs tuned velocity-reactive calligraphy & dry-brush ink presets.",
            developer = "BrushWorks Collective",
            verifiedPublisher = true,
            version = "1.0.4",
            minApiVersion = 1,
            category = PluginCategory.BRUSHES,
            permissions = listOf(PluginPermission.ADD_BRUSHES),
            compatibilityNotes = "Portable JSON brush recipe.",
        ),
        StudioPluginDescriptor(
            id = "cyberpunk_palette_gen",
            name = "Harmonic Mood Palette",
            summary = "Generates curated neo-noir & botanical colour swatches ready for ColorDrop.",
            developer = "ChromaLab",
            verifiedPublisher = true,
            version = "1.1.0",
            minApiVersion = 1,
            category = PluginCategory.COLOUR_TOOLS,
            permissions = listOf(PluginPermission.MODIFY_PALETTE),
            compatibilityNotes = "Creates swatches in active library.",
        ),
        StudioPluginDescriptor(
            id = "ora_krita_bridge",
            name = "OpenRaster & Resource Inspector",
            summary = "Inspects .ora stacks, GIMP .gbr/.vbr, Krita resources & Adobe .aco swatches safely.",
            developer = "Pro Vizadian Core Team",
            verifiedPublisher = true,
            version = "2.0.0",
            minApiVersion = 1,
            category = PluginCategory.IMPORT_EXPORT,
            permissions = listOf(PluginPermission.EXPORT_FILES),
            compatibilityNotes = "Resource importer; desktop .dll/.so plugins are safely rejected.",
        ),
        StudioPluginDescriptor(
            id = "golden_composition_assistant",
            name = "Golden Ratio & Rule-of-Thirds Guide",
            summary = "Activates proportional overlay guides & canvas framing statistics.",
            developer = "Pro Vizadian Core Team",
            verifiedPublisher = true,
            version = "1.3.0",
            minApiVersion = 1,
            category = PluginCategory.PAINTING_TOOLS,
            permissions = emptyList(),
            compatibilityNotes = "Zero-permission UI canvas guide helper.",
        ),
        StudioPluginDescriptor(
            id = "session_timer_stats",
            name = "Illustration Time Tracker",
            summary = "Summarizes stroke count, active canvas resolution, and layer memory budget.",
            developer = "Atelier Productivity",
            verifiedPublisher = true,
            version = "1.0.2",
            minApiVersion = 1,
            category = PluginCategory.PRODUCTIVITY,
            permissions = emptyList(),
            compatibilityNotes = "Read-only session metrics.",
        ),
        StudioPluginDescriptor(
            id = "wasi_edge_bloom_exp",
            name = "Watercolor Capillary Edge (Experimental)",
            summary = "Simulates subtle pigment edge darkening on transparent-bordered strokes.",
            developer = "Vizadian R&D",
            verifiedPublisher = false,
            version = "0.9.1",
            minApiVersion = 2,
            category = PluginCategory.EXPERIMENTAL,
            permissions = listOf(PluginPermission.READ_CANVAS, PluginPermission.MODIFY_PIXELS),
            compatibilityNotes = "Sandboxed experimental pixel pass; Restricted Mode compatible.",
            installed = false,
            enabled = false,
        ),
    )

    fun filterPlugins(
        all: List<StudioPluginDescriptor>,
        category: PluginCategory?,
        query: String,
    ): List<StudioPluginDescriptor> {
        val q = query.trim().lowercase()
        return all.filter { p ->
            (category == null || p.category == category) &&
                (q.isEmpty() ||
                    p.name.lowercase().contains(q) ||
                    p.summary.lowercase().contains(q) ||
                    p.developer.lowercase().contains(q) ||
                    p.category.displayName.lowercase().contains(q))
        }
    }

    /**
     * Crash-isolated execution over pixel buffer ([pixels] width*height ARGB) or studio metadata.
     * Enforces enabled flag, API compatibility, and Restricted Mode network blocks.
     */
    fun executePixelPlugin(
        plugin: StudioPluginDescriptor,
        restrictedMode: Boolean,
        pixels: IntArray?,
        width: Int,
        height: Int,
        telemetrySummary: String = "",
    ): PluginExecutionOutcome {
        if (!plugin.installed || !plugin.enabled) {
            return PluginExecutionOutcome.BlockedOrFailed("Plugin '${plugin.name}' is disabled or not installed.")
        }
        if (!plugin.isApiCompatible()) {
            return PluginExecutionOutcome.BlockedOrFailed(
                "API mismatch: requires API ${plugin.minApiVersion}, host runs API $CURRENT_PLUGIN_API.",
            )
        }
        if (restrictedMode && PluginPermission.NETWORK_HTTP in plugin.permissions) {
            return PluginExecutionOutcome.BlockedOrFailed(
                "Restricted Mode blocked '${plugin.name}' because it requests Network Access.",
            )
        }

        val startMs = System.currentTimeMillis()
        return try {
            when (plugin.id) {
                "halftone_manga_filter" -> {
                    val buf = pixels ?: return PluginExecutionOutcome.BlockedOrFailed("No active layer.")
                    applyHalftoneFilter(buf, width, height)
                    PluginExecutionOutcome.PixelBufferModified(
                        "Applied Manga Halftone screen.",
                        System.currentTimeMillis() - startMs,
                    )
                }
                "chromatic_split_fx" -> {
                    val buf = pixels ?: return PluginExecutionOutcome.BlockedOrFailed("No active layer.")
                    applyChromaticShift(buf, width, height, shiftPx = 5)
                    PluginExecutionOutcome.PixelBufferModified(
                        "Applied Chromatic Aberration lens shift.",
                        System.currentTimeMillis() - startMs,
                    )
                }
                "linen_canvas_tex" -> {
                    val buf = pixels ?: return PluginExecutionOutcome.BlockedOrFailed("No active layer.")
                    applyColdPressPaperTexture(buf, width, height)
                    PluginExecutionOutcome.PixelBufferModified(
                        "Wove subtle Cold-Press Paper tooth onto active layer.",
                        System.currentTimeMillis() - startMs,
                    )
                }
                "clean_ink_lineart" -> {
                    val buf = pixels ?: return PluginExecutionOutcome.BlockedOrFailed("No active layer.")
                    applyCleanInkLineart(buf)
                    PluginExecutionOutcome.PixelBufferModified(
                        "Converted white paper luminance to transparent alpha.",
                        System.currentTimeMillis() - startMs,
                    )
                }
                "wasi_edge_bloom_exp" -> {
                    val buf = pixels ?: return PluginExecutionOutcome.BlockedOrFailed("No active layer.")
                    applyEdgeDarken(buf, width, height)
                    PluginExecutionOutcome.PixelBufferModified(
                        "Applied capillary watercolor edge darkening.",
                        System.currentTimeMillis() - startMs,
                    )
                }
                "pro_sumi_brush_pack" -> {
                    PluginExecutionOutcome.BrushAdded(
                        BrushPreset(
                            id = "plugin_zenith_ink_${System.nanoTime()}",
                            name = "Zenith Sumi Ink",
                            category = BrushCategory.CUSTOM,
                            folder = "Plugin Brushes",
                            shape = BrushShape.TAPERED_INK,
                            texture = BrushTexture.CHARCOAL_TOOTH,
                            sizePx = 22f,
                            minSizePct = 0.08f,
                            spacing = 0.04f,
                            hardness = 0.90f,
                            pressureSize = 0.90f,
                            stabilization = StabilizationConfig.forPreset(StabilizationPreset.HIGH, StabilizationMode.BEZIER),
                        ),
                    )
                }
                "cyberpunk_palette_gen" -> {
                    val seedHue = Random.nextFloat() * 360f
                    val cols = List(10) { idx ->
                        val h = (seedHue + idx * 28f) % 360f
                        val s = if (idx % 2 == 0) 0.82f else 0.55f
                        val v = (0.35f + (idx / 10f) * 0.62f).coerceIn(0.2f, 0.98f)
                        ColorMath.hsvToArgb(h, s, v)
                    }
                    PluginExecutionOutcome.PaletteGenerated(
                        ColorPalette(
                            id = "plugin_pal_${System.nanoTime()}",
                            name = "Generated Harmony #${seedHue.toInt()}",
                            colors = cols,
                        ),
                    )
                }
                "session_timer_stats" -> PluginExecutionOutcome.InfoMessage(
                    title = "Illustration Diagnostics",
                    body = telemetrySummary.ifBlank { "Engine healthy, sandbox active." },
                )
                else -> PluginExecutionOutcome.InfoMessage(
                    title = plugin.name,
                    body = "Executed safely under Pro Vizadian Sandbox v$CURRENT_PLUGIN_API.",
                )
            }
        } catch (t: Throwable) {
            PluginExecutionOutcome.BlockedOrFailed("Sandbox trapped plugin error: ${t.message ?: t::class.simpleName}")
        }
    }

    private fun applyHalftoneFilter(buf: IntArray, w: Int, h: Int) {
        val cell = 8
        for (y in 0 until h) {
            val dy = (y % cell) - cell / 2f
            for (x in 0 until w) {
                val idx = y * w + x
                val c = buf[idx]
                val a = (c ushr 24) and 0xFF
                if (a < 10) continue
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                val dx = (x % cell) - cell / 2f
                val dist = kotlin.math.hypot(dx, dy) / (cell * 0.65f)
                val dark = dist > lum
                buf[idx] = if (dark) (a shl 24) or 0x16161A else (a shl 24) or 0xF5F5F7
            }
        }
    }

    private fun applyChromaticShift(buf: IntArray, w: Int, h: Int, shiftPx: Int) {
        val src = buf.copyOf()
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val c = src[row + x]
                val a = (c ushr 24) and 0xFF
                if (a == 0) continue
                val xr = (x + shiftPx).coerceIn(0, w - 1)
                val xb = (x - shiftPx).coerceIn(0, w - 1)
                val r = (src[row + xr] ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = src[row + xb] and 0xFF
                buf[row + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    private fun applyColdPressPaperTexture(buf: IntArray, w: Int, h: Int) {
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val idx = row + x
                val c = buf[idx]
                val a = (c ushr 24) and 0xFF
                val wave = (sin(x * 0.45f) * sin(y * 0.45f) * 8f).toInt()
                if (a < 8) {
                    val base = (242 + wave).coerceIn(220, 250)
                    buf[idx] = (0x28 shl 24) or (base shl 16) or ((base - 3) shl 8) or (base - 7)
                } else {
                    val r = (((c ushr 16) and 0xFF) + wave).coerceIn(0, 255)
                    val g = (((c ushr 8) and 0xFF) + wave).coerceIn(0, 255)
                    val b = ((c and 0xFF) + wave).coerceIn(0, 255)
                    buf[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
    }

    private fun applyCleanInkLineart(buf: IntArray) {
        for (i in buf.indices) {
            val c = buf[i]
            val a = (c ushr 24) and 0xFF
            if (a == 0) continue
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val lum = (r * 30 + g * 59 + b * 11) / 100
            val inkAlpha = ((255 - lum) * 255 / 220).coerceIn(0, 255)
            val newA = (inkAlpha * a) / 255
            val minC = minOf(r, g, b)
            buf[i] = (newA shl 24) or (minC shl 16) or (minC shl 8) or minC
        }
    }

    private fun applyEdgeDarken(buf: IntArray, w: Int, h: Int) {
        val src = buf.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val c = src[row + x]
                val a = (c ushr 24) and 0xFF
                if (a < 25) continue
                val nAlpha = minOf(
                    (src[row + x - 1] ushr 24) and 0xFF,
                    (src[row + x + 1] ushr 24) and 0xFF,
                    (src[row - w + x] ushr 24) and 0xFF,
                    (src[row + w + x] ushr 24) and 0xFF,
                )
                if (abs(a - nAlpha) > 40) {
                    val r = (((c ushr 16) and 0xFF) * 78) / 100
                    val g = (((c ushr 8) and 0xFF) * 78) / 100
                    val b = ((c and 0xFF) * 78) / 100
                    buf[row + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
    }
}
