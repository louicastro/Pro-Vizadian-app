package io.github.artcraftandroid.provizadian.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.artcraftandroid.provizadian.canvas.StudioPanel
import io.github.artcraftandroid.provizadian.canvas.StudioViewModel
import io.github.artcraftandroid.provizadian.canvas.ToolMode
import io.github.artcraftandroid.provizadian.engine.ColorHarmonyMode
import io.github.artcraftandroid.provizadian.engine.ColorMath
import io.github.artcraftandroid.provizadian.engine.GradientStop
import io.github.artcraftandroid.provizadian.engine.SelectionShapeMode
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPopover(vm: StudioViewModel, modifier: Modifier = Modifier) {
    var harmonyMode by remember { mutableStateOf(ColorHarmonyMode.TRIADIC) }
    var hexInput by remember(vm.activeColorArgb) { mutableStateOf(ColorMath.toHexRgb(vm.activeColorArgb)) }

    Column(
        modifier = modifier
            .widthIn(max = 368.dp)
            .fillMaxWidth(0.92f)
            .heightIn(max = 570.dp)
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
            Text("Colour Studio", color = PvTheme.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = vm.activeTool == ToolMode.FLOOD_FILL,
                    onClick = {
                        vm.selectTool(if (vm.activeTool == ToolMode.FLOOD_FILL) ToolMode.BRUSH else ToolMode.FLOOD_FILL)
                    },
                    label = { Text("ColorDrop", fontSize = 11.sp) },
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(vm.activeColorArgb))
                        .border(1.5.dp, Color.White, CircleShape),
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        PrimaryScrollableTabRow(
            selectedTabIndex = vm.colorTabIndex,
            containerColor = PvTheme.CardSurface,
            contentColor = PvTheme.BrandBlue,
            edgePadding = 4.dp,
        ) {
            listOf("Disc", "Classic", "Harmony", "Value", "Swatches", "Gradients").forEachIndexed { idx, title ->
                Tab(
                    selected = vm.colorTabIndex == idx,
                    onClick = { vm.colorTabIndex = idx },
                    text = { Text(title, fontSize = 11.sp, maxLines = 1) },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (vm.colorTabIndex) {
                0 -> {
                    HsvDiscSelector(
                        hue = vm.activeHsv.hue,
                        sat = vm.activeHsv.saturation,
                        value = vm.activeHsv.value,
                        onPickHueSat = { h, s -> vm.setActiveHsv(h, s, vm.activeHsv.value) },
                    )
                    StudioSlider("Brightness (V)", vm.activeHsv.value, 0f..1f) {
                        vm.setActiveHsv(vm.activeHsv.hue, vm.activeHsv.saturation, it)
                    }
                }
                1 -> {
                    ClassicSquareSelector(
                        hue = vm.activeHsv.hue,
                        sat = vm.activeHsv.saturation,
                        value = vm.activeHsv.value,
                        onPickSatVal = { s, v -> vm.setActiveHsv(vm.activeHsv.hue, s, v) },
                    )
                    StudioSlider("Hue °", vm.activeHsv.hue, 0f..360f) {
                        vm.setActiveHsv(it, vm.activeHsv.saturation, vm.activeHsv.value)
                    }
                }
                2 -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ColorHarmonyMode.entries.forEach { m ->
                            FilterChip(
                                selected = harmonyMode == m,
                                onClick = { harmonyMode = m },
                                label = { Text(m.displayName, fontSize = 11.sp) },
                            )
                        }
                    }
                    val cols = ColorMath.harmonyColors(vm.activeHsv, harmonyMode)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        cols.forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(c))
                                    .border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                    .clickable { vm.setActiveColor(c) },
                            )
                        }
                    }
                    StudioSlider("Hue °", vm.activeHsv.hue, 0f..360f) {
                        vm.setActiveHsv(it, vm.activeHsv.saturation, vm.activeHsv.value)
                    }
                }
                3 -> {
                    StudioSlider("Hue °", vm.activeHsv.hue, 0f..360f) {
                        vm.setActiveHsv(it, vm.activeHsv.saturation, vm.activeHsv.value)
                    }
                    StudioSlider("Saturation %", vm.activeHsv.saturation * 100f, 0f..100f) {
                        vm.setActiveHsv(vm.activeHsv.hue, it / 100f, vm.activeHsv.value)
                    }
                    StudioSlider("Brightness %", vm.activeHsv.value * 100f, 0f..100f) {
                        vm.setActiveHsv(vm.activeHsv.hue, vm.activeHsv.saturation, it / 100f)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = hexInput,
                            onValueChange = { hexInput = it },
                            label = { Text("HEX") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(onClick = { vm.setActiveColor(ColorMath.parseHexRgb(hexInput, vm.activeColorArgb)) }) {
                            Text("Apply")
                        }
                    }
                }
                4 -> {
                    vm.palettes.forEach { pal ->
                        Text(pal.name, color = PvTheme.PrimaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            pal.colors.forEach { c ->
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(c))
                                        .clickable { vm.setActiveColor(c) },
                                )
                            }
                        }
                    }
                }
                5 -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Gradient Library", color = PvTheme.PrimaryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { vm.activePanel = StudioPanel.GRADIENT_EDITOR }) {
                            Text("Edit Stops", color = PvTheme.BrandBlue)
                        }
                    }
                    vm.gradients.forEach { g ->
                        val selected = g.id == vm.selectedGradientId
                        val safeStops = safeColorStops(g.stops)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    1.5.dp,
                                    if (selected) PvTheme.BrandBlue else PvTheme.PopoverEdge,
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable { vm.selectedGradientId = g.id }
                                .padding(8.dp),
                        ) {
                            Text(g.name, color = PvTheme.PrimaryText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Brush.horizontalGradient(colorStops = safeStops)),
                            )
                        }
                    }
                    Button(
                        onClick = { vm.applyImageAdjustment("gradient_map", 1.0f) },
                        colors = ButtonDefaults.buttonColors(containerColor = PvTheme.BrandBlue),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Apply Gradient Map to Layer", color = Color.White) }
                }
            }

            Text("History", color = PvTheme.SecondaryText, fontSize = 11.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                vm.recentColors.forEach { c ->
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                            .clickable { vm.setActiveColor(c) },
                    )
                }
            }
        }
    }
}

