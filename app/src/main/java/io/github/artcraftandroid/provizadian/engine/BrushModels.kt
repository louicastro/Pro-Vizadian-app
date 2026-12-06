package io.github.artcraftandroid.provizadian.engine

enum class BrushCategory(val displayName: String) {
    PENCIL("Pencil"),
    INK("Ink"),
    TECHNICAL_PEN("Technical Pen"),
    MARKER("Marker"),
    WATERCOLOR("Watercolor"),
    OIL_PAINT("Oil Paint"),
    ACRYLIC("Acrylic"),
    AIRBRUSH("Airbrush"),
    TEXTURE("Texture Brushes"),
    PIXEL("Pixel Brushes"),
    SMUDGE("Smudge Brushes"),
    ERASER("Erasers"),
    CUSTOM("Custom Brushes"),
}

enum class BrushShape(val displayName: String) {
    ROUND("Soft Round"),
    FLAT_CHISEL("Flat Chisel"),
    TAPERED_INK("Tapered Nib"),
    CHARCOAL_GRAIN("Charcoal Tooth"),
    SPLATTER("Splatter Cluster"),
    SQUARE_PIXEL("Crisp Pixel"),
    STIPPLE("Stipple Dots"),
    WATERCOLOR_EDGE("Bleed Ring"),
}

enum class BrushTexture(val displayName: String) {
    NONE("Smooth"),
    PAPER_COLD_PRESS("Cold-Press Paper"),
    CANVAS_LINEN("Linen Canvas"),
    NOISE_FINE("Fine Film Grain"),
    CHARCOAL_TOOTH("Charcoal Grain"),
    HALFTONE_DOTS("Screen Halftone"),
}

