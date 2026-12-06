package io.github.artcraftandroid.provizadian.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import android.os.Build
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

enum class ExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
    val description: String,
) {
    OPENRASTER("OpenRaster (.ora)", "ora", "image/openraster", "Layered lossless archive compatible with Krita & GIMP"),
    PNG("PNG (.png)", "png", "image/png", "Lossless raster image with full alpha transparency"),
    WEBP("WebP (.webp)", "webp", "image/webp", "Compact high-efficiency lossless/lossy raster image"),
    JPEG("JPEG (.jpg)", "jpg", "image/jpeg", "High-compatibility compressed photo raster"),
    PDF("PDF (.pdf)", "pdf", "application/pdf", "Print-ready vector document container"),
    SVG("SVG (.svg)", "svg", "image/svg+xml", "Scalable SVG container embedding artwork image"),
}

data class OraLayerMeta(
    val name: String,
    val opacity: Float = 1f,
    val visible: Boolean = true,
    val blendMode: LayerBlendMode = LayerBlendMode.NORMAL,
    val groupName: String? = null,
    val pngBytes: ByteArray,
    val x: Int = 0,
    val y: Int = 0,
)

data class OraDocumentData(
    val width: Int,
    val height: Int,
    val layers: List<OraLayerMeta>,
    val mergedPngBytes: ByteArray? = null,
)

/**
 * Pure JVM OpenRaster (.ora) 0.0.6 ZIP + stack.xml codec so unit tests verify exact
 * round-tripping without requiring Android runtime dependencies.
 */
object OraPackageCodec {

    private const val MIMETYPE = "image/openraster"

    fun blendModeToOra(mode: LayerBlendMode): String = when (mode) {
        LayerBlendMode.NORMAL -> "svg:src-over"
        LayerBlendMode.MULTIPLY -> "svg:multiply"
        LayerBlendMode.SCREEN -> "svg:screen"
        LayerBlendMode.OVERLAY -> "svg:overlay"
        LayerBlendMode.DARKEN -> "svg:darken"
        LayerBlendMode.LIGHTEN -> "svg:lighten"
        LayerBlendMode.COLOR_DODGE -> "svg:color-dodge"
        LayerBlendMode.COLOR_BURN -> "svg:color-burn"
        LayerBlendMode.HARD_LIGHT -> "svg:hard-light"
        LayerBlendMode.SOFT_LIGHT -> "svg:soft-light"
        LayerBlendMode.DIFFERENCE -> "svg:difference"
        LayerBlendMode.EXCLUSION -> "svg:exclusion"
        LayerBlendMode.ADD -> "svg:plus"
    }

    fun oraToBlendMode(op: String): LayerBlendMode = when (op.trim().lowercase()) {
        "svg:multiply" -> LayerBlendMode.MULTIPLY
        "svg:screen" -> LayerBlendMode.SCREEN
        "svg:overlay" -> LayerBlendMode.OVERLAY
        "svg:darken" -> LayerBlendMode.DARKEN
        "svg:lighten" -> LayerBlendMode.LIGHTEN
        "svg:color-dodge" -> LayerBlendMode.COLOR_DODGE
        "svg:color-burn" -> LayerBlendMode.COLOR_BURN
        "svg:hard-light" -> LayerBlendMode.HARD_LIGHT
        "svg:soft-light" -> LayerBlendMode.SOFT_LIGHT
        "svg:difference" -> LayerBlendMode.DIFFERENCE
        "svg:exclusion" -> LayerBlendMode.EXCLUSION
        "svg:plus", "krita:add" -> LayerBlendMode.ADD
        else -> LayerBlendMode.NORMAL
    }

    fun encodeOraBytes(
        doc: OraDocumentData,
        mergedPng: ByteArray,
        thumbnailPng: ByteArray,
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            // OpenRaster spec: first entry MUST be STORED (uncompressed) 'mimetype'
            val mimeBytes = MIMETYPE.toByteArray(StandardCharsets.US_ASCII)
            val crc = CRC32().apply { update(mimeBytes) }.value
            val mimeEntry = ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = mimeBytes.size.toLong()
                compressedSize = mimeBytes.size.toLong()
                this.crc = crc
            }
            zip.putNextEntry(mimeEntry)
            zip.write(mimeBytes)
            zip.closeEntry()

            // Write XML stack manifest & individual layer PNGs
            val xml = StringBuilder()
            xml.append("""<?xml version='1.0' encoding='UTF-8'?>""").append('\n')
            xml.append("""<image version="0.0.6" w="${doc.width}" h="${doc.height}">""").append('\n')
            xml.append("""  <stack>""").append('\n')