private fun safeColorStops(stops: List<GradientStop>): Array<Pair<Float, Color>> {
    val sorted = stops.sortedBy { it.position }
    return if (sorted.size >= 2) {
        sorted.map { it.position.coerceIn(0f, 1f) to Color(it.argb) }.toTypedArray()
    } else {
        arrayOf(0f to Color.Black, 1f to Color.White)
    }
}

@Composable
private fun HsvDiscSelector(
    hue: Float,
    sat: Float,
    value: Float,
    onPickHueSat: (Float, Float) -> Unit,
) {
    val hueColors = remember {
        (0..360 step 30).map { Color(ColorMath.hsvToArgb(it.toFloat(), 1f, 1f)) }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(190.dp)
                .clip(CircleShape)
                .pointerInput(value) {
                    fun updateAt(pos: Offset) {
                        val cx = size.width * 0.5f
                        val cy = size.height * 0.5f
                        val dx = pos.x - cx
                        val dy = pos.y - cy
                        val rMax = cx.coerceAtLeast(1f)
                        val dist = (hypot(dx, dy) / rMax).coerceIn(0f, 1f)
                        val deg = ((atan2(dy, dx) * 180f / PI.toFloat()) + 360f) % 360f
                        onPickHueSat(deg, dist)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        updateAt(down.position)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val pt = ev.changes.firstOrNull() ?: break
                            if (!pt.pressed) break
                            pt.consume()
                            updateAt(pt.position)
                        }
                    }
                },
        ) {
            drawCircle(Brush.sweepGradient(hueColors))
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(ColorMath.hsvToArgb(0f, 0f, value)), Color.Transparent),
                ),
            )
            val (px, py) = ColorMath.hueSatPoint(hue, sat)
            val cx = px * size.width
            val cy = py * size.height
            drawCircle(Color.White, radius = 9.dp.toPx(), center = Offset(cx, cy), style = Stroke(2.5.dp.toPx()))
        }
    }
}

@Composable
private fun ClassicSquareSelector(
    hue: Float,
    sat: Float,
    value: Float,
    onPickSatVal: (Float, Float) -> Unit,
) {
    val pureHue = Color(ColorMath.hsvToArgb(hue, 1f, 1f))
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(175.dp)
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(hue) {
                fun updateAt(pos: Offset) {
                    val s = (pos.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val v = 1f - (pos.y / size.height.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onPickSatVal(s, v)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    updateAt(down.position)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val pt = ev.changes.firstOrNull() ?: break
                        if (!pt.pressed) break
                        pt.consume()
                        updateAt(pt.position)
                    }
                }
            },
    ) {
        drawRect(Brush.horizontalGradient(listOf(Color.White, pureHue)))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        val cx = sat * size.width
        val cy = (1f - value) * size.height
        drawCircle(Color.White, radius = 8.dp.toPx(), center = Offset(cx, cy), style = Stroke(2.dp.toPx()))
    }
}