data class BrushPreset(
    val id: String,
    val name: String,
    val category: BrushCategory,
    val folder: String = category.displayName,
    val isFavorite: Boolean = false,
    val isBuiltIn: Boolean = false,
    val shape: BrushShape = BrushShape.ROUND,
    val texture: BrushTexture = BrushTexture.NONE,
    val sizePx: Float = 24f,
    val minSizePct: Float = 0.15f,
    val maxSizePct: Float = 1.0f,
    val opacity: Float = 1.0f,
    val flow: Float = 1.0f,
    val spacing: Float = 0.12f,          // fraction of diameter (0.02..1.5)
    val hardness: Float = 0.85f,         // 0..1
    val rotationDeg: Float = 0f,         // 0..360
    val scattering: Float = 0f,          // 0..1
    val jitter: Float = 0f,              // 0..1 size/angle jitter
    val pressureSize: Float = 0.65f,     // 0..1
    val pressureOpacity: Float = 0.25f,  // 0..1
    val tiltSize: Float = 0.20f,         // 0..1
    val tiltAngle: Boolean = false,
    val velocitySize: Float = 0f,        // -1..1 (negative thins when fast)
    val wetness: Float = 0f,             // 0..1 color pull/mix
    val smudgePull: Float = 0f,          // 0..1
    val isEraser: Boolean = false,
    val stabilization: StabilizationConfig = StabilizationConfig.forPreset(StabilizationPreset.MEDIUM),
) {
    fun toJson(): JsonMap = JsonMap().apply {
        put("id", id)
        put("name", name)
        put("category", category.name)
        put("folder", folder)
        put("isFavorite", isFavorite)
        put("isBuiltIn", isBuiltIn)
        put("shape", shape.name)
        put("texture", texture.name)
        put("sizePx", sizePx.toDouble())
        put("minSizePct", minSizePct.toDouble())
        put("maxSizePct", maxSizePct.toDouble())
        put("opacity", opacity.toDouble())
        put("flow", flow.toDouble())
        put("spacing", spacing.toDouble())
        put("hardness", hardness.toDouble())
        put("rotationDeg", rotationDeg.toDouble())
        put("scattering", scattering.toDouble())
        put("jitter", jitter.toDouble())
        put("pressureSize", pressureSize.toDouble())
        put("pressureOpacity", pressureOpacity.toDouble())
        put("tiltSize", tiltSize.toDouble())
        put("tiltAngle", tiltAngle)
        put("velocitySize", velocitySize.toDouble())
        put("wetness", wetness.toDouble())
        put("smudgePull", smudgePull.toDouble())
        put("isEraser", isEraser)
        put("stabilization", stabilization.toJson())
    }

    companion object {
        fun fromJson(obj: JsonMap): BrushPreset {
            val cat = BrushCategory.entries.firstOrNull { it.name == obj.optString("category") }
                ?: BrushCategory.CUSTOM
            val shp = BrushShape.entries.firstOrNull { it.name == obj.optString("shape") }
                ?: BrushShape.ROUND
            val tex = BrushTexture.entries.firstOrNull { it.name == obj.optString("texture") }
                ?: BrushTexture.NONE
            return BrushPreset(
                id = obj.optString("id", "brush_${System.nanoTime()}"),
                name = obj.optString("name", "Imported Brush"),
                category = cat,
                folder = obj.optString("folder", cat.displayName),
                isFavorite = obj.optBoolean("isFavorite", false),
                isBuiltIn = obj.optBoolean("isBuiltIn", false),
                shape = shp,
                texture = tex,
                sizePx = obj.optDouble("sizePx", 24.0).toFloat().coerceIn(1f, 600f),
                minSizePct = obj.optDouble("minSizePct", 0.15).toFloat().coerceIn(0.02f, 1f),
                maxSizePct = obj.optDouble("maxSizePct", 1.0).toFloat().coerceIn(0.1f, 2f),
                opacity = obj.optDouble("opacity", 1.0).toFloat().coerceIn(0.01f, 1f),
                flow = obj.optDouble("flow", 1.0).toFloat().coerceIn(0.01f, 1f),
                spacing = obj.optDouble("spacing", 0.12).toFloat().coerceIn(0.02f, 2f),
                hardness = obj.optDouble("hardness", 0.85).toFloat().coerceIn(0f, 1f),
                rotationDeg = obj.optDouble("rotationDeg", 0.0).toFloat().coerceIn(0f, 360f),
                scattering = obj.optDouble("scattering", 0.0).toFloat().coerceIn(0f, 1f),
                jitter = obj.optDouble("jitter", 0.0).toFloat().coerceIn(0f, 1f),
                pressureSize = obj.optDouble("pressureSize", 0.65).toFloat().coerceIn(0f, 1f),
                pressureOpacity = obj.optDouble("pressureOpacity", 0.25).toFloat().coerceIn(0f, 1f),
                tiltSize = obj.optDouble("tiltSize", 0.20).toFloat().coerceIn(0f, 1f),
                tiltAngle = obj.optBoolean("tiltAngle", false),
                velocitySize = obj.optDouble("velocitySize", 0.0).toFloat().coerceIn(-1f, 1f),
                wetness = obj.optDouble("wetness", 0.0).toFloat().coerceIn(0f, 1f),
                smudgePull = obj.optDouble("smudgePull", 0.0).toFloat().coerceIn(0f, 1f),
                isEraser = obj.optBoolean("isEraser", false),
                stabilization = obj.optJsonMap("stabilization")
                    ?.let { StabilizationConfig.fromJson(it) }
                    ?: StabilizationConfig.forPreset(StabilizationPreset.MEDIUM),
            )
        }

        fun serializeLibrary(brushes: List<BrushPreset>): String =
            JsonList().apply { brushes.forEach { add(it.toJson()) } }.toString()

        fun deserializeLibrary(json: String): List<BrushPreset> {
            if (json.isBlank()) return emptyList()
            val trimmed = json.trim()
            return if (trimmed.startsWith("[")) {
                val arr = MiniJson.parseList(trimmed)
                List(arr.size) { fromJson(arr.getMap(it)) }
            } else {
                listOf(fromJson(MiniJson.parseMap(trimmed)))
            }
        }

        /**
         * Imports GIMP .gbr (v1/v2) header metadata into a playable Texture/Stamp BrushPreset,
         * or Adobe .abr header fallback. Does not execute native desktop code.
         */
        fun fromLegacyTipBytes(name: String, bytes: ByteArray, ext: String): BrushPreset? {
            if (bytes.size < 24) return null
            val lower = ext.lowercase()
            return if (lower == "gbr") {
                val headerSize = ((bytes[0].toInt() and 0xFF) shl 24) or
                    ((bytes[1].toInt() and 0xFF) shl 16) or
                    ((bytes[2].toInt() and 0xFF) shl 8) or
                    (bytes[3].toInt() and 0xFF)
                val width = ((bytes[8].toInt() and 0xFF) shl 24) or
                    ((bytes[9].toInt() and 0xFF) shl 16) or
                    ((bytes[10].toInt() and 0xFF) shl 8) or
                    (bytes[11].toInt() and 0xFF)
                val spacing = (((bytes[20].toInt() and 0xFF) shl 24) or
                    ((bytes[21].toInt() and 0xFF) shl 16) or
                    ((bytes[22].toInt() and 0xFF) shl 8) or
                    (bytes[23].toInt() and 0xFF)).coerceIn(2, 200)
                if (headerSize !in 20..4096 || width <= 0 || width > 4096) return null
                BrushPreset(
                    id = "gbr_${System.nanoTime()}",
                    name = name.ifBlank { "GIMP Imported" },
                    category = BrushCategory.TEXTURE,
                    folder = "Imported Brushes",
                    shape = BrushShape.CHARCOAL_GRAIN,
                    texture = BrushTexture.NOISE_FINE,
                    sizePx = width.coerceIn(8, 256).toFloat(),
                    spacing = (spacing / 100f).coerceIn(0.05f, 1.2f),
                    hardness = 0.7f,
                    stabilization = StabilizationConfig.forPreset(StabilizationPreset.LOW),
                )
            } else if (lower == "abr") {
                BrushPreset(
                    id = "abr_${System.nanoTime()}",
                    name = name.ifBlank { "ABR Imported" },
                    category = BrushCategory.TEXTURE,
                    folder = "Imported Brushes",
                    shape = BrushShape.SPLATTER,
                    texture = BrushTexture.PAPER_COLD_PRESS,
                    sizePx = 42f,
                    spacing = 0.18f,
                    scattering = 0.18f,
                    stabilization = StabilizationConfig.forPreset(StabilizationPreset.LOW),
                )
            } else {
                null
            }
        }

        fun defaultCatalog(): List<BrushPreset> = listOf(
            // Pencil (light stabilization)
            BrushPreset(
                id = "hb_pencil",
                name = "HB Graphite Pencil",
                category = BrushCategory.PENCIL,
                isBuiltIn = true,
                isFavorite = true,
                shape = BrushShape.CHARCOAL_GRAIN,
                texture = BrushTexture.PAPER_COLD_PRESS,
                sizePx = 10f,
                minSizePct = 0.25f,
                opacity = 0.85f,
                flow = 0.72f,
                spacing = 0.08f,
                hardness = 0.65f,
                tiltSize = 0.75f,
                tiltAngle = true,
                stabilization = StabilizationConfig.forPreset(StabilizationPreset.LOW, StabilizationMode.ONE_EURO),
            ),
            BrushPreset(
                id = "6b_sketch",
                name = "6B Soft Sketch",
                category = BrushCategory.PENCIL,
                isBuiltIn = true,
                shape = BrushShape.CHARCOAL_GRAIN,
                texture = BrushTexture.CHARCOAL_TOOTH,
                sizePx = 22f,
                minSizePct = 0.2f,
                opacity = 0.78f,
                flow = 0.60f,
                spacing = 0.09f,
                hardness = 0.45f,
                tiltSize = 0.85f,
                tiltAngle = true,
                stabilization = StabilizationConfig.forPreset(StabilizationPreset.LOW, StabilizationMode.WEIGHTED_MOVING_AVERAGE),
            ),
            // Ink (strong stabilization)
            BrushPreset(
                id = "studio_ink_pen",
                name = "Studio G-Pen Ink",
                category = BrushCategory.INK,
                isBuiltIn = true,
                isFavorite = true,
                shape = BrushShape.TAPERED_INK,
                texture = BrushTexture.NONE,
                sizePx = 14f,
                minSizePct = 0.08f,
                opacity = 1.0f,
                flow = 1.0f,
                spacing = 0.04f,
                hardness = 0.98f,
                pressureSize = 0.92f,
                pressureOpacity = 0.05f,
                stabilization = StabilizationConfig.forPreset(StabilizationPreset.HIGH, StabilizationMode.ONE_EURO)
                    .copy(cornerPreservation = 0.85f),
            ),
            BrushPreset(
                id = "calligraphy_brush",
                name = "Calligraphy Brush",
                category = BrushCategory.INK,
                isBuiltIn = true,
                shape = BrushShape.FLAT_CHISEL,
                sizePx = 26f,
                minSizePct = 0.12f,
                rotationDeg = 35f,
                spacing = 0.04f,
                hardness = 0.96f,
                pressureSize = 0.85f,
                tiltAngle = true,
                stabilization = StabilizationConfig.forPreset(StabilizationPreset.HIGH, StabilizationMode.BEZIER),
            ),
            // Technical Pen
            BrushPreset(
                id = "monoline_03",
                name = "Technical Fineliner",
                category = BrushCategory.TECHNICAL_PEN,
                isBuiltIn = true,
                isFavorite = true,
                shape = BrushShape.ROUND,
                sizePx = 6f,
                minSizePct = 0.85f,
                spacing = 0.04f,
                hardness = 1.0f,
                pressureSize = 0.12f,
                pressureOpacity = 0f,
                stabilization = StabilizationConfig.forPreset(StabilizationPreset.HIGH, StabilizationMode.KALMAN),
            ),
            // Marker
            BrushPreset(
                id = "chisel_marker",
                name = "Alcohol Chisel Marker",
                category = BrushCategory.MARKER,
                isBuiltIn = true,
                shape = BrushShape.FLAT_CHISEL,
                sizePx = 38f,
                minSizePct = 0.45f,
                opacity = 0.65f,
                flow = 0.85f,
                rotationDeg = 42f,
                spacing = 0.06f,
                hardness = 0.88f,
                tiltAngle = true,
                stabilization = StabilizationConfig.forPreset(StabilizationPreset.MEDIUM, StabilizationMode.EXPONENTIAL_SMOOTHING),
            ),
            // Watercolor
            BrushPreset(
                id = "wet_watercolor",
                name = "Wet Edge Wash",
                category = BrushCategory.WATERCOLOR,
                isBuiltIn = true,
                isFavorite = true,
                shape = BrushShape.WATERCOLOR_EDGE,
                texture = BrushTexture.PAPER_COLD_PRESS,
                sizePx = 56f,
                minSizePct = 0.25f,
                opacity = 0.62f,
                flow = 0.48f,
                spacing = 0.10f,
                hardness = 0.25f,
                wetness = 0.72f,
                pressureSize = 0.70f,
                pressureOpacity = 0.55f,
                stabilization = StabilizationConfig.forPreset(StabilizationPreset.LOW, StabilizationMode.BASIC),
            ),
            // Oil Paint
            BrushPreset(
                id = "impasto_oil",
                name = "Impasto Oil Flat",
                category = BrushCategory.OIL_PAINT,
                isBuiltIn = true,
                shape = BrushShape.FLAT_CHISEL,
                texture = BrushTexture.CANVAS_LINEN,
                sizePx = 44f,
                minSizePct = 0.30f,
                opacity = 0.96f,
                flow = 0.85f,
                spacing = 0.08f,
                hardness = 0.75f,
                wetness = 0.65f,
                smudgePull = 0.40f,
                tiltAngle = true,
                stabilization = StabilizationConfig.forPreset(StabilizationPreset.LOW, StabilizationMode.EXPONENTIAL_SMOOTHING),
            ),
            // Acrylic
            BrushPreset(
                id = "heavy_acrylic",
                name = "Heavy Body Acrylic",
                category = BrushCategory.ACRYLIC,
                isBuiltIn = true,
                shape = BrushShape.CHARCOAL_GRAIN,
                texture = BrushTexture.CANVAS_LINEN,
                sizePx = 36f,
                minSizePct = 0.28f,
                opacity = 0.92f,
                flow = 0.90f,
                spacing = 0.09f,
                hardness = 0.82f,
                wetness = 0.35f,
                stabilization = StabilizationConfig.forPreset(StabilizationPreset.LOW, StabilizationMode.WEIGHTED_MOVING_AVERAGE),
            ),
            // Airbrush
            BrushPreset(
                id = "soft_airbrush",
                name = "Soft Studio Airbrush",
                category = BrushCategory.AIRBRUSH,
                isBuiltIn = true,
                isFavorite = true,
                shape = BrushShape.ROUND,
                sizePx = 88f,
                minSizePct = 0.15f,
                opacity = 0.35f,
                flow = 0.30f,
                spacing = 0.05f,
                hardness = 0.05f,
                pressureSize = 0.45f,
                pressureOpacity = 0.75f,
                stabilization = StabilizationConfig.forPreset(StabilizationPreset.LOW, StabilizationMode.EXPONENTIAL_SMOOTHING),
            ),
            // Texture
            BrushPreset(
                id = "grunge_splatter",
                name = "Stipple & Splatter",
                category = BrushCategory.TEXTURE,
                isBuiltIn = true,
                shape = BrushShape.SPLATTER,
                texture = BrushTexture.NOISE_FINE,
                sizePx = 54f,
                minSizePct = 0.30f,
                opacity = 0.85f,
                spacing = 0.28f,
                hardness = 0.70f,
                scattering = 0.55f,
                jitter = 0.48f,
                stabilization = StabilizationConfig.forPreset(StabilizationPreset.LOW, StabilizationMode.BASIC),
            ),
            // Pixel
            BrushPreset(
                id = "crisp_pixel_1px",
                name = "Crisp Pixel Art",
                category = BrushCategory.PIXEL,
                isBuiltIn = true,
                shape = BrushShape.SQUARE_PIXEL,
                sizePx = 4f,
                minSizePct = 1.0f,
                opacity = 1.0f,
                flow = 1.0f,
                spacing = 0.10f,
                hardness = 1.0f,
                pressureSize = 0f,
                pressureOpacity = 0f,
                stabilization = StabilizationConfig.forPreset(StabilizationPreset.NONE, StabilizationMode.BASIC),
            ),
            // Smudge
            BrushPreset(
                id = "soft_blender_smudge",
                name = "Silk Finger Smudge",
                category = BrushCategory.SMUDGE,
                isBuiltIn = true,
                shape = BrushShape.ROUND,
                texture = BrushTexture.PAPER_COLD_PRESS,
                sizePx = 40f,
                minSizePct = 0.25f,
                opacity = 0.85f,
                flow = 0.80f,
                spacing = 0.08f,
                hardness = 0.30f,
                smudgePull = 0.82f,
                wetness = 0.90f,
                stabilization = StabilizationConfig.forPreset(StabilizationPreset.LOW, StabilizationMode.EXPONENTIAL_SMOOTHING),
            ),
            // Eraser (minimal stabilization)
            BrushPreset(
                id = "hard_vinyl_eraser",
                name = "Hard Studio Eraser",
                category = BrushCategory.ERASER,
                isBuiltIn = true,
                shape = BrushShape.ROUND,
                sizePx = 28f,
                minSizePct = 0.35f,
                opacity = 1.0f,
                flow = 1.0f,
                spacing = 0.06f,
                hardness = 0.88f,
                isEraser = true,
                stabilization = StabilizationConfig.forPreset(StabilizationPreset.LOW, StabilizationMode.ONE_EURO),
            ),
        )
    }
}