            val writtenGroups = LinkedHashMap<String, MutableList<Pair<Int, OraLayerMeta>>>()
            val topOrder = ArrayList<Any>() // Pair<Int, OraLayerMeta> or String groupName
            doc.layers.forEachIndexed { idx, layer ->
                val g = layer.groupName
                if (g.isNullOrBlank()) {
                    topOrder += idx to layer
                } else {
                    if (!writtenGroups.containsKey(g)) {
                        writtenGroups[g] = mutableListOf()
                        topOrder += g
                    }
                    writtenGroups.getValue(g) += idx to layer
                }
            }

            fun writeLayerXml(idx: Int, layer: OraLayerMeta, indent: String) {
                val src = "data/layer$idx.png"
                val escName = escapeXml(layer.name)
                val vis = if (layer.visible) "visible" else "hidden"
                val op = blendModeToOra(layer.blendMode)
                xml.append(
                    """$indent<layer name="$escName" src="$src" x="${layer.x}" y="${layer.y}" opacity="${"%.3f".format(layer.opacity.coerceIn(0f, 1f))}" visibility="$vis" composite-op="$op" />""",
                ).append('\n')
            }

            topOrder.forEach { item ->
                if (item is String) {
                    xml.append("""    <stack name="${escapeXml(item)}" visibility="visible" opacity="1.0">""").append('\n')
                    writtenGroups[item]?.forEach { (idx, l) -> writeLayerXml(idx, l, "      ") }
                    xml.append("""    </stack>""").append('\n')
                } else if (item is Pair<*, *>) {
                    @Suppress("UNCHECKED_CAST")
                    val p = item as Pair<Int, OraLayerMeta>
                    writeLayerXml(p.first, p.second, "    ")
                }
            }

            xml.append("""  </stack>""").append('\n')
            xml.append("""</image>""").append('\n')

            zip.putNextEntry(ZipEntry("stack.xml"))
            zip.write(xml.toString().toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            doc.layers.forEachIndexed { idx, layer ->
                zip.putNextEntry(ZipEntry("data/layer$idx.png"))
                zip.write(layer.pngBytes)
                zip.closeEntry()
            }

            zip.putNextEntry(ZipEntry("mergedimage.png"))
            zip.write(mergedPng)
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("Thumbnails/thumbnail.png"))
            zip.write(thumbnailPng)
            zip.closeEntry()
        }
        return baos.toByteArray()
    }

    fun decodeOraBytes(oraBytes: ByteArray): OraDocumentData? {
        val entries = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(oraBytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zip.readBytes()
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val stackBytes = entries["stack.xml"] ?: return null
        val stackXmlClean = String(stackBytes, StandardCharsets.UTF_8)
            .replace(Regex("<!DOCTYPE[^>]*>", RegexOption.IGNORE_CASE), "")
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { isValidating = false }
            runCatching { isExpandEntityReferences = false }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(stackXmlClean.toByteArray(StandardCharsets.UTF_8)))
        val imageEl = doc.documentElement
        val width = imageEl.getAttribute("w").toIntOrNull()?.coerceAtLeast(1) ?: 2048
        val height = imageEl.getAttribute("h").toIntOrNull()?.coerceAtLeast(1) ?: 2048

        val parsedLayers = ArrayList<OraLayerMeta>()
        fun walkStack(stackEl: Element, groupName: String?) {
            val nodes = stackEl.childNodes
            for (i in 0 until nodes.length) {
                val child = nodes.item(i) as? Element ?: continue
                when (child.tagName) {
                    "stack" -> {
                        val subGroup = child.getAttribute("name").ifBlank { "Group" }
                        walkStack(child, subGroup)
                    }
                    "layer" -> {
                        val src = child.getAttribute("src")
                        val png = entries[src] ?: continue
                        val name = child.getAttribute("name").ifBlank { "Layer ${parsedLayers.size + 1}" }
                        val opacity = child.getAttribute("opacity").toFloatOrNull()?.coerceIn(0f, 1f) ?: 1f
                        val visible = child.getAttribute("visibility") != "hidden"
                        val blend = oraToBlendMode(child.getAttribute("composite-op"))
                        val x = child.getAttribute("x").toIntOrNull() ?: 0
                        val y = child.getAttribute("y").toIntOrNull() ?: 0
                        parsedLayers += OraLayerMeta(
                            name = name,
                            opacity = opacity,
                            visible = visible,
                            blendMode = blend,
                            groupName = groupName,
                            pngBytes = png,
                            x = x,
                            y = y,
                        )
                    }
                }
            }
        }

        val topStacks = imageEl.getElementsByTagName("stack")
        if (topStacks.length > 0) {
            walkStack(topStacks.item(0) as Element, null)
        }
        return OraDocumentData(
            width = width,
            height = height,
            layers = parsedLayers,
            mergedPngBytes = entries["mergedimage.png"],
        )
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}