@Composable
fun GradientEditorDialog(vm: StudioViewModel) {
    val preset = vm.selectedGradient
    var working by remember(preset.id) { mutableStateOf(preset) }
    var selectedStopIdx by remember(preset.id) { mutableIntStateOf(0) }

    Dialog(onDismissRequest = { vm.activePanel = StudioPanel.COLOR }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(PvTheme.PopoverFill)
                .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Gradient Stop Editor", color = PvTheme.PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            val stopsArr = safeColorStops(working.stops)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.horizontalGradient(colorStops = stopsArr))
                    .pointerInput(working) {
                        detectTapGestures { off ->
                            val pos = (off.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            val newStops = (working.stops + GradientStop("st_${System.nanoTime()}", pos, vm.activeColorArgb))
                                .sortedBy { it.position }
                            working = working.copy(stops = newStops)
                            selectedStopIdx = newStops.indexOfFirst { it.position == pos }.coerceAtLeast(0)
                        }
                    },
            )
            Text("Tap bar to insert stop • Tap swatch dot to recolor • Drag position", color = PvTheme.SecondaryText, fontSize = 11.sp)

            working.stops.getOrNull(selectedStopIdx)?.let { sel ->
                StudioSlider("Selected Stop Position %", sel.position * 100f, 0f..100f) { pct ->
                    val updated = working.stops.toMutableList()
                    if (selectedStopIdx in updated.indices) {
                        updated[selectedStopIdx] = sel.copy(position = pct / 100f)
                        working = working.copy(stops = updated.sortedBy { it.position })
                        selectedStopIdx = working.stops.indexOfFirst { it.id == sel.id }.coerceAtLeast(0)
                    }
                }
            }

            LazyColumn(modifier = Modifier.heightIn(max = 180.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(working.stops, key = { it.id }) { s ->
                    val idx = working.stops.indexOfFirst { it.id == s.id }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (idx == selectedStopIdx) PvTheme.CardSurfaceAlt else PvTheme.CardSurface)
                            .clickable { if (idx >= 0) selectedStopIdx = idx }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(s.argb))
                                .clickable {
                                    if (idx >= 0) {
                                        val updated = working.stops.toMutableList()
                                        updated[idx] = s.copy(argb = vm.activeColorArgb)
                                        working = working.copy(stops = updated)
                                    }
                                },
                        )
                        Text("${(s.position * 100).roundToInt()}%", color = PvTheme.PrimaryText, fontSize = 12.sp, modifier = Modifier.width(42.dp))
                        if (working.stops.size > 2) {
                            Text(
                                "Remove",
                                color = PvTheme.DangerRed,
                                fontSize = 11.sp,
                                modifier = Modifier.clickable {
                                    if (idx >= 0 && working.stops.size > 2) {
                                        val updated = working.stops.toMutableList().apply { removeAt(idx) }
                                        working = working.copy(stops = updated)
                                        selectedStopIdx = selectedStopIdx.coerceIn(0, updated.lastIndex)
                                    }
                                },
                            )
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                OutlinedButton(onClick = {
                    vm.saveGradientPreset(working)
                    vm.applyImageAdjustment("gradient_map", 1f)
                    vm.activePanel = StudioPanel.NONE
                }) { Text("Save & Apply Map", color = PvTheme.AccentCyan, fontSize = 12.sp) }
                Button(
                    onClick = {
                        vm.saveGradientPreset(working)
                        vm.activePanel = StudioPanel.COLOR
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PvTheme.BrandBlue),
                ) { Text("Save", color = Color.White) }
            }
        }
    }
}

