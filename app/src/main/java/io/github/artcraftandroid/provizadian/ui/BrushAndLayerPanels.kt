package io.github.artcraftandroid.provizadian.ui

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.artcraftandroid.provizadian.canvas.StudioPanel
import io.github.artcraftandroid.provizadian.canvas.StudioViewModel
import io.github.artcraftandroid.provizadian.engine.BrushCategory
import io.github.artcraftandroid.provizadian.engine.BrushPreset
import io.github.artcraftandroid.provizadian.engine.BrushRenderer
import io.github.artcraftandroid.provizadian.engine.BrushShape
import io.github.artcraftandroid.provizadian.engine.BrushTexture
import io.github.artcraftandroid.provizadian.engine.LayerBlendMode
import io.github.artcraftandroid.provizadian.engine.StabilizationConfig
import io.github.artcraftandroid.provizadian.engine.StabilizationMode
import io.github.artcraftandroid.provizadian.engine.StabilizationPreset
import io.github.artcraftandroid.provizadian.engine.StabilizedPoint
import io.github.artcraftandroid.provizadian.engine.SymmetryMode
import kotlin.math.roundToInt

@Composable
fun BrushLibraryPopover(vm: StudioViewModel, modifier: Modifier = Modifier) {
    var favoritesOnly by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .widthIn(max = 470.dp)
            .fillMaxWidth(0.92f)
            .heightIn(max = 560.dp)
            .clip(RoundedCornerShape(PvTheme.PopoverCorner))
            .background(PvTheme.PopoverFill)
            .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(PvTheme.PopoverCorner))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Brush Library", color = PvTheme.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = favoritesOnly,
                    onClick = { favoritesOnly = !favoritesOnly },
                    label = { Text("★ Fav", fontSize = 11.sp) },
                )
                Button(
                    onClick = { vm.createNewCustomBrush("Custom Brush") },
                    colors = ButtonDefaults.buttonColors(containerColor = PvTheme.BrandBlue),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("+ New", color = Color.White, fontSize = 12.sp) }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LazyColumn(modifier = Modifier.width(142.dp)) {
                items(BrushCategory.entries, key = { it.name }) { cat ->
                    val selected = cat == vm.selectedBrushCategory && !favoritesOnly
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) PvTheme.RowSelected else Color.Transparent)
                            .clickable {
                                favoritesOnly = false
                                vm.selectedBrushCategory = cat
                            }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = cat.displayName,
                            color = if (selected) Color.White else PvTheme.PrimaryText,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            val visibleBrushes = vm.brushes.filter { b ->
                if (favoritesOnly) b.isFavorite else b.category == vm.selectedBrushCategory
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(visibleBrushes, key = { it.id }) { brush ->
                    val isSelected = brush.id == vm.selectedBrushId
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) PvTheme.BrandBlue.copy(alpha = 0.25f) else PvTheme.CardSurface)
                            .border(
                                1.dp,
                                if (isSelected) PvTheme.BrandBlue else PvTheme.PopoverEdge,
                                RoundedCornerShape(12.dp),
                            )
                            .clickable { vm.selectBrush(brush) }
                            .padding(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = brush.name,
                                color = PvTheme.PrimaryText,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (brush.isFavorite) "★" else "☆",
                                color = if (brush.isFavorite) PvTheme.WarningAmber else PvTheme.MutedText,
                                fontSize = 16.sp,
                                modifier = Modifier.clickable {
                                    vm.updateBrush(brush.copy(isFavorite = !brush.isFavorite))
                                },
                            )
                        }
                        Text(
                            text = "${brush.shape.displayName} • ${brush.sizePx.roundToInt()}px • ${brush.stabilization.mode.displayName}",
                            color = PvTheme.SecondaryText,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Studio",
                                color = PvTheme.AccentCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    vm.editingBrush = brush
                                    vm.activePanel = StudioPanel.BRUSH_STUDIO
                                },
                            )
                            Text(
                                "Duplicate",
                                color = PvTheme.SecondaryText,
                                fontSize = 11.sp,
                                modifier = Modifier.clickable { vm.duplicateBrush(brush) },
                            )
                            if (!brush.isBuiltIn) {
                                Text(
                                    "Delete",
                                    color = PvTheme.DangerRed,
                                    fontSize = 11.sp,
                                    modifier = Modifier.clickable { vm.deleteBrush(brush.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrushStudioDialog(vm: StudioViewModel) {
    val brush = vm.editingBrush ?: vm.currentBrush
    var tab by remember { mutableIntStateOf(0) }
    var renameText by remember(brush.id) { mutableStateOf(brush.name) }

    Dialog(
        onDismissRequest = { vm.activePanel = StudioPanel.BRUSH_LIBRARY },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints {
            val isWide = maxWidth >= 680.dp
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .heightIn(max = 660.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(PvTheme.PopoverFill)
                    .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(24.dp))
                    .padding(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Brush Studio — ${brush.name}",
                        color = PvTheme.PrimaryText,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { vm.activePanel = StudioPanel.BRUSH_LIBRARY },
                        colors = ButtonDefaults.buttonColors(containerColor = PvTheme.BrandBlue),
                    ) { Text("Done", color = Color.White) }
                }

                Spacer(Modifier.height(10.dp))

                val settingsContent: @Composable (Modifier) -> Unit = { mod ->
                    Column(modifier = mod) {
                        PrimaryTabRow(
                            selectedTabIndex = tab,
                            containerColor = PvTheme.CardSurface,
                            contentColor = PvTheme.BrandBlue,
                        ) {
                            listOf("Stroke", "Shape", "Dynamics", "Stabilize").forEachIndexed { idx, title ->
                                Tab(
                                    selected = tab == idx,
                                    onClick = { tab = idx },
                                    text = { Text(title, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            when (tab) {
                                0 -> {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = renameText,
                                            onValueChange = { renameText = it },
                                            label = { Text("Brush Name") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                        OutlinedButton(onClick = {
                                            if (renameText.isNotBlank()) vm.updateBrush(brush.copy(name = renameText.trim()))
                                        }) { Text("Rename", color = PvTheme.PrimaryText) }
                                    }
                                    StudioSlider("Size (px)", brush.sizePx, 1f..320f) {
                                        vm.updateBrush(brush.copy(sizePx = it))
                                    }
                                    StudioSlider("Min Size %", brush.minSizePct * 100f, 2f..100f) {
                                        vm.updateBrush(brush.copy(minSizePct = it / 100f))
                                    }
                                    StudioSlider("Max Size %", brush.maxSizePct * 100f, 50f..200f) {
                                        vm.updateBrush(brush.copy(maxSizePct = it / 100f))
                                    }
                                    StudioSlider("Opacity %", brush.opacity * 100f, 1f..100f) {
                                        vm.updateBrush(brush.copy(opacity = it / 100f))
                                    }
                                    StudioSlider("Flow %", brush.flow * 100f, 1f..100f) {
                                        vm.updateBrush(brush.copy(flow = it / 100f))
                                    }
                                    StudioSlider("Spacing %", brush.spacing * 100f, 2f..120f) {
                                        vm.updateBrush(brush.copy(spacing = it / 100f))
                                    }
                                }
                                1 -> {
                                    Text("Brush Shape Tip", color = PvTheme.SecondaryText, fontSize = 12.sp)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        BrushShape.entries.forEach { s ->
                                            FilterChip(
                                                selected = brush.shape == s,
                                                onClick = { vm.updateBrush(brush.copy(shape = s)) },
                                                label = { Text(s.displayName, fontSize = 11.sp) },
                                            )
                                        }
                                    }
                                    Text("Surface Grain Texture", color = PvTheme.SecondaryText, fontSize = 12.sp)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        BrushTexture.entries.forEach { tex ->
                                            FilterChip(
                                                selected = brush.texture == tex,
                                                onClick = { vm.updateBrush(brush.copy(texture = tex)) },
                                                label = { Text(tex.displayName, fontSize = 11.sp) },
                                            )
                                        }
                                    }
                                    StudioSlider("Hardness %", brush.hardness * 100f, 0f..100f) {
                                        vm.updateBrush(brush.copy(hardness = it / 100f))
                                    }
                                    StudioSlider("Tip Rotation °", brush.rotationDeg, 0f..360f) {
                                        vm.updateBrush(brush.copy(rotationDeg = it))
                                    }
                                    StudioSlider("Scattering %", brush.scattering * 100f, 0f..100f) {
                                        vm.updateBrush(brush.copy(scattering = it / 100f))
                                    }
                                    StudioSlider("Size/Angle Jitter %", brush.jitter * 100f, 0f..100f) {
                                        vm.updateBrush(brush.copy(jitter = it / 100f))
                                    }
                                }
                                2 -> {
                                    StudioSlider("Pressure -> Size %", brush.pressureSize * 100f, 0f..100f) {
                                        vm.updateBrush(brush.copy(pressureSize = it / 100f))
                                    }
                                    StudioSlider("Pressure -> Opacity %", brush.pressureOpacity * 100f, 0f..100f) {
                                        vm.updateBrush(brush.copy(pressureOpacity = it / 100f))
                                    }
                                    StudioSlider("Tilt -> Size %", brush.tiltSize * 100f, 0f..100f) {
                                        vm.updateBrush(brush.copy(tiltSize = it / 100f))
                                    }
                                    StudioSlider("Velocity Response", brush.velocitySize * 100f, -100f..100f) {
                                        vm.updateBrush(brush.copy(velocitySize = it / 100f))
                                    }
                                    StudioSlider("Wetness (Pigment Mix) %", brush.wetness * 100f, 0f..100f) {
                                        vm.updateBrush(brush.copy(wetness = it / 100f))
                                    }
                                    StudioSlider("Smudge Pull %", brush.smudgePull * 100f, 0f..100f) {
                                        vm.updateBrush(brush.copy(smudgePull = it / 100f))
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("Tilt -> Nib Angle", color = PvTheme.PrimaryText, fontSize = 13.sp)
                                        Switch(
                                            checked = brush.tiltAngle,
                                            onCheckedChange = { vm.updateBrush(brush.copy(tiltAngle = it)) },
                                        )
                                    }
                                }
                                3 -> {
                                    val stab = brush.stabilization
                                    Text("Per-Brush Stabilization Mode", color = PvTheme.SecondaryText, fontSize = 12.sp)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StabilizationMode.entries.forEach { m ->
                                            FilterChip(
                                                selected = stab.mode == m,
                                                onClick = { vm.updateBrush(brush.copy(stabilization = stab.copy(mode = m))) },
                                                label = { Text(m.displayName, fontSize = 11.sp) },
                                            )
                                        }
                                    }
                                    Text("Quick Presets", color = PvTheme.SecondaryText, fontSize = 12.sp)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StabilizationPreset.entries.forEach { p ->
                                            FilterChip(
                                                selected = stab.preset == p,
                                                onClick = {
                                                    vm.updateBrush(
                                                        brush.copy(stabilization = StabilizationConfig.forPreset(p, stab.mode)),
                                                    )
                                                },
                                                label = { Text(p.displayName, fontSize = 11.sp) },
                                            )
                                        }
                                    }
                                    StudioSlider("Stabilization Amount %", stab.amount * 100f, 0f..100f) {
                                        vm.updateBrush(brush.copy(stabilization = stab.copy(amount = it / 100f, preset = StabilizationPreset.CUSTOM)))
                                    }
                                    StudioSlider("Corner Preservation %", stab.cornerPreservation * 100f, 0f..100f) {
                                        vm.updateBrush(brush.copy(stabilization = stab.copy(cornerPreservation = it / 100f)))
                                    }
                                }
                            }
                        }
                    }
                }

                if (isWide) {
                    Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        settingsContent(Modifier.weight(1.1f))
                        Box(modifier = Modifier.weight(0.9f)) {
                            BrushTestingPad(brush = brush, activeColorArgb = vm.activeColorArgb)
                        }
                    }
                } else {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(modifier = Modifier.height(170.dp)) {
                            BrushTestingPad(brush = brush, activeColorArgb = vm.activeColorArgb)
                        }
                        settingsContent(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun BrushTestingPad(brush: BrushPreset, activeColorArgb: Int) {
    var clearTick by remember { mutableIntStateOf(0) }
    var rev by remember { mutableIntStateOf(0) }
    val renderer = remember { BrushRenderer() }
    val testBmp = remember(clearTick) {
        Bitmap.createBitmap(640, 400, Bitmap.Config.ARGB_8888).apply {
            eraseColor(AndroidColor.rgb(26, 26, 29))
        }
    }
    DisposableEffect(testBmp) {
        onDispose {
            if (!testBmp.isRecycled) testBmp.recycle()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .background(PvTheme.CardSurface)
            .padding(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Brush Testing Pad", color = PvTheme.PrimaryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { clearTick++ }) {
                Text("Clear Pad", color = PvTheme.BrandBlue, fontSize = 12.sp)
            }
        }

        val img = remember(rev, clearTick) {
            if (testBmp.isRecycled) null else testBmp.asImageBitmap()
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(12.dp))
                .pointerInput(brush, activeColorArgb, testBmp) {
                    detectDragGestures(
                        onDragStart = { off ->
                            if (testBmp.isRecycled) return@detectDragGestures
                            renderer.beginStroke()
                            val nowT = System.nanoTime() / 1e9
                            val scaleX = 640f / size.width.toFloat().coerceAtLeast(1f)
                            val scaleY = 400f / size.height.toFloat().coerceAtLeast(1f)
                            renderer.stampPoint(
                                target = testBmp,
                                point = StabilizedPoint(
                                    x = off.x * scaleX,
                                    y = off.y * scaleY,
                                    pressure = 0.85f,
                                    tiltX = 0f,
                                    tiltY = 0f,
                                    orientation = 0f,
                                    timeSec = nowT,
                                ),
                                brush = brush,
                                activeColorArgb = activeColorArgb,
                                alphaLock = false,
                                selection = null,
                                symmetry = SymmetryMode.OFF,
                            )
                            rev++
                        },
                        onDrag = { change, _ ->
                            if (testBmp.isRecycled) return@detectDragGestures
                            change.consume()
                            val nowT = System.nanoTime() / 1e9
                            val scaleX = 640f / size.width.toFloat().coerceAtLeast(1f)
                            val scaleY = 400f / size.height.toFloat().coerceAtLeast(1f)
                            renderer.stampPoint(
                                target = testBmp,
                                point = StabilizedPoint(
                                    x = change.position.x * scaleX,
                                    y = change.position.y * scaleY,
                                    pressure = 0.8f,
                                    tiltX = 0f,
                                    tiltY = 0f,
                                    orientation = 0f,
                                    timeSec = nowT,
                                ),
                                brush = brush,
                                activeColorArgb = activeColorArgb,
                                alphaLock = false,
                                selection = null,
                                symmetry = SymmetryMode.OFF,
                            )
                            rev++
                        },
                    )
                },
        ) {
            if (img != null) {
                Image(
                    bitmap = img,
                    contentDescription = "Brush test area",
                    modifier = Modifier.fillMaxSize(),
                )
            }
            @Suppress("UNUSED_EXPRESSION")
            rev
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LayersPopover(vm: StudioViewModel, modifier: Modifier = Modifier) {
    val activeLayer = vm.currentLayer

    Column(
        modifier = modifier
            .widthIn(max = 350.dp)
            .fillMaxWidth(0.88f)
            .heightIn(max = 580.dp)
            .clip(RoundedCornerShape(PvTheme.PopoverCorner))
            .background(PvTheme.PopoverFill)
            .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(PvTheme.PopoverCorner))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Layers (${vm.layers.size})", color = PvTheme.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    "RAM: ${"%.1f".format(vm.estimatedLayerMemoryMb)} / ${vm.heapBudgetMb} MB",
                    color = PvTheme.SecondaryText,
                    fontSize = 11.sp,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { vm.addLayer() }) {
                    Text("+ Layer", color = PvTheme.BrandBlue, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = { vm.addLayer("Grouped Layer", groupName = "Group 1") }) {
                    Text("+ Group", color = PvTheme.AccentCyan, fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        if (activeLayer != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PvTheme.CardSurface)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StudioSlider(
                    label = "Opacity ${(activeLayer.meta.opacity * 100).roundToInt()}%",
                    value = activeLayer.meta.opacity,
                    range = 0f..1f,
                ) { v ->
                    vm.updateLayerMeta(vm.activeLayerIndex) { it.copy(opacity = v) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LayerChip("Alpha Lock", activeLayer.meta.alphaLocked) {
                        vm.updateLayerMeta(vm.activeLayerIndex) { it.copy(alphaLocked = !it.alphaLocked) }
                    }
                    LayerChip("Reference", activeLayer.meta.isReference) {
                        vm.toggleReferenceLayer(vm.activeLayerIndex)
                    }
                    LayerChip("Clip", activeLayer.meta.clipped) {
                        vm.updateLayerMeta(vm.activeLayerIndex) { it.copy(clipped = !it.clipped) }
                    }
                    LayerChip("Mask", activeLayer.meta.hasMask && activeLayer.meta.maskEnabled) {
                        vm.toggleLayerMask(vm.activeLayerIndex)
                    }
                    LayerChip("Lock", activeLayer.meta.locked) {
                        vm.updateLayerMeta(vm.activeLayerIndex) { it.copy(locked = !it.locked) }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Dup", color = PvTheme.AccentCyan, fontSize = 12.sp, modifier = Modifier.clickable { vm.duplicateActiveLayer() })
                    Text("Merge↓", color = PvTheme.PrimaryText, fontSize = 12.sp, modifier = Modifier.clickable { vm.mergeDownActiveLayer() })
                    Text("Clear", color = PvTheme.WarningAmber, fontSize = 12.sp, modifier = Modifier.clickable { vm.clearActiveLayer() })
                    Text("Delete", color = PvTheme.DangerRed, fontSize = 12.sp, modifier = Modifier.clickable { vm.deleteActiveLayer() })
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // Safe immutable reversed snapshot keyed by unique layer ID prevents IndexOutOfBounds crashes
        val reversedLayers = vm.layers.asReversed()
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(reversedLayers, key = { it.meta.id }) { node ->
                val idx = vm.layers.indexOfFirst { it.meta.id == node.meta.id }
                if (idx < 0) return@items
                val selected = idx == vm.activeLayerIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) PvTheme.RowSelected else PvTheme.CardSurface)
                        .clickable { vm.activeLayerIndex = idx }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val safeThumb = node.thumbnail?.takeIf { !it.isRecycled }
                    val thumb = remember(safeThumb, vm.documentRevision) { safeThumb?.asImageBitmap() }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF141416)),
                    ) {
                        if (thumb != null) Image(thumb, contentDescription = node.meta.name, modifier = Modifier.fillMaxSize())
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = (if (node.meta.groupName != null) "[${node.meta.groupName}] " else "") + node.meta.name,
                            color = if (selected) Color.White else PvTheme.PrimaryText,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val badges = buildList {
                            add(node.meta.blendMode.label)
                            add("${(node.meta.opacity * 100).roundToInt()}%")
                            if (node.meta.isReference) add("REF")
                            if (node.meta.alphaLocked) add("α-Lock")
                        }.joinToString(" • ")
                        Text(
                            text = badges,
                            color = if (node.meta.isReference) PvTheme.AccentCyan else if (selected) Color.White.copy(alpha = 0.85f) else PvTheme.SecondaryText,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable {
                                val nextOrd = (node.meta.blendMode.ordinal + 1) % LayerBlendMode.entries.size
                                vm.updateLayerMeta(idx) { it.copy(blendMode = LayerBlendMode.entries[nextOrd]) }
                            },
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (node.meta.visible) "👁" else "—",
                            color = if (node.meta.visible) Color.White else PvTheme.MutedText,
                            fontSize = 15.sp,
                            modifier = Modifier.clickable {
                                vm.updateLayerMeta(idx) { it.copy(visible = !it.visible) }
                            },
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("↑", color = PvTheme.SecondaryText, fontSize = 13.sp, modifier = Modifier.clickable { vm.moveLayer(idx, idx + 1) })
                            Text("↓", color = PvTheme.SecondaryText, fontSize = 13.sp, modifier = Modifier.clickable { vm.moveLayer(idx, idx - 1) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LayerChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) PvTheme.BrandBlue else PvTheme.CardSurfaceAlt)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(label, color = if (active) Color.White else PvTheme.PrimaryText, fontSize = 11.sp)
    }
}

@Composable
fun StudioSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = PvTheme.SecondaryText, fontSize = 12.sp)
            Text("%.2f".format(value), color = PvTheme.PrimaryText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = PvTheme.BrandBlue,
                activeTrackColor = PvTheme.BrandBlue,
                inactiveTrackColor = PvTheme.CardSurfaceAlt,
            ),
            modifier = Modifier.height(28.dp),
        )
    }
}
