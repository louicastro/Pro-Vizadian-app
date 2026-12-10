package io.github.artcraftandroid.provizadian.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.artcraftandroid.provizadian.canvas.StudioPanel
import io.github.artcraftandroid.provizadian.canvas.StudioViewModel
import io.github.artcraftandroid.provizadian.engine.ExportFormat
import io.github.artcraftandroid.provizadian.engine.GridGuideMode
import io.github.artcraftandroid.provizadian.engine.PluginCategory
import io.github.artcraftandroid.provizadian.engine.PluginSandboxManager
import io.github.artcraftandroid.provizadian.engine.StabilizationConfig
import io.github.artcraftandroid.provizadian.engine.StabilizationMode
import io.github.artcraftandroid.provizadian.engine.StabilizationPreset
import io.github.artcraftandroid.provizadian.engine.StylusButtonAction
import io.github.artcraftandroid.provizadian.engine.SymmetryMode
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActionsPopover(
    vm: StudioViewModel,
    onFitCanvas: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val importDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) vm.importFileFromUri(context, uri)
    }

    Column(
        modifier = modifier
            .widthIn(max = 390.dp)
            .fillMaxWidth(0.92f)
            .heightIn(max = 590.dp)
            .clip(RoundedCornerShape(PvTheme.PopoverCorner))
            .background(PvTheme.PopoverFill)
            .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(PvTheme.PopoverCorner))
            .padding(14.dp),
    ) {
        Text("Actions & Studio Tools", color = PvTheme.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))

        PrimaryTabRow(
            selectedTabIndex = vm.actionsTabIndex,
            containerColor = PvTheme.CardSurface,
            contentColor = PvTheme.BrandBlue,
        ) {
            listOf("Canvas", "Guides", "Share", "Prefs").forEachIndexed { idx, label ->
                Tab(
                    selected = vm.actionsTabIndex == idx,
                    onClick = { vm.actionsTabIndex = idx },
                    text = { Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
            when (vm.actionsTabIndex) {
                0 -> {
                    Text(
                        "${vm.currentArtworkTitle} — ${vm.canvasWidth} × ${vm.canvasHeight} px (${vm.canvasDpi} DPI)",
                        color = PvTheme.SecondaryText,
                        fontSize = 12.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onFitCanvas(); vm.activePanel = StudioPanel.NONE }, modifier = Modifier.weight(1f)) {
                            Text("Fit Screen", color = PvTheme.PrimaryText, fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = {
                            vm.canvasRotationDeg = (vm.canvasRotationDeg + 90f) % 360f
                        }, modifier = Modifier.weight(1f)) {
                            Text("Rotate 90°", color = PvTheme.PrimaryText, fontSize = 12.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            vm.guides = vm.guides.copy(flipHorizontal = !vm.guides.flipHorizontal)
                        }, modifier = Modifier.weight(1f)) {
                            Text("Flip H", color = PvTheme.PrimaryText, fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = {
                            vm.guides = vm.guides.copy(flipVertical = !vm.guides.flipVertical)
                        }, modifier = Modifier.weight(1f)) {
                            Text("Flip V", color = PvTheme.PrimaryText, fontSize = 12.sp)
                        }
                    }
                    OutlinedButton(onClick = { importDocLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Import Image / .ora / Brush / Swatch", color = PvTheme.AccentCyan, fontSize = 12.sp)
                    }
                }
                1 -> {
                    Text("Grid & Perspective Guides", color = PvTheme.SecondaryText, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GridGuideMode.entries.forEach { gm ->
                            FilterChip(
                                selected = vm.guides.gridMode == gm,
                                onClick = { vm.guides = vm.guides.copy(gridMode = gm) },
                                label = { Text(gm.label, fontSize = 11.sp) },
                            )
                        }
                    }
                    StudioSlider("Grid Spacing px", vm.guides.gridSpacingPx, 32f..320f) {
                        vm.guides = vm.guides.copy(gridSpacingPx = it)
                    }

                    Text("Symmetry Drawing", color = PvTheme.SecondaryText, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SymmetryMode.entries.forEach { sm ->
                            FilterChip(
                                selected = vm.guides.symmetryMode == sm,
                                onClick = { vm.guides = vm.guides.copy(symmetryMode = sm) },
                                label = { Text(sm.label, fontSize = 11.sp) },
                            )
                        }
                    }

                    SwitchRow("Straight-Edge Ruler", vm.guides.rulerVisible) {
                        vm.guides = vm.guides.copy(rulerVisible = it)
                    }
                    if (vm.guides.rulerVisible) {
                        StudioSlider("Ruler Angle °", vm.guides.rulerAngleDeg, -90f..90f) {
                            vm.guides = vm.guides.copy(rulerAngleDeg = it)
                        }
                    }
                    SwitchRow("Floating Reference Companion", vm.guides.showReferenceOverlay) {
                        vm.guides = vm.guides.copy(showReferenceOverlay = it)
                    }
                }
                2 -> {
                    Text("Export & Share Artwork", color = PvTheme.SecondaryText, fontSize = 12.sp)
                    ExportFormat.entries.forEach { fmt ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(PvTheme.CardSurface)
                                .clickable { vm.exportAndShareArtwork(context, fmt) }
                                .padding(10.dp),
                        ) {
                            Text(fmt.label, color = PvTheme.PrimaryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(fmt.description, color = PvTheme.SecondaryText, fontSize = 11.sp)
                        }
                    }
                }
                3 -> {
                    Button(
                        onClick = { vm.activePanel = StudioPanel.STABILIZATION },
                        colors = ButtonDefaults.buttonColors(containerColor = PvTheme.BrandBlue),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Stroke Stabilization Engine (9 Modes)", color = Color.White) }

                    Button(
                        onClick = { vm.activePanel = StudioPanel.STYLUS_DIAGNOSTICS },
                        colors = ButtonDefaults.buttonColors(containerColor = PvTheme.CardSurfaceAlt),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Stylus Hardware & Calibration", color = PvTheme.PrimaryText) }

                    Button(
                        onClick = { vm.openQuickMenu() },
                        colors = ButtonDefaults.buttonColors(containerColor = PvTheme.CardSurfaceAlt),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Open & Customize 6-Slot QuickMenu", color = PvTheme.PrimaryText) }

                    Button(
                        onClick = { vm.activePanel = StudioPanel.PLUGIN_MANAGER },
                        colors = ButtonDefaults.buttonColors(containerColor = PvTheme.CardSurfaceAlt),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Universal Plugin Manager (${vm.plugins.count { it.enabled }} active)", color = PvTheme.AccentCyan) }

                    HorizontalDivider(color = PvTheme.DividerLine)

                    SwitchRow("Dark Studio Interface", PvTheme.dark) { vm.toggleDarkMode(it) }
                    SwitchRow("Left-Handed Sidebar", !PvTheme.rightHandedLayout) { vm.toggleRightHanded(!it) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StabilizationStudioDialog(vm: StudioViewModel) {
    val cfg = vm.activeStabilization
    var newProfileName by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = { vm.activePanel = StudioPanel.NONE },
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Advanced Stroke Stabilization Engine", color = PvTheme.PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("9 selectable stabilization algorithms • zero-lag bypass", color = PvTheme.SecondaryText, fontSize = 11.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("On", color = PvTheme.PrimaryText, fontSize = 12.sp)
                        Switch(
                            checked = cfg.enabled,
                            onCheckedChange = { vm.updateStabilization(cfg.copy(enabled = it)) },
                        )
                        Button(
                            onClick = { vm.activePanel = StudioPanel.NONE },
                            colors = ButtonDefaults.buttonColors(containerColor = PvTheme.BrandBlue),
                        ) { Text("Done", color = Color.White) }
                    }
                }

                Spacer(Modifier.height(10.dp))

                val leftPane: @Composable (Modifier) -> Unit = { mod ->
                    Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Presets", color = PvTheme.SecondaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StabilizationPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = cfg.preset == preset,
                                    onClick = {
                                        vm.updateStabilization(StabilizationConfig.forPreset(preset, cfg.mode))
                                    },
                                    label = { Text(preset.displayName, fontSize = 11.sp) },
                                )
                            }
                        }

                        Text("Algorithm (9 Modes)", color = PvTheme.SecondaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        StabilizationMode.entries.forEach { mode ->
                            val active = cfg.mode == mode
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) PvTheme.BrandBlue.copy(alpha = 0.24f) else PvTheme.CardSurface)
                                    .border(1.dp, if (active) PvTheme.BrandBlue else PvTheme.PopoverEdge, RoundedCornerShape(10.dp))
                                    .clickable { vm.updateStabilization(cfg.copy(mode = mode, enabled = true)) }
                                    .padding(8.dp),
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(mode.displayName, color = PvTheme.PrimaryText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text(mode.latencyProfile, color = PvTheme.AccentCyan, fontSize = 10.sp)
                                }
                                Text(mode.summary, color = PvTheme.SecondaryText, fontSize = 11.sp)
                            }
                        }

                        HorizontalDivider(color = PvTheme.DividerLine)
                        Text("Custom Profiles", color = PvTheme.SecondaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newProfileName,
                                onValueChange = { newProfileName = it },
                                label = { Text("Profile Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            Button(onClick = {
                                vm.saveCustomStabilizationProfile(newProfileName)
                                newProfileName = ""
                            }) { Text("Save") }
                        }
                        vm.customStabilizationProfiles.forEach { prof ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(PvTheme.CardSurface)
                                    .clickable { vm.updateStabilization(prof.config) }
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("${prof.name} (${prof.config.mode.displayName})", color = PvTheme.PrimaryText, fontSize = 12.sp)
                                Text("Delete", color = PvTheme.DangerRed, fontSize = 11.sp, modifier = Modifier.clickable {
                                    vm.deleteCustomStabilizationProfile(prof.id)
                                })
                            }
                        }
                    }
                }

                val rightPane: @Composable (Modifier) -> Unit = { mod ->
                    fun patch(fn: (StabilizationConfig) -> StabilizationConfig) {
                        vm.updateStabilization(fn(cfg).copy(preset = StabilizationPreset.CUSTOM, enabled = true))
                    }
                    Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SwitchRow("Global Override (all brushes)", vm.globalStabilizerOverride) {
                            vm.globalStabilizerOverride = it
                        }
                        StudioSlider("1. Stabilization Amount", cfg.amount, 0f..1f) { v -> patch { it.copy(amount = v) } }
                        StudioSlider("2. Smoothing Strength", cfg.smoothingStrength, 0f..1f) { v -> patch { it.copy(smoothingStrength = v) } }
                        StudioSlider("3. Stroke Delay (String)", cfg.strokeDelay, 0f..1f) { v -> patch { it.copy(strokeDelay = v) } }
                        StudioSlider("4. Prediction Amount", cfg.predictionAmount, 0f..1f) { v -> patch { it.copy(predictionAmount = v) } }
                        StudioSlider("5. Input Sensitivity", cfg.inputSensitivity, 0.05f..1f) { v -> patch { it.copy(inputSensitivity = v) } }
                        StudioSlider("6. Minimum Distance (px)", cfg.minDistance, 0f..24f) { v -> patch { it.copy(minDistance = v) } }
                        StudioSlider("7. Speed Sensitivity", cfg.speedSensitivity, 0f..1f) { v -> patch { it.copy(speedSensitivity = v) } }
                        StudioSlider("8. Pressure Smoothing", cfg.pressureSmoothing, 0f..1f) { v -> patch { it.copy(pressureSmoothing = v) } }
                        StudioSlider("9. Tilt Smoothing", cfg.tiltSmoothing, 0f..1f) { v -> patch { it.copy(tiltSmoothing = v) } }
                        StudioSlider("10. Corner Preservation", cfg.cornerPreservation, 0f..1f) { v -> patch { it.copy(cornerPreservation = v) } }
                        StudioSlider("11. Curve Accuracy", cfg.curveAccuracy, 0f..1f) { v -> patch { it.copy(curveAccuracy = v) } }
                    }
                }

                if (isWide) {
                    Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        leftPane(Modifier.weight(1f).verticalScroll(rememberScrollState()))
                        rightPane(Modifier.weight(1f).verticalScroll(rememberScrollState()))
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        leftPane(Modifier.fillMaxWidth())
                        HorizontalDivider(color = PvTheme.DividerLine)
                        rightPane(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StylusDiagnosticsDialog(vm: StudioViewModel) {
    val hw = vm.stylusHardware
    val cal = vm.stylusCalibration
    val tel = vm.stylusTelemetry

    Dialog(
        onDismissRequest = { vm.activePanel = StudioPanel.NONE },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints {
            val isWide = maxWidth >= 660.dp
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.90f)
                    .heightIn(max = 650.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(PvTheme.PopoverFill)
                    .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(24.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Android Stylus & Calibration", color = PvTheme.PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("Digitizer: ${hw.deviceName}${if (hw.isSamsungSPenLikely) " (S Pen Ready)" else ""}", color = PvTheme.AccentCyan, fontSize = 11.sp)
                    }
                    Button(onClick = { vm.activePanel = StudioPanel.NONE }) { Text("Done") }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HwBadge("Stylus Present", hw.detectedStylusDevice)
                    HwBadge("Pressure", hw.supportsPressure)
                    HwBadge("Tilt", hw.supportsTilt)
                    HwBadge("Orientation", hw.supportsOrientation)
                    HwBadge("Hover", hw.supportsHoverDistance)
                    HwBadge("Barrel Buttons", hw.supportsStylusButtons)
                }

                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(PvTheme.CardSurface)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text("Rate: ${tel.sampledHz} Hz", color = PvTheme.PrimaryText, fontSize = 12.sp)
                    Text("Raw P: ${"%.2f".format(tel.rawPressure)}", color = PvTheme.SecondaryText, fontSize = 12.sp)
                    Text("Cal P: ${"%.2f".format(tel.calibratedPressure)}", color = PvTheme.AccentCyan, fontSize = 12.sp)
                    Text("Tilt: ${tel.tiltDeg.roundToInt()}°", color = PvTheme.SecondaryText, fontSize = 12.sp)
                    Text("Peak: ${"%.2f".format(tel.peakRawPressure)}", color = PvTheme.SuccessGreen, fontSize = 12.sp)
                }

                val switchesCol: @Composable (Modifier) -> Unit = { mod ->
                    Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SwitchRow("Stylus-Only Drawing Mode", cal.stylusOnlyDrawing) {
                            vm.updateStylusCalibration(cal.copy(stylusOnlyDrawing = it))
                        }
                        SwitchRow("Two-Finger Canvas Navigation", cal.fingerNavigationEnabled) {
                            vm.updateStylusCalibration(cal.copy(fingerNavigationEnabled = it))
                        }
                        SwitchRow("Strict Palm Rejection", cal.palmRejectionStrict) {
                            vm.updateStylusCalibration(cal.copy(palmRejectionStrict = it))
                        }
                        SwitchRow("2-Finger Tap Undo", cal.twoFingerTapUndoEnabled) {
                            vm.updateStylusCalibration(cal.copy(twoFingerTapUndoEnabled = it))
                        }
                        SwitchRow("3-Finger Tap Redo", cal.threeFingerTapRedoEnabled) {
                            vm.updateStylusCalibration(cal.copy(threeFingerTapRedoEnabled = it))
                        }
                        SwitchRow("Finger-Hold Eyedropper (Off = Palm Safe)", cal.fingerHoldEyedropperEnabled) {
                            vm.updateStylusCalibration(cal.copy(fingerHoldEyedropperEnabled = it))
                        }
                        SwitchRow("3-Finger Scrub Clear (Off = Palm Safe)", cal.threeFingerScrubClearEnabled) {
                            vm.updateStylusCalibration(cal.copy(threeFingerScrubClearEnabled = it))
                        }
                        SwitchRow("QuickShape Hold-to-Snap", cal.quickShapeEnabled) {
                            vm.updateStylusCalibration(cal.copy(quickShapeEnabled = it))
                        }
                        if (cal.quickShapeEnabled) {
                            StudioSlider("QuickShape Hold Delay ${cal.quickShapeHoldDelayMs}ms", cal.quickShapeHoldDelayMs.toFloat(), 240f..700f) {
                                vm.updateStylusCalibration(cal.copy(quickShapeHoldDelayMs = it.roundToInt()))
                            }
                        }
                        SwitchRow("Pressure Sensitivity", cal.pressureSensitivityEnabled) {
                            vm.updateStylusCalibration(cal.copy(pressureSensitivityEnabled = it))
                        }
                        SwitchRow("Tilt Sensitivity", cal.tiltSensitivityEnabled) {
                            vm.updateStylusCalibration(cal.copy(tiltSensitivityEnabled = it))
                        }
                        Text("Stylus Primary Barrel Button", color = PvTheme.SecondaryText, fontSize = 11.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StylusButtonAction.entries.forEach { act ->
                                FilterChip(
                                    selected = cal.primaryButtonAction == act,
                                    onClick = { vm.updateStylusCalibration(cal.copy(primaryButtonAction = act)) },
                                    label = { Text(act.label, fontSize = 10.sp) },
                                )
                            }
                        }
                        Text("Stylus Secondary Button", color = PvTheme.SecondaryText, fontSize = 11.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StylusButtonAction.entries.forEach { act ->
                                FilterChip(
                                    selected = cal.secondaryButtonAction == act,
                                    onClick = { vm.updateStylusCalibration(cal.copy(secondaryButtonAction = act)) },
                                    label = { Text(act.label, fontSize = 10.sp) },
                                )
                            }
                        }
                    }
                }

                val curveCol: @Composable (Modifier) -> Unit = { mod ->
                    Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(PvTheme.CardSurface),
                        ) {
                            val path = Path()
                            for (i in 0..40) {
                                val raw = i / 40f
                                val calY = cal.calibratePressure(raw, true)
                                val px = raw * size.width
                                val py = (1f - calY) * size.height
                                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            drawPath(path, PvTheme.BrandBlue, style = Stroke(3.dp.toPx()))
                        }
                        StudioSlider("Pressure Floor", cal.minPressureFloor, 0f..0.40f) {
                            vm.updateStylusCalibration(cal.copy(minPressureFloor = it))
                        }
                        StudioSlider("Pressure Ceiling", cal.maxPressureCeiling, 0.50f..1f) {
                            vm.updateStylusCalibration(cal.copy(maxPressureCeiling = it))
                        }
                        StudioSlider("Gain Multiplier", cal.pressureGain, 0.5f..2f) {
                            vm.updateStylusCalibration(cal.copy(pressureGain = it))
                        }
                        StudioSlider("Gamma Curve", cal.gamma, 0.4f..2.2f) {
                            vm.updateStylusCalibration(cal.copy(gamma = it))
                        }
                    }
                }

                if (isWide) {
                    Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        switchesCol(Modifier.weight(1f).verticalScroll(rememberScrollState()))
                        curveCol(Modifier.weight(1f).verticalScroll(rememberScrollState()))
                    }
                } else {
                    Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        curveCol(Modifier.fillMaxWidth())
                        switchesCol(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PluginManagerDialog(vm: StudioViewModel) {
    val context = LocalContext.current
    val pkgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFileFromUri(context, uri)
    }

    Dialog(
        onDismissRequest = { vm.activePanel = StudioPanel.NONE },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 660.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(PvTheme.PopoverFill)
                .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column {
                    Text(
                        "Plugin Manager (API v${PluginSandboxManager.CURRENT_PLUGIN_API})",
                        color = PvTheme.PrimaryText,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Sandboxed Kotlin & portable manifests • Desktop binaries blocked",
                        color = PvTheme.SecondaryText,
                        fontSize = 11.sp,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Restricted", color = PvTheme.PrimaryText, fontSize = 12.sp)
                    Switch(checked = vm.restrictedPluginMode, onCheckedChange = { vm.restrictedPluginMode = it })
                    OutlinedButton(onClick = { pkgLauncher.launch(arrayOf("*/*")) }) {
                        Text("Install Package", color = PvTheme.AccentCyan, fontSize = 12.sp)
                    }
                    Button(onClick = { vm.activePanel = StudioPanel.NONE }) { Text("Close") }
                }
            }

            OutlinedTextField(
                value = vm.pluginSearchQuery,
                onValueChange = { vm.pluginSearchQuery = it },
                label = { Text("Search plugins, filters, developers...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(
                        selected = vm.selectedPluginCategory == null,
                        onClick = { vm.selectedPluginCategory = null },
                        label = { Text("All (${vm.plugins.size})", fontSize = 11.sp) },
                    )
                }
                items(PluginCategory.entries) { cat ->
                    FilterChip(
                        selected = vm.selectedPluginCategory == cat,
                        onClick = { vm.selectedPluginCategory = cat },
                        label = { Text(cat.displayName, fontSize = 11.sp) },
                    )
                }
            }

            val filtered = PluginSandboxManager.filterPlugins(
                all = vm.plugins,
                category = vm.selectedPluginCategory,
                query = vm.pluginSearchQuery,
            )

            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { p ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(PvTheme.CardSurface)
                            .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(p.name, color = PvTheme.PrimaryText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("v${p.version}", color = PvTheme.AccentCyan, fontSize = 11.sp)
                                if (p.verifiedPublisher) {
                                    Text("✓ Verified", color = PvTheme.SuccessGreen, fontSize = 11.sp)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (p.installed && p.enabled) {
                                    Button(
                                        onClick = { vm.runPlugin(p) },
                                        colors = ButtonDefaults.buttonColors(containerColor = PvTheme.BrandBlue),
                                    ) { Text("Run", color = Color.White, fontSize = 12.sp) }
                                }
                                OutlinedButton(onClick = { vm.togglePluginInstalled(p.id) }) {
                                    Text(if (p.installed) "Uninstall" else "Install", color = PvTheme.PrimaryText, fontSize = 12.sp)
                                }
                                if (p.installed) {
                                    Switch(checked = p.enabled, onCheckedChange = { vm.togglePluginEnabled(p.id) })
                                }
                            }
                        }
                        Text(p.summary, color = PvTheme.SecondaryText, fontSize = 12.sp)
                        Text(
                            "Category: ${p.category.displayName} • Dev: ${p.developer} • Permissions: ${if (p.permissions.isEmpty()) "None" else p.permissions.joinToString { it.label }}",
                            color = PvTheme.MutedText,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HwBadge(label: String, supported: Boolean) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (supported) PvTheme.SuccessGreen.copy(alpha = 0.2f) else PvTheme.CardSurface)
            .border(1.dp, if (supported) PvTheme.SuccessGreen else PvTheme.PopoverEdge, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = "${if (supported) "✓" else "○"} $label",
            color = if (supported) PvTheme.SuccessGreen else PvTheme.SecondaryText,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = PvTheme.PrimaryText, fontSize = 13.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