@Composable
fun AdjustmentsPopover(vm: StudioViewModel, modifier: Modifier = Modifier) {
    var hueShift by remember { mutableFloatStateOf(0f) }
    var satMult by remember { mutableFloatStateOf(1f) }
    var brightDelta by remember { mutableFloatStateOf(0f) }
    var blurRadius by remember { mutableFloatStateOf(4f) }
    var sharpenAmt by remember { mutableFloatStateOf(0.6f) }
    var noiseAmt by remember { mutableFloatStateOf(0.25f) }

    Column(
        modifier = modifier
            .widthIn(max = 320.dp)
            .fillMaxWidth(0.90f)
            .clip(RoundedCornerShape(PvTheme.PopoverCorner))
            .background(PvTheme.PopoverFill)
            .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(PvTheme.PopoverCorner))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Adjustments & Filters", color = PvTheme.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.Bold)

        StudioSlider("Hue Shift °", hueShift, -180f..180f) { hueShift = it }
        StudioSlider("Saturation", satMult, 0f..2f) { satMult = it }
        StudioSlider("Brightness", brightDelta, -0.5f..0.5f) { brightDelta = it }
        Button(
            onClick = { vm.applyImageAdjustment("hsb", hueShift, satMult, brightDelta) },
            colors = ButtonDefaults.buttonColors(containerColor = PvTheme.BrandBlue),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Apply Hue / Saturation / Brightness", color = Color.White, fontSize = 12.sp) }

        StudioSlider("Gaussian Blur Radius", blurRadius, 1f..20f) { blurRadius = it }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { vm.applyImageAdjustment("blur", blurRadius) }, modifier = Modifier.weight(1f)) {
                Text("Blur", color = PvTheme.PrimaryText, fontSize = 11.sp)
            }
            OutlinedButton(onClick = { vm.applyImageAdjustment("sharpen", sharpenAmt) }, modifier = Modifier.weight(1f)) {
                Text("Sharpen", color = PvTheme.PrimaryText, fontSize = 11.sp)
            }
            OutlinedButton(onClick = { vm.applyImageAdjustment("noise", noiseAmt) }, modifier = Modifier.weight(1f)) {
                Text("Noise", color = PvTheme.PrimaryText, fontSize = 11.sp)
            }
        }
        Button(
            onClick = { vm.applyImageAdjustment("gradient_map", 1f) },
            colors = ButtonDefaults.buttonColors(containerColor = PvTheme.CardSurfaceAlt),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Apply Gradient Map (${vm.selectedGradient.name})", color = PvTheme.AccentCyan, fontSize = 12.sp)
        }
    }
}

@Composable
fun SelectionToolbar(vm: StudioViewModel, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .clip(RoundedCornerShape(22.dp))
            .background(PvTheme.PopoverFill)
            .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(22.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SelectionShapeMode.entries.forEach { m ->
            FilterChip(
                selected = vm.activeSelection.shapeMode == m,
                onClick = { vm.activeSelection = vm.activeSelection.copy(shapeMode = m) },
                label = { Text(m.label, fontSize = 11.sp) },
            )
        }
        TextButton(onClick = { vm.fillActiveSelectionWithActiveColor() }) {
            Text("Fill", color = PvTheme.BrandBlue, fontWeight = FontWeight.SemiBold)
        }
        TextButton(onClick = { vm.clearActiveSelection() }) {
            Text("Clear", color = PvTheme.WarningAmber)
        }
        TextButton(onClick = {
            vm.activeSelection = vm.activeSelection.copy(inverted = !vm.activeSelection.inverted)
        }) {
            Text(if (vm.activeSelection.inverted) "Inverted" else "Invert", color = PvTheme.PrimaryText)
        }
        TextButton(onClick = {
            vm.activeSelection = vm.activeSelection.copy(isActive = false, inverted = false)
            vm.selectTool(ToolMode.BRUSH)
        }) {
            Text("Done", color = PvTheme.SuccessGreen)
        }
    }
}

@Composable
fun TransformToolbar(vm: StudioViewModel, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth(0.92f)
            .clip(RoundedCornerShape(22.dp))
            .background(PvTheme.PopoverFill)
            .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(22.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Transform Layer (Drag canvas to move)", color = PvTheme.PrimaryText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        StudioSlider("Scale", vm.transformScale, 0.2f..3f) {
            vm.transformScale = it; vm.applyTransformPreview()
        }
        StudioSlider("Rotate °", vm.transformRotationDeg, -180f..180f) {
            vm.transformRotationDeg = it; vm.applyTransformPreview()
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { vm.cancelTransformSession() }) { Text("Cancel", color = PvTheme.DangerRed) }
            Button(
                onClick = { vm.commitTransformSession() },
                colors = ButtonDefaults.buttonColors(containerColor = PvTheme.BrandBlue),
            ) { Text("Commit Transform", color = Color.White) }
        }
    }
}
