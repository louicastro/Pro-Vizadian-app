package io.github.artcraftandroid.provizadian.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.artcraftandroid.provizadian.canvas.QuickShapeSession
import io.github.artcraftandroid.provizadian.canvas.StudioViewModel
import io.github.artcraftandroid.provizadian.engine.ColorMath
import io.github.artcraftandroid.provizadian.engine.QuickMenuAction
import io.github.artcraftandroid.provizadian.engine.SymmetryMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickShapeEditBar(
    vm: StudioViewModel,
    session: QuickShapeSession,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(PvTheme.PopoverFill)
            .border(1.dp, PvTheme.BrandBlue.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "Edit Shape",
            color = PvTheme.AccentCyan,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
        session.candidates.forEachIndexed { idx, cand ->
            val selected = idx == session.selectedIndex
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) PvTheme.BrandBlue else PvTheme.CardSurfaceAlt)
                    .clickable { vm.switchQuickShapeCandidate(idx) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    cand.kind.label,
                    color = if (selected) Color.White else PvTheme.PrimaryText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        TextButton(onClick = { vm.cancelQuickShape() }) {
            Text("Cancel", color = PvTheme.DangerRed, fontSize = 12.sp)
        }
        TextButton(onClick = { vm.commitQuickShape() }) {
            Text("Done", color = PvTheme.BrandBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun ColorDropDragOverlay(
    vm: StudioViewModel,
    viewportW: Float,
    viewportH: Float,
) {
    val st = vm.colorDropState
    if (!st.active) return

    val density = LocalDensity.current
    val dropletSizePx = with(density) { 44.dp.toPx() }
    val clampedX = st.screenX.coerceIn(dropletSizePx, (viewportW - dropletSizePx).coerceAtLeast(dropletSizePx))
    val clampedY = st.screenY.coerceIn(dropletSizePx, (viewportH - dropletSizePx).coerceAtLeast(dropletSizePx))

    Box(modifier = Modifier.fillMaxSize()) {
        // Threshold HUD banner at top center while scrubbing ColorDrop tolerance
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 86.dp)
                .widthIn(min = 240.dp, max = 360.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(PvTheme.PopoverFill)
                .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            val pct = (st.threshold * 100f).roundToInt()
            Text(
                text = if (st.scrubbingThreshold) {
                    "ColorDrop Threshold: $pct%  (slide left/right)"
                } else {
                    "Drag over region & hold for threshold"
                },
                color = if (st.scrubbingThreshold) PvTheme.AccentCyan else PvTheme.PrimaryText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            LinearProgressIndicator(
                progress = { st.threshold.coerceIn(0.02f, 0.90f) / 0.90f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = PvTheme.BrandBlue,
                trackColor = PvTheme.CardSurfaceAlt,
            )
        }

        // Translucent floating color droplet near pointer
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (clampedX - dropletSizePx * 0.5f).roundToInt(),
                        (clampedY - dropletSizePx * 0.5f).roundToInt(),
                    )
                }
                .size(44.dp)
                .clip(CircleShape)
                .background(Color(vm.activeColorArgb).copy(alpha = 0.92f))
                .border(3.dp, Color.White, CircleShape),
        )
    }
}

@Composable
fun EyedropperLoupeOverlay(
    vm: StudioViewModel,
    viewportW: Float,
    viewportH: Float,
) {
    val st = vm.eyedropperLoupe
    if (!st.active) return

    val bmp = vm.compositedBitmap?.takeIf { !it.isRecycled } ?: return
    val imgBmp = remember(bmp, vm.documentRevision) { bmp.asImageBitmap() }
    val density = LocalDensity.current
    val loupeSizeDp = 118.dp
    val loupePx = with(density) { loupeSizeDp.toPx() }
    val halfLoupe = loupePx * 0.5f

    // Offset loupe above the stylus tip so hand/nib never covers the magnified pixel reticle
    val centerX = st.screenX.coerceIn(halfLoupe + 12f, (viewportW - halfLoupe - 12f).coerceAtLeast(halfLoupe + 12f))
    val preferredY = st.screenY - halfLoupe - with(density) { 46.dp.toPx() }
    val centerY = if (preferredY > halfLoupe + 58f) preferredY else (st.screenY + halfLoupe + 46f).coerceAtMost(viewportH - halfLoupe - 12f)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (centerX - halfLoupe).roundToInt(),
                        (centerY - halfLoupe).roundToInt(),
                    )
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Canvas(modifier = Modifier.size(loupeSizeDp)) {
                val r = size.minDimension * 0.5f
                val ringWidth = 11.dp.toPx()
                val innerR = r - ringWidth

                // Zoomed pixel grid (11x11 canvas pixels centered on sampled canvas coordinates)
                val patchHalf = 5
                val srcX = (st.canvasX.roundToInt() - patchHalf).coerceIn(0, (bmp.width - 1).coerceAtLeast(0))
                val srcY = (st.canvasY.roundToInt() - patchHalf).coerceIn(0, (bmp.height - 1).coerceAtLeast(0))
                val srcW = (patchHalf * 2 + 1).coerceAtMost(bmp.width - srcX).coerceAtLeast(1)
                val srcH = (patchHalf * 2 + 1).coerceAtMost(bmp.height - srcY).coerceAtLeast(1)

                val innerClip = Path().apply {
                    addOval(
                        androidx.compose.ui.geometry.Rect(
                            left = ringWidth,
                            top = ringWidth,
                            right = size.width - ringWidth,
                            bottom = size.height - ringWidth,
                        ),
                    )
                }
                clipPath(innerClip) {
                    drawRect(if (vm.guides.backgroundVisible) Color(vm.guides.backgroundColor) else Color(0xFF2C2C30))
                    drawImage(
                        image = imgBmp,
                        srcOffset = IntOffset(srcX, srcY),
                        srcSize = IntSize(srcW, srcH),
                        dstOffset = IntOffset(ringWidth.roundToInt(), ringWidth.roundToInt()),
                        dstSize = IntSize((innerR * 2f).roundToInt(), (innerR * 2f).roundToInt()),
                        filterQuality = FilterQuality.None,
                    )
                    // Precision center pixel box reticle
                    val cellW = (innerR * 2f) / srcW.toFloat()
                    drawRect(
                        color = Color.White,
                        topLeft = Offset(center.x - cellW * 0.5f, center.y - cellW * 0.5f),
                        size = Size(cellW, cellW),
                        style = Stroke(width = 1.6.dp.toPx()),
                    )
                }

                // Split comparison outer ring: TOP = new sampled color, BOTTOM = previous active color
                val ringOffset = ringWidth * 0.5f
                val ringSize = Size(size.width - ringWidth, size.height - ringWidth)
                drawArc(
                    color = Color(st.sampledArgb),
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(ringOffset, ringOffset),
                    size = ringSize,
                    style = Stroke(width = ringWidth),
                )
                drawArc(
                    color = Color(st.previousArgb),
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(ringOffset, ringOffset),
                    size = ringSize,
                    style = Stroke(width = ringWidth),
                )
                drawCircle(Color.White.copy(alpha = 0.85f), radius = r - 0.5.dp.toPx(), style = Stroke(1.5.dp.toPx()))
                drawCircle(Color.Black.copy(alpha = 0.45f), radius = innerR, style = Stroke(1.dp.toPx()))
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = ColorMath.toHexRgb(st.sampledArgb),
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickMenuRadialOverlay(
    vm: StudioViewModel,
    viewportW: Float,
    viewportH: Float,
) {
    if (!vm.showQuickMenu) return

    var editMode by remember(vm.showQuickMenu) { mutableStateOf(false) }
    val density = LocalDensity.current
    val radiusPx = with(density) { 128.dp.toPx() }
    val padPx = radiusPx + with(density) { 78.dp.toPx() }

    val desired = vm.quickMenuCenterScreen ?: (viewportW * 0.5f to viewportH * 0.5f)
    val hubX = desired.first.coerceIn(padPx, (viewportW - padPx).coerceAtLeast(padPx))
    val hubY = desired.second.coerceIn(padPx, (viewportH - padPx).coerceAtLeast(padPx))

    val activeLayer = vm.currentLayer
    val slots = vm.quickMenuConfig.normalized().slots

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.34f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                vm.showQuickMenu = false
                vm.quickMenuEditingSlot = null
            },
    ) {
        // Radial 6-slot wheel anchored around (hubX, hubY)
        val hubSizePx = with(density) { 92.dp.toPx() }
        val pillW = with(density) { 108.dp.toPx() }
        val pillH = with(density) { 46.dp.toPx() }

        slots.forEachIndexed { idx, action ->
            val angleRad = ((idx * 60.0) - 90.0) * (PI / 180.0)
            val sx = hubX + (cos(angleRad) * radiusPx).toFloat()
            val sy = hubY + (sin(angleRad) * radiusPx).toFloat()

            val isToggleOn = when (action) {
                QuickMenuAction.ALPHA_LOCK -> activeLayer?.meta?.alphaLocked == true
                QuickMenuAction.REFERENCE_LAYER -> activeLayer?.meta?.isReference == true
                QuickMenuAction.FLIP_HORIZONTAL -> vm.guides.flipHorizontal
                QuickMenuAction.FLIP_VERTICAL -> vm.guides.flipVertical
                QuickMenuAction.SYMMETRY_TOGGLE -> vm.guides.symmetryMode != SymmetryMode.OFF
                else -> false
            }
            val isEditingTarget = vm.quickMenuEditingSlot == idx

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (sx - pillW * 0.5f).roundToInt(),
                            (sy - pillH * 0.5f).roundToInt(),
                        )
                    }
                    .size(width = 108.dp, height = 46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        when {
                            isEditingTarget -> PvTheme.AccentCyan
                            isToggleOn -> PvTheme.BrandBlue
                            else -> PvTheme.PopoverFill
                        },
                    )
                    .border(
                        width = if (isEditingTarget || isToggleOn) 2.dp else 1.dp,
                        color = if (isEditingTarget) Color.White else PvTheme.PopoverEdge,
                        shape = RoundedCornerShape(14.dp),
                    )
                    .clickable {
                        if (editMode) {
                            vm.quickMenuEditingSlot = idx
                        } else {
                            vm.executeQuickMenuAction(action)
                        }
                    }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (editMode) "${idx + 1}: ${action.shortLabel}" else action.shortLabel,
                    color = if (isToggleOn || isEditingTarget) Color.White else PvTheme.PrimaryText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Center Hub: Toggle Edit Slots mode or Close
        Column(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (hubX - hubSizePx * 0.5f).roundToInt(),
                        (hubY - hubSizePx * 0.5f).roundToInt(),
                    )
                }
                .size(92.dp)
                .clip(CircleShape)
                .background(if (editMode) PvTheme.BrandBlue else PvTheme.TopBarSurface)
                .border(2.dp, PvTheme.PopoverEdge, CircleShape)
                .clickable {
                    editMode = !editMode
                    vm.quickMenuEditingSlot = if (editMode) 0 else null
                }
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = if (editMode) "Done Edit" else "QuickMenu",
                color = if (editMode) Color.White else PvTheme.PrimaryText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (editMode) "Pick action" else "Customize",
                color = if (editMode) Color.White.copy(alpha = 0.85f) else PvTheme.AccentCyan,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
            )
        }

        // Slot Remapping Tray at bottom when customizing slots
        val editIdx = vm.quickMenuEditingSlot
        if (editMode && editIdx != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp, start = 16.dp, end = 16.dp)
                    .widthIn(max = 680.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(PvTheme.PopoverFill)
                    .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(18.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Assign Slot ${editIdx + 1} (${slots[editIdx].label})",
                        color = PvTheme.PrimaryText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Done",
                        color = PvTheme.BrandBlue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            editMode = false
                            vm.quickMenuEditingSlot = null
                        },
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    QuickMenuAction.entries.forEach { act ->
                        FilterChip(
                            selected = slots[editIdx] == act,
                            onClick = { vm.updateQuickMenuSlot(editIdx, act) },
                            label = { Text(act.shortLabel, fontSize = 11.sp) },
                        )
                    }
                }
            }
        }
    }
}
