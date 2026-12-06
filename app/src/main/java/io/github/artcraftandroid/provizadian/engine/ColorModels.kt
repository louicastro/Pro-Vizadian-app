package io.github.artcraftandroid.provizadian.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class ColorHarmonyMode(val displayName: String) {
    COMPLEMENTARY("Complementary"),
    SPLIT_COMPLEMENTARY("Split Complementary"),
    ANALOGOUS("Analogous"),
    TRIADIC("Triadic"),
    TETRADIC("Tetradic"),
}

data class HsvColor(
    val hue: Float,        // 0..360
    val saturation: Float, // 0..1
    val value: Float,      // 0..1
)

object ColorMath {
    fun hsvToArgb(h: Float, s: Float, v: Float, alpha: Int = 255): Int {
        val hh = ((h % 360f) + 360f) % 360f
        val ss = s.coerceIn(0f, 1f)
        val vv = v.coerceIn(0f, 1f)
        val c = vv * ss
        val x = c * (1f - abs((hh / 60f) % 2f - 1f))
        val m = vv - c
        val (rp, gp, bp) = when {
            hh < 60f -> Triple(c, x, 0f)
            hh < 120f -> Triple(x, c, 0f)
            hh < 180f -> Triple(0f, c, x)
            hh < 240f -> Triple(0f, x, c)
            hh < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((rp + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((gp + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((bp + m) * 255f).roundToInt().coerceIn(0, 255)
        val a = alpha.coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun argbToHsv(argb: Int): HsvColor {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val cMax = max(r, max(g, b))
        val cMin = min(r, min(g, b))
        val delta = cMax - cMin

        val hue = when {
            delta < 1e-5f -> 0f
            cMax == r -> 60f * (((g - b) / delta) % 6f)
            cMax == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        val sat = if (cMax <= 1e-5f) 0f else delta / cMax
        return HsvColor(hue = hue, saturation = sat, value = cMax)
    }

    fun toHexRgb(argb: Int): String = String.format("#%06X", argb and 0xFFFFFF)

    fun parseHexRgb(hex: String, fallback: Int = 0xFF0076FD.toInt()): Int {
        val clean = hex.trim().removePrefix("#")
        return when (clean.length) {
            6 -> clean.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() } ?: fallback
            8 -> clean.toLongOrNull(16)?.toInt() ?: fallback
            else -> fallback
        }
    }

    fun harmonyColors(baseHsv: HsvColor, mode: ColorHarmonyMode): List<Int> {
        val offsets = when (mode) {
            ColorHarmonyMode.COMPLEMENTARY -> listOf(0f, 180f)
            ColorHarmonyMode.SPLIT_COMPLEMENTARY -> listOf(0f, 150f, 210f)
            ColorHarmonyMode.ANALOGOUS -> listOf(-30f, 0f, 30f)
            ColorHarmonyMode.TRIADIC -> listOf(0f, 120f, 240f)
            ColorHarmonyMode.TETRADIC -> listOf(0f, 90f, 180f, 270f)
        }
        return offsets.map { d -> hsvToArgb(baseHsv.hue + d, baseHsv.saturation, baseHsv.value) }
    }

    fun lerpArgb(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val aa = (a ushr 24) and 0xFF
        val ar = (a ushr 16) and 0xFF
        val ag = (a ushr 8) and 0xFF
        val ab = a and 0xFF
        val ba = (b ushr 24) and 0xFF
        val br = (b ushr 16) and 0xFF
        val bg = (b ushr 8) and 0xFF
        val bb = b and 0xFF
        val oa = (aa + (ba - aa) * f).roundToInt().coerceIn(0, 255)
        val or = (ar + (br - ar) * f).roundToInt().coerceIn(0, 255)
        val og = (ag + (bg - ag) * f).roundToInt().coerceIn(0, 255)
        val ob = (ab + (bb - ab) * f).roundToInt().coerceIn(0, 255)
        return (oa shl 24) or (or shl 16) or (og shl 8) or ob
    }

    /** Computes coordinates inside a unit HSV wheel disc. */
    fun hueSatPoint(hue: Float, sat: Float): Pair<Float, Float> {
        val rad = (hue * PI / 180.0).toFloat()
        val r = sat.coerceIn(0f, 1f)
        return (0.5f + 0.5f * r * cos(rad)) to (0.5f + 0.5f * r * sin(rad))
    }
}

data class GradientStop(
    val id: String,
    val position: Float, // 0f..1f
    val argb: Int,
)

data class GradientPreset(
    val id: String,
    val name: String,
    val stops: List<GradientStop>,
    val builtIn: Boolean = false,
) {
    fun evaluate(t: Float): Int = evaluateStops(stops, t)

    fun toJson(): JsonMap = JsonMap().apply {
        put("id", id)
        put("name", name)
        put("builtIn", builtIn)
        put(
            "stops",
            JsonList().apply {
                stops.sortedBy { it.position }.forEach { s ->
                    add(JsonMap().apply {
                        put("id", s.id)
                        put("position", s.position.toDouble())
                        put("argb", s.argb)
                    })
                }
            },
        )
    }

    companion object {
        fun evaluateStops(stops: List<GradientStop>, t: Float): Int {
            if (stops.isEmpty()) return 0xFF000000.toInt()
            val sorted = stops.sortedBy { it.position }
            val clamped = t.coerceIn(0f, 1f)
            if (clamped <= sorted.first().position) return sorted.first().argb
            if (clamped >= sorted.last().position) return sorted.last().argb
            for (i in 0 until sorted.size - 1) {
                val left = sorted[i]
                val right = sorted[i + 1]
                if (clamped in left.position..right.position) {
                    val span = (right.position - left.position).coerceAtLeast(1e-5f)
                    val localT = (clamped - left.position) / span
                    return ColorMath.lerpArgb(left.argb, right.argb, localT)
                }
            }
            return sorted.last().argb
        }

        fun fromJson(obj: JsonMap): GradientPreset {
            val arr = obj.optJsonList("stops") ?: JsonList()
            val stops = List(arr.size) { idx ->
                val s = arr.getMap(idx)
                GradientStop(
                    id = s.optString("id", "stop_$idx"),
                    position = s.optDouble("position", idx.toDouble()).toFloat().coerceIn(0f, 1f),
                    argb = s.optInt("argb", 0xFFFFFFFF.toInt()),
                )
            }
            return GradientPreset(
                id = obj.optString("id", "grad_${System.nanoTime()}"),
                name = obj.optString("name", "Custom Gradient"),
                stops = if (stops.size >= 2) stops else defaultLibrary().first().stops,
                builtIn = obj.optBoolean("builtIn", false),
            )
        }

        fun serializeList(list: List<GradientPreset>): String =
            JsonList().apply { list.forEach { add(it.toJson()) } }.toString()

        fun deserializeList(raw: String): List<GradientPreset> {
            if (raw.isBlank()) return emptyList()
            val arr = MiniJson.parseList(raw)
            return List(arr.size) { fromJson(arr.getMap(it)) }
        }

        fun defaultLibrary(): List<GradientPreset> = listOf(
            GradientPreset(
                id = "breeze",
                name = "Breeze",
                builtIn = true,
                stops = listOf(
                    GradientStop("b0", 0f, 0xFF0A1633.toInt()),
                    GradientStop("b1", 0.45f, 0xFF1E88E5.toInt()),
                    GradientStop("b2", 1f, 0xFF90CAF9.toInt()),
                ),
            ),
            GradientPreset(
                id = "venice",
                name = "Venice Sunset",
                builtIn = true,
                stops = listOf(
                    GradientStop("v0", 0f, 0xFF230A3D.toInt()),
                    GradientStop("v1", 0.38f, 0xFFB71C50.toInt()),
                    GradientStop("v2", 0.75f, 0xFFFF8A00.toInt()),
                    GradientStop("v3", 1f, 0xFFFFF1A8.toInt()),
                ),
            ),
            GradientPreset(
                id = "mystic",
                name = "Mystic",
                builtIn = true,
                stops = listOf(
                    GradientStop("m0", 0f, 0xFF0C1F1C.toInt()),
                    GradientStop("m1", 0.5f, 0xFF00897B.toInt()),
                    GradientStop("m2", 1f, 0xFFA7FFEB.toInt()),
                ),
            ),
            GradientPreset(
                id = "noir_gold",
                name = "Noir & Gold",
                builtIn = true,
                stops = listOf(
                    GradientStop("n0", 0f, 0xFF080808.toInt()),
                    GradientStop("n1", 0.55f, 0xFF8C6239.toInt()),
                    GradientStop("n2", 1f, 0xFFFFE082.toInt()),
                ),
            ),
            GradientPreset(
                id = "blaze",
                name = "Blaze",
                builtIn = true,
                stops = listOf(
                    GradientStop("bl0", 0f, 0xFF1A0000.toInt()),
                    GradientStop("bl1", 0.45f, 0xFFD50000.toInt()),
                    GradientStop("bl2", 0.80f, 0xFFFF9100.toInt()),
                    GradientStop("bl3", 1f, 0xFFFFFFFF.toInt()),
                ),
            ),
            GradientPreset(
                id = "studio_mono",
                name = "Graphite Mono",
                builtIn = true,
                stops = listOf(
                    GradientStop("gm0", 0f, 0xFF0E0E10.toInt()),
                    GradientStop("gm1", 0.5f, 0xFF7D7D82.toInt()),
                    GradientStop("gm2", 1f, 0xFFF7F7F7.toInt()),
                ),
            ),
        )
    }
}

data class ColorPalette(
    val id: String,
    val name: String,
    val colors: List<Int>,
    val isDefault: Boolean = false,
) {
    fun toSwatchesJson(): String = JsonMap().apply {
        put("id", id)
        put("name", name)
        put("colors", JsonList().apply { colors.forEach { add(it) } })
    }.toString()

    companion object {
        fun fromSwatchesJson(raw: String): ColorPalette? = runCatching {
            val obj = MiniJson.parseMap(raw)
            val arr = obj.optJsonList("colors") ?: return null
            ColorPalette(
                id = obj.optString("id", "pal_${System.nanoTime()}"),
                name = obj.optString("name", "Imported Swatches"),
                colors = List(arr.size) { arr.getInt(it) },
            )
        }.getOrNull()

        /** Parses binary Adobe Color Swatch (.aco v1/v2) RGB colors into a palette. */
        fun fromAdobeAco(bytes: ByteArray, name: String = "Adobe ACO"): ColorPalette? {
            if (bytes.size < 4) return null
            fun u16(offset: Int): Int =
                ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
            val count = u16(2)
            val colors = ArrayList<Int>(count)
            var pos = 4
            for (i in 0 until count) {
                if (pos + 10 > bytes.size) break
                val colorSpace = u16(pos)
                val w = u16(pos + 2)
                val x = u16(pos + 4)
                val y = u16(pos + 6)
                pos += 10
                if (colorSpace == 0) { // RGB 16-bit -> 8-bit
                    val r = (w ushr 8) and 0xFF
                    val g = (x ushr 8) and 0xFF
                    val b = (y ushr 8) and 0xFF
                    colors += (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            return if (colors.isEmpty()) null else ColorPalette("aco_${System.nanoTime()}", name, colors)
        }

        fun defaultPalettes(): List<ColorPalette> = listOf(
            ColorPalette(
                id = "studio_basics",
                name = "Studio Basics",
                isDefault = true,
                colors = listOf(
                    0xFF141414.toInt(), 0xFF3E3E42.toInt(), 0xFF8C8C94.toInt(), 0xFFD9D9DE.toInt(), 0xFFFFFFFF.toInt(),
                    0xFFE53935.toInt(), 0xFFFB8C00.toInt(), 0xFFFDD835.toInt(), 0xFF43A047.toInt(), 0xFF00ACC1.toInt(),
                    0xFF1E88E5.toInt(), 0xFF5E35B1.toInt(), 0xFFD81B60.toInt(), 0xFF8D6E63.toInt(), 0xFF546E7A.toInt(),
                ),
            ),
            ColorPalette(
                id = "skin_tones",
                name = "Portrait Skin Tones",
                colors = listOf(
                    0xFFFFE4D6.toInt(), 0xFFF7CEB8.toInt(), 0xFFE9B496.toInt(), 0xFFD39272.toInt(), 0xFFB87051.toInt(),
                    0xFF94513A.toInt(), 0xFF6B3524.toInt(), 0xFF472015.toInt(), 0xFFE07A7A.toInt(), 0xFFC85A6E.toInt(),
                ),
            ),
            ColorPalette(
                id = "ink_wash",
                name = "Sumi & Watercolor",
                colors = listOf(
                    0xFF0B0E14.toInt(), 0xFF1C2536.toInt(), 0xFF31445E.toInt(), 0xFF56708E.toInt(), 0xFF8EA8C3.toInt(),
                    0xFFC2D4E4.toInt(), 0xFFE9DEC9.toInt(), 0xFFC59B6D.toInt(), 0xFF9B4F43.toInt(), 0xFF386641.toInt(),
                ),
            ),
        )
    }
}
