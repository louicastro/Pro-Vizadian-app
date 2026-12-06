package io.github.artcraftandroid.provizadian.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun studioIcon(
    name: String,
    strokeWidth: Float = 1.9f,
    block: androidx.compose.ui.graphics.vector.ImageVector.Builder.() -> Unit,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply(block).build()

private val StrokeBrush = SolidColor(Color.White)

object PvIcons {

    val Wrench: ImageVector by lazy {
        studioIcon("Wrench") {
            path(stroke = StrokeBrush, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(14.7f, 6.3f)
                arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = false, 9.5f, 11.5f)
                lineTo(4.2f, 16.8f)
                arcTo(1.8f, 1.8f, 0f, isMoreThanHalf = false, isPositiveArc = false, 6.8f, 19.4f)
                lineTo(12.1f, 14.1f)
                arcTo(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = false, 17.3f, 8.9f)
                lineTo(14.8f, 11.4f)
                lineTo(12.6f, 9.2f)
                close()
            }
        }
    }

    val Adjustments: ImageVector by lazy {
        studioIcon("Adjustments") {
            path(stroke = StrokeBrush, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round) {
                moveTo(4f, 7f); lineTo(20f, 7f)
                moveTo(4f, 12f); lineTo(20f, 12f)
                moveTo(4f, 17f); lineTo(20f, 17f)
                moveTo(9f, 5f); lineTo(9f, 9f)
                moveTo(15f, 10f); lineTo(15f, 14f)
                moveTo(11f, 15f); lineTo(11f, 19f)
            }
        }
    }

    val Selection: ImageVector by lazy {
        studioIcon("Selection") {
            path(stroke = StrokeBrush, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 8f); lineTo(4f, 4f); lineTo(8f, 4f)
                moveTo(16f, 4f); lineTo(20f, 4f); lineTo(20f, 8f)
                moveTo(20f, 16f); lineTo(20f, 20f); lineTo(16f, 20f)
                moveTo(8f, 20f); lineTo(4f, 20f); lineTo(4f, 16f)
                moveTo(11f, 4f); lineTo(13f, 4f)
                moveTo(11f, 20f); lineTo(13f, 20f)
                moveTo(4f, 11f); lineTo(4f, 13f)
                moveTo(20f, 11f); lineTo(20f, 13f)
            }
        }
    }

    val Transform: ImageVector by lazy {
        studioIcon("Transform") {
            path(stroke = StrokeBrush, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6f, 4f); lineTo(18f, 10f); lineTo(11.5f, 12.2f); lineTo(9.5f, 18.5f); close()
            }
        }
    }

    val Brush: ImageVector by lazy {
        studioIcon("Brush") {
            path(stroke = StrokeBrush, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(18.5f, 3.5f); lineTo(20.5f, 5.5f); lineTo(10f, 16f); lineTo(8f, 14f); close()
                moveTo(8f, 14f); quadTo(4.5f, 14.5f, 4f, 19.5f); quadTo(9f, 19f, 10f, 16f)
            }
        }
    }

    val Smudge: ImageVector by lazy {
        studioIcon("Smudge") {
            path(stroke = StrokeBrush, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 4f); lineTo(12f, 14f)
                moveTo(12f, 8f); arcTo(2f, 2f, 0f, false, true, 16f, 8f); lineTo(16f, 16f)
                arcTo(4f, 4f, 0f, false, true, 8f, 16f); lineTo(8f, 11f); arcTo(2f, 2f, 0f, false, true, 12f, 11f)
            }
        }
    }

    val Eraser: ImageVector by lazy {
        studioIcon("Eraser") {
            path(stroke = StrokeBrush, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(14f, 4f); lineTo(20f, 10f); lineTo(11f, 19f); lineTo(5f, 19f); lineTo(3f, 17f); close()
                moveTo(9f, 9f); lineTo(15f, 15f)
                moveTo(11f, 19f); lineTo(20f, 19f)
            }
        }
    }

    val Layers: ImageVector by lazy {
        studioIcon("Layers") {
            path(stroke = StrokeBrush, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f); lineTo(21f, 8f); lineTo(12f, 13f); lineTo(3f, 8f); close()
                moveTo(3f, 12.5f); lineTo(12f, 17.5f); lineTo(21f, 12.5f)
                moveTo(3f, 16.5f); lineTo(12f, 21f); lineTo(21f, 16.5f)
            }
        }
    }

    val Undo: ImageVector by lazy {
        studioIcon("Undo") {
            path(stroke = StrokeBrush, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9f, 7f); lineTo(4f, 11f); lineTo(9f, 15f)
                moveTo(4f, 11f); lineTo(14.5f, 11f)
                arcTo(4.5f, 4.5f, 0f, false, true, 14.5f, 20f); lineTo(11f, 20f)
            }
        }
    }

    val Redo: ImageVector by lazy {
        studioIcon("Redo") {
            path(stroke = StrokeBrush, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(15f, 7f); lineTo(20f, 11f); lineTo(15f, 15f)
                moveTo(20f, 11f); lineTo(9.5f, 11f)
                arcTo(4.5f, 4.5f, 0f, false, false, 9.5f, 20f); lineTo(13f, 20f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        studioIcon("Plus") {
            path(stroke = StrokeBrush, strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round) {
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(5f, 12f); lineTo(19f, 12f)
            }
        }
    }

    val Eyedropper: ImageVector by lazy {
        studioIcon("Eyedropper") {
            path(stroke = StrokeBrush, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(19f, 5f); lineTo(15f, 9f)
                moveTo(17f, 3f); lineTo(21f, 7f)
                moveTo(13f, 7f); lineTo(17f, 11f)
                moveTo(14f, 8f); lineTo(6f, 16f); lineTo(5f, 19f); lineTo(8f, 18f); lineTo(16f, 10f)
            }
        }
    }

    val Stylus: ImageVector by lazy {
        studioIcon("Stylus") {
            path(stroke = StrokeBrush, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(17f, 3f); lineTo(21f, 7f); lineTo(8f, 20f); lineTo(3f, 21f); lineTo(4f, 16f); close()
                moveTo(14.5f, 5.5f); lineTo(18.5f, 9.5f)
            }
        }
    }

    val Plugin: ImageVector by lazy {
        studioIcon("Plugin") {
            path(stroke = StrokeBrush, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9f, 3f); lineTo(9f, 8f)
                moveTo(15f, 3f); lineTo(15f, 8f)
                moveTo(6f, 8f); lineTo(18f, 8f); lineTo(18f, 12f)
                arcTo(6f, 6f, 0f, false, true, 6f, 12f); close()
                moveTo(12f, 18f); lineTo(12f, 22f)
            }
        }
    }

    val Share: ImageVector by lazy {
        studioIcon("Share") {
            path(stroke = StrokeBrush, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f); lineTo(12f, 15f)
                moveTo(7.5f, 7.5f); lineTo(12f, 3f); lineTo(16.5f, 7.5f)
                moveTo(5f, 12f); lineTo(5f, 19f); lineTo(19f, 19f); lineTo(19f, 12f)
            }
        }
    }
}
