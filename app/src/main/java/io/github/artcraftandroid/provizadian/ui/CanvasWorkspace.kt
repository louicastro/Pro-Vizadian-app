package io.github.artcraftandroid.provizadian.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.artcraftandroid.provizadian.canvas.CanvasSurfaceView
import io.github.artcraftandroid.provizadian.canvas.StudioPanel
import io.github.artcraftandroid.provizadian.canvas.StudioViewModel
import io.github.artcraftandroid.provizadian.canvas.ToolMode
import kotlin.math.roundToInt

@Composable
fun CanvasWorkspace(vm: StudioViewModel) {
    var surfaceRef by remember { mutableStateOf<CanvasSurfaceView?>(null) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(PvTheme.CanvasSurround),
    ) {
        val compactHeight = maxHeight < 620.dp
        val compactWidth = maxWidth < 680.dp

        val revision = vm.documentRevision
        val fitTick = vm.fitRequestTrigger
        val darkUi = PvTheme.dark
        var lastFit by remember { mutableIntStateOf(-1) }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                CanvasSurfaceView(ctx, vm).also { surfaceRef = it }
            },
            update = { view ->
                @Suppress("UNUSED_EXPRESSION")
                revision
                @Suppress("UNUSED_EXPRESSION")
                darkUi
                if (fitTick != lastFit) {
                    lastFit = fitTick
                    view.fitCanvasToViewport()
                } else {
                    view.invalidate()
                }
            },
        )

        // Responsive 48dp Studio Top Bar (statusBarsPadding before fixed height!)
        StudioTopBar(
            vm = vm,
            compactWidth = compactWidth,
            showCenterPill = maxWidth >= 760.dp,
            onGallery = { vm.saveAndReturnToGallery() },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Responsive Left / Right-Handed Sidebar
        val sliderHeight = if (compactHeight) 118.dp else PvTheme.SliderHeight
        StudioSideBar(
            vm = vm,
            sliderHeight = sliderHeight,
            modifier = Modifier
                .align(if (PvTheme.rightHandedLayout) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )

        // Floating Reference Companion
        if (vm.guides.showReferenceOverlay) {
            ReferenceFloatingCard(
                bitmap = vm.referenceBitmap ?: vm.compositedBitmap,
                onClose = { vm.guides = vm.guides.copy(showReferenceOverlay = false) },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 74.dp, bottom = 16.dp),
            )
        }

        // Transient HUD / busy toast
        (vm.isBusyMessage ?: vm.statusBanner)?.let { msg ->
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(PvTheme.TopBarSurface)
                    .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (vm.isBusyMessage != null) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = PvTheme.BrandBlue)
                }
                Text(msg, color = PvTheme.PrimaryText, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (vm.isBusyMessage == null) {
                    Text(
                        "✕",
                        color = PvTheme.SecondaryText,
                        fontSize = 12.sp,
                        modifier = Modifier.clickable { vm.statusBanner = null },
                    )
                }
            }
        }

        val topBarInsetOffset = 88.dp
        when (vm.activePanel) {
            StudioPanel.ACTIONS -> ActionsPopover(
                vm = vm,
                onFitCanvas = { surfaceRef?.fitCanvasToViewport() },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = topBarInsetOffset, start = 14.dp, end = 14.dp),
            )
            StudioPanel.ADJUSTMENTS -> AdjustmentsPopover(
                vm = vm,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = topBarInsetOffset, start = if (compactWidth) 14.dp else 82.dp, end = 14.dp),
            )
            StudioPanel.SELECTION_BAR -> SelectionToolbar(
                vm = vm,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 22.dp, start = 12.dp, end = 12.dp),
            )
            StudioPanel.TRANSFORM_BAR -> TransformToolbar(
                vm = vm,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 22.dp, start = 12.dp, end = 12.dp),
            )
            StudioPanel.BRUSH_LIBRARY -> BrushLibraryPopover(
                vm = vm,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = topBarInsetOffset, end = 14.dp, start = 14.dp),
            )
            StudioPanel.LAYERS -> LayersPopover(
                vm = vm,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = topBarInsetOffset, end = 14.dp, start = 14.dp),
            )
            StudioPanel.COLOR -> ColorPopover(
                vm = vm,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = topBarInsetOffset, end = 14.dp, start = 14.dp),
            )
            StudioPanel.BRUSH_STUDIO -> BrushStudioDialog(vm = vm)
            StudioPanel.GRADIENT_EDITOR -> GradientEditorDialog(vm = vm)
            StudioPanel.STABILIZATION -> StabilizationStudioDialog(vm = vm)
            StudioPanel.STYLUS_DIAGNOSTICS -> StylusDiagnosticsDialog(vm = vm)
            StudioPanel.PLUGIN_MANAGER -> PluginManagerDialog(vm = vm)
            StudioPanel.NONE -> {}
        }
    }
}