object FormatsExporter {

    fun compressBitmapToBytes(bitmap: Bitmap, format: Bitmap.CompressFormat, quality: Int = 95): ByteArray {
        val baos = ByteArrayOutputStream()
        bitmap.compress(format, quality, baos)
        return baos.toByteArray()
    }

    fun exportToFile(
        file: File,
        format: ExportFormat,
        mergedBitmap: Bitmap,
        layers: List<Pair<LayerMeta, Bitmap>>,
    ): Result<File> = runCatching {
        file.parentFile?.mkdirs()
        when (format) {
            ExportFormat.PNG -> FileOutputStream(file).use { out ->
                mergedBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            ExportFormat.JPEG -> {
                val flattened = Bitmap.createBitmap(mergedBitmap.width, mergedBitmap.height, Bitmap.Config.ARGB_8888)
                Canvas(flattened).apply {
                    drawColor(0xFFFFFFFF.toInt())
                    drawBitmap(mergedBitmap, 0f, 0f, null)
                }
                FileOutputStream(file).use { out ->
                    flattened.compress(Bitmap.CompressFormat.JPEG, 94, out)
                }
                flattened.recycle()
            }
            ExportFormat.WEBP -> {
                val webpFmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                FileOutputStream(file).use { out ->
                    mergedBitmap.compress(webpFmt, 92, out)
                }
            }
            ExportFormat.PDF -> {
                val pdf = PdfDocument()
                val pageInfo = PdfDocument.PageInfo.Builder(mergedBitmap.width, mergedBitmap.height, 1).create()
                val page = pdf.startPage(pageInfo)
                page.canvas.drawBitmap(mergedBitmap, 0f, 0f, null)
                pdf.finishPage(page)
                FileOutputStream(file).use { out -> pdf.writeTo(out) }
                pdf.close()
            }
            ExportFormat.SVG -> {
                val b64 = android.util.Base64.encodeToString(
                    compressBitmapToBytes(mergedBitmap, Bitmap.CompressFormat.PNG),
                    android.util.Base64.NO_WRAP,
                )
                val svg = """<?xml version="1.0" encoding="UTF-8"?>
<svg xmlns="http://www.w3.org/2000/svg" width="${mergedBitmap.width}" height="${mergedBitmap.height}" viewBox="0 0 ${mergedBitmap.width} ${mergedBitmap.height}">
  <image width="${mergedBitmap.width}" height="${mergedBitmap.height}" href="data:image/png;base64,$b64" />
</svg>
"""
                file.writeText(svg, StandardCharsets.UTF_8)
            }
            ExportFormat.OPENRASTER -> {
                val oraLayers = layers.map { (meta, bmp) ->
                    OraLayerMeta(
                        name = meta.name,
                        opacity = meta.opacity,
                        visible = meta.visible,
                        blendMode = meta.blendMode,
                        groupName = meta.groupName,
                        pngBytes = compressBitmapToBytes(bmp, Bitmap.CompressFormat.PNG),
                    )
                }
                val thumbScale = 256f / maxOf(mergedBitmap.width, mergedBitmap.height).coerceAtLeast(1)
                val tw = (mergedBitmap.width * thumbScale).toInt().coerceAtLeast(16)
                val th = (mergedBitmap.height * thumbScale).toInt().coerceAtLeast(16)
                val thumb = Bitmap.createScaledBitmap(mergedBitmap, tw, th, true)
                val bytes = OraPackageCodec.encodeOraBytes(
                    doc = OraDocumentData(mergedBitmap.width, mergedBitmap.height, oraLayers),
                    mergedPng = compressBitmapToBytes(mergedBitmap, Bitmap.CompressFormat.PNG),
                    thumbnailPng = compressBitmapToBytes(thumb, Bitmap.CompressFormat.PNG),
                )
                thumb.recycle()
                file.writeBytes(bytes)
            }
        }
        file
    }

    fun decodePngBytes(bytes: ByteArray): Bitmap? =
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.copy(Bitmap.Config.ARGB_8888, true)
}
