package io.github.artcraftandroid.provizadian.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.artcraftandroid.provizadian.R
import io.github.artcraftandroid.provizadian.canvas.ArtworkEntry
import io.github.artcraftandroid.provizadian.canvas.StudioViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GalleryScreen(vm: StudioViewModel) {
    val context = LocalContext.current
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) vm.importFileFromUri(context, uri)
    }

    var renameTarget by remember { mutableStateOf<ArtworkEntry?>(null) }
    var renameText by remember { mutableStateOf("") }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(PvTheme.GalleryBackground),
    ) {
        val compact = maxWidth < 680.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = if (compact) 16.dp else 28.dp, vertical = 16.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.provizadian_mark),
                        contentDescription = "Pro Vizadian Logo",
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    Column {
                        Text(
                            text = "Pro Vizadian",
                            fontSize = if (compact) 24.sp else 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = PvTheme.PrimaryText,
                        )
                        Text(
                            text = "${vm.stylusHardware.deviceName}  •  Max ${vm.adaptiveMaxCanvasPx}px",
                            fontSize = 12.sp,
                            color = PvTheme.SecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(PvTheme.TopBarSurface)
                        .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(24.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { vm.toggleDarkMode(!PvTheme.dark) }) {
                        Text(if (PvTheme.dark) "Light UI" else "Dark UI", color = PvTheme.PrimaryText, fontSize = 13.sp)
                    }
                    TextButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                        Text("Import", color = PvTheme.PrimaryText, fontSize = 13.sp)
                    }
                    Button(
                        onClick = { vm.showNewCanvasSheet = true },
                        colors = ButtonDefaults.buttonColors(containerColor = PvTheme.BrandBlue),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Icon(PvIcons.Plus, contentDescription = "New Canvas", modifier = Modifier.size(16.dp), tint = Color.White)
                        Spacer(Modifier.width(5.dp))
                        Text("New Canvas", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }

            (vm.isBusyMessage ?: vm.statusBanner)?.let { msg ->
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(PvTheme.CardSurface)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (vm.isBusyMessage != null) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PvTheme.BrandBlue)
                    }
                    Text(msg, color = PvTheme.AccentCyan, fontSize = 13.sp, modifier = Modifier.weight(1f))
                }
            }

            Spacer(Modifier.height(18.dp))

            if (vm.isGalleryLoading && vm.artworks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = PvTheme.BrandBlue)
                        Text("Preparing Pro Vizadian Studio...", color = PvTheme.SecondaryText, fontSize = 14.sp)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = if (compact) 180.dp else 240.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(vm.artworks, key = { it.id }) { entry ->
                        ArtworkCard(
                            entry = entry,
                            onOpen = { vm.openArtwork(entry) },
                            onDuplicate = { vm.duplicateArtwork(entry) },
                            onRename = {
                                renameTarget = entry
                                renameText = entry.title
                            },
                            onDelete = { vm.deleteArtwork(entry.id) },
                        )
                    }
                }
            }
        }
    }

    if (vm.showNewCanvasSheet) {
        NewCanvasDialog(
            vm = vm,
            onDismiss = { vm.showNewCanvasSheet = false },
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = PvTheme.PopoverFill,
            title = { Text("Rename Artwork", color = PvTheme.PrimaryText) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("Title") },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.renameArtwork(target.id, renameText)
                        renameTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PvTheme.BrandBlue),
                ) { Text("Save", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel", color = PvTheme.SecondaryText)
                }
            },
        )
    }
}

@Composable
private fun ArtworkCard(
    entry: ArtworkEntry,
    onOpen: () -> Unit,
    onDuplicate: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val thumb by produceState<ImageBitmap?>(initialValue = null, entry.thumbnailPath, entry.modifiedAtMs) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(entry.thumbnailPath)?.asImageBitmap() }.getOrNull()
        }
    }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(PvTheme.GalleryCard)
            .border(1.dp, PvTheme.PopoverEdge, RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .padding(12.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF101012)),
            contentAlignment = Alignment.Center,
        ) {
            val loaded = thumb
            if (loaded != null) {
                Image(
                    bitmap = loaded,
                    contentDescription = entry.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Text("Pro Vizadian", color = PvTheme.MutedText, fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PvTheme.PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${entry.width} × ${entry.height} px • ${entry.dpi} DPI",
                    fontSize = 12.sp,
                    color = PvTheme.SecondaryText,
                )
            }
            Box {
                TextButton(onClick = { menuExpanded = true }) {
                    Text("•••", color = PvTheme.SecondaryText, fontWeight = FontWeight.Bold)
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.background(PvTheme.PopoverFill),
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename", color = PvTheme.PrimaryText) },
                        onClick = { menuExpanded = false; onRename() },
                    )
                    DropdownMenuItem(
                        text = { Text("Duplicate", color = PvTheme.PrimaryText) },
                        onClick = { menuExpanded = false; onDuplicate() },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = PvTheme.DangerRed) },
                        onClick = { menuExpanded = false; onDelete() },
                    )
                }
            }
        }
    }
}

@Composable
private fun NewCanvasDialog(
    vm: StudioViewModel,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf("Untitled ${vm.artworks.size + 1}") }
    var widthStr by remember { mutableStateOf("2048") }
    var heightStr by remember { mutableStateOf("2048") }
    var dpiStr by remember { mutableStateOf("300") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PvTheme.PopoverFill,
        title = { Text("New Canvas", color = PvTheme.PrimaryText, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Artwork Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Tablet Presets (RAM ceiling: ${vm.adaptiveMaxCanvasPx}px)",
                    color = PvTheme.SecondaryText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                vm.canvasPresets.forEach { preset ->
                    OutlinedButton(
                        onClick = {
                            widthStr = preset.width.coerceAtMost(vm.adaptiveMaxCanvasPx).toString()
                            heightStr = preset.height.coerceAtMost(vm.adaptiveMaxCanvasPx).toString()
                            dpiStr = preset.dpi.toString()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("${preset.name} (${preset.width}×${preset.height})", color = PvTheme.PrimaryText, fontSize = 13.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = widthStr,
                        onValueChange = { widthStr = it.filter(Char::isDigit) },
                        label = { Text("Width px") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = heightStr,
                        onValueChange = { heightStr = it.filter(Char::isDigit) },
                        label = { Text("Height px") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = dpiStr,
                        onValueChange = { dpiStr = it.filter(Char::isDigit) },
                        label = { Text("DPI") },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val w = widthStr.toIntOrNull() ?: 2048
                    val h = heightStr.toIntOrNull() ?: 2048
                    val d = dpiStr.toIntOrNull() ?: 300
                    onDismiss()
                    vm.createNewCanvas(title, w, h, d)
                },
                colors = ButtonDefaults.buttonColors(containerColor = PvTheme.BrandBlue),
            ) { Text("Create", color = Color.White) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = PvTheme.SecondaryText) }
        },
    )
}