@Composable
private fun StudioTopBar(
    vm: StudioViewModel,
    compactWidth: Boolean,
    showCenterPill: Boolean,
    onGallery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val iconButtonW = if (compactWidth) 36.dp else 44.dp
    val gap = if (compactWidth) 2.dp else 6.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(PvTheme.TopBarSurface)
            .statusBarsPadding()
            .height(PvTheme.BarHeight)
            .padding(horizontal = if (compactWidth) 8.dp else 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onGallery) {
                Text(
                    "Gallery",
                    color = PvTheme.BarInk,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (compactWidth) 13.sp else 15.sp,
                )
            }
            TopToolIcon(
                icon = PvIcons.Wrench,
                label = "Actions",
                width = iconButtonW,
                selected = vm.activePanel == StudioPanel.ACTIONS,
                onClick = {
                    vm.activePanel = if (vm.activePanel == StudioPanel.ACTIONS) StudioPanel.NONE else StudioPanel.ACTIONS
                },
            )
            TopToolIcon(
                icon = PvIcons.Adjustments,
                label = "Adjustments",
                width = iconButtonW,
                selected = vm.activePanel == StudioPanel.ADJUSTMENTS,
                onClick = {
                    vm.activePanel = if (vm.activePanel == StudioPanel.ADJUSTMENTS) StudioPanel.NONE else StudioPanel.ADJUSTMENTS
                },
            )
            TopToolIcon(
                icon = PvIcons.Selection,
                label = "Selection",
                width = iconButtonW,
                selected = vm.activeTool == ToolMode.SELECTION,
                onClick = {
                    vm.selectTool(if (vm.activeTool == ToolMode.SELECTION) ToolMode.BRUSH else ToolMode.SELECTION)
                },
            )
            TopToolIcon(
                icon = PvIcons.Transform,
                label = "Transform",
                width = iconButtonW,
                selected = vm.activeTool == ToolMode.TRANSFORM,
                onClick = {
                    if (vm.activeTool == ToolMode.TRANSFORM) vm.commitTransformSession() else vm.selectTool(ToolMode.TRANSFORM)
                },
            )
        }

        if (showCenterPill) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(PvTheme.CardSurface)
                    .clickable { vm.activePanel = StudioPanel.STABILIZATION }
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val stabStatus = if (vm.activeStabilization.enabled) vm.activeStabilization.mode.displayName else "Stab Off"
                Text(
                    text = "${vm.currentBrush.name}  •  $stabStatus",
                    color = PvTheme.SecondaryText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopToolIcon(
                icon = PvIcons.Brush,
                label = "Paint",
                width = iconButtonW,
                selected = vm.activeTool == ToolMode.BRUSH || vm.activePanel == StudioPanel.BRUSH_LIBRARY,
                onClick = {
                    if (vm.activeTool == ToolMode.BRUSH) {
                        vm.activePanel = if (vm.activePanel == StudioPanel.BRUSH_LIBRARY) StudioPanel.NONE else StudioPanel.BRUSH_LIBRARY
                    } else {
                        vm.selectTool(ToolMode.BRUSH)
                    }
                },
            )
            TopToolIcon(
                icon = PvIcons.Smudge,
                label = "Smudge",
                width = iconButtonW,
                selected = vm.activeTool == ToolMode.SMUDGE,
                onClick = {
                    if (vm.activeTool == ToolMode.SMUDGE) {
                        vm.activePanel = if (vm.activePanel == StudioPanel.BRUSH_LIBRARY) StudioPanel.NONE else StudioPanel.BRUSH_LIBRARY
                    } else {
                        vm.selectTool(ToolMode.SMUDGE)
                    }
                },
            )
            TopToolIcon(
                icon = PvIcons.Eraser,
                label = "Erase",
                width = iconButtonW,
                selected = vm.activeTool == ToolMode.ERASER,
                onClick = {
                    if (vm.activeTool == ToolMode.ERASER) {
                        vm.activePanel = if (vm.activePanel == StudioPanel.BRUSH_LIBRARY) StudioPanel.NONE else StudioPanel.BRUSH_LIBRARY
                    } else {
                        vm.selectTool(ToolMode.ERASER)
                    }
                },
            )
            TopToolIcon(
                icon = PvIcons.Layers,
                label = "Layers",
                width = iconButtonW,
                selected = vm.activePanel == StudioPanel.LAYERS,
                onClick = {
                    vm.activePanel = if (vm.activePanel == StudioPanel.LAYERS) StudioPanel.NONE else StudioPanel.LAYERS
                },
            )
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(if (compactWidth) 26.dp else 30.dp)
                    .clip(CircleShape)
                    .background(Color(vm.activeColorArgb))
                    .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                    .clickable {
                        vm.activePanel = if (vm.activePanel == StudioPanel.COLOR) StudioPanel.NONE else StudioPanel.COLOR
                    },
            )
        }
    }
}

@Composable
private fun TopToolIcon(
    icon: ImageVector,
    label: String,
    width: Dp,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(width = width, height = 36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) PvTheme.BrandBlue.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) PvTheme.BrandBlue else PvTheme.BarInk,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun StudioSideBar(
    vm: StudioViewModel,
    sliderHeight: Dp,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(PvTheme.SideBarWidth)
            .clip(RoundedCornerShape(20.dp))
            .background(PvTheme.SideBarBg)
            .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(20.dp))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        VerticalStudioSlider(
            label = "${vm.currentBrush.sizePx.roundToInt()}px",
            value = vm.brushSizeNormalized(),
            height = sliderHeight,
            onValueChange = { vm.updateBrushSizeNormalized(it) },
        )

        IconButton(
            onClick = {
                vm.selectTool(if (vm.activeTool == ToolMode.EYEDROPPER) ToolMode.BRUSH else ToolMode.EYEDROPPER)
            },
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (vm.activeTool == ToolMode.EYEDROPPER) PvTheme.BrandBlue else PvTheme.CardSurfaceAlt),
        ) {
            Icon(
                PvIcons.Eyedropper,
                contentDescription = "Eyedropper",
                tint = if (vm.activeTool == ToolMode.EYEDROPPER) Color.White else PvTheme.PrimaryText,
                modifier = Modifier.size(18.dp),
            )
        }

        VerticalStudioSlider(
            label = "${(vm.currentBrush.opacity * 100f).roundToInt()}%",
            value = vm.currentBrush.opacity,
            height = sliderHeight,
            onValueChange = { vm.updateBrushOpacity(it) },
        )

        IconButton(
            onClick = { vm.undo() },
            enabled = vm.canUndo,
            modifier = Modifier.size(34.dp),
        ) {
            Icon(
                PvIcons.Undo,
                contentDescription = "Undo",
                tint = if (vm.canUndo) PvTheme.PrimaryText else PvTheme.MutedText,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(
            onClick = { vm.redo() },
            enabled = vm.canRedo,
            modifier = Modifier.size(34.dp),
        ) {
            Icon(
                PvIcons.Redo,
                contentDescription = "Redo",
                tint = if (vm.canRedo) PvTheme.PrimaryText else PvTheme.MutedText,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun VerticalStudioSlider(
    label: String,
    value: Float,
    height: Dp,
    onValueChange: (Float) -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 10.sp, color = PvTheme.SecondaryText, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(height)
                .clip(RoundedCornerShape(13.dp))
                .background(PvTheme.SliderTrackBg)
                .pointerInput(height) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        onValueChange(1f - (down.position.y / size.height.toFloat()).coerceIn(0f, 1f))
                        while (true) {
                            val event = awaitPointerEvent()
                            val pt = event.changes.firstOrNull() ?: break
                            if (!pt.pressed) break
                            pt.consume()
                            onValueChange(1f - (pt.position.y / size.height.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            val fillFrac = value.coerceIn(0.02f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(fillFrac)
                    .background(PvTheme.BrandBlue.copy(alpha = 0.55f)),
            )
            val travelDp = (height - 18.dp).coerceAtLeast(10.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset {
                        val yPx = ((1f - fillFrac) * travelDp.toPx()).roundToInt()
                        IntOffset(0, yPx)
                    }
                    .width(30.dp)
                    .height(16.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(PvTheme.SliderThumbBg),
            )
        }
    }
}

@Composable
private fun ReferenceFloatingCard(
    bitmap: Bitmap?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeBmp = bitmap?.takeIf { !it.isRecycled }
    val img = remember(safeBmp) { safeBmp?.asImageBitmap() }
    Column(
        modifier = modifier
            .width(200.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(PvTheme.PopoverFill)
            .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(16.dp))
            .padding(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Reference", color = PvTheme.PrimaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("Close", color = PvTheme.BrandBlue, fontSize = 12.sp, modifier = Modifier.clickable(onClick = onClose))
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            if (img != null) {
                Image(bitmap = img, contentDescription = "Reference", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
        }
    }
}
