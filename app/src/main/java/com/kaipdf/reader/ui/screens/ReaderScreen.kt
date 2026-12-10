package com.kaipdf.reader.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaipdf.reader.data.EditorTool
import com.kaipdf.reader.data.NormPoint
import com.kaipdf.reader.data.PdfAnnotation
import com.kaipdf.reader.data.ReadingMode
import com.kaipdf.reader.data.SignatureAnnotation
import com.kaipdf.reader.data.StrokeAnnotation
import com.kaipdf.reader.data.TextAnnotation
import com.kaipdf.reader.pdf.PdfRendererManager
import com.kaipdf.reader.ui.KaiUiState
import com.kaipdf.reader.ui.components.SignaturePadDialog
import com.kaipdf.reader.ui.theme.CoralBookmark
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val PenColors = listOf(
    0xFFDC2626L, // Red
    0xFF1D4ED8L, // Blue
    0xFF0F172AL, // Black
    0xFF15803DL, // Green
    0xFFD97706L, // Amber
    0xFF7C3AEDL  // Purple
)

private val HighlightColors = listOf(
    0xFFFACC15L, // Yellow
    0xFF4ADE80L, // Mint Green
    0xFF38BDF8L, // Sky Cyan
    0xFFFB7185L  // Rose Pink
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    state: KaiUiState,
    rendererManager: PdfRendererManager,
    onBack: () -> Unit,
    onPageChanged: (Int) -> Unit,
    onConsumeJumpEvent: () -> Unit,
    onRequestJumpToPage: (Int) -> Unit,
    onToggleBookmark: () -> Unit,
    onCycleReadingMode: () -> Unit,
    onToggleEditPanel: () -> Unit,
    onSelectTool: (EditorTool) -> Unit,
    onSelectColor: (Long) -> Unit,
    onSetStrokeWidth: (Float) -> Unit,
    onAddStroke: (Int, List<NormPoint>) -> Unit,
    onAddText: (Int, Float, Float, String, Float) -> Unit,
    onSaveSignature: (ByteArray) -> Unit,
    onAddSignature: (Int, Float, Float, ByteArray) -> Unit,
    onEraseAt: (Int, Float, Float) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSearch: (String) -> Unit,
    onOpenPageManager: () -> Unit,
    onExtractPages: (String) -> Unit,
    onSaveAs: () -> Unit,
    onShare: () -> Unit
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    var showChrome by remember { mutableStateOf(true) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var showSplitDialog by remember { mutableStateOf(false) }
    var showSignaturePad by remember { mutableStateOf(false) }
    var pendingTextTarget by remember { mutableStateOf<Triple<Int, Float, Float>?>(null) }
    var pendingSigTarget by remember { mutableStateOf<Triple<Int, Float, Float>?>(null) }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    // Track current visible page cleanly
    val firstVisiblePage by remember {
        derivedStateOf { listState.firstVisibleItemIndex }
    }
    LaunchedEffect(firstVisiblePage) {
        onPageChanged(firstVisiblePage)
    }

    // Handle programmatic page jump (resume last page, search match, bookmark, scrubber)
    LaunchedEffect(state.jumpToPageEvent) {
        val target = state.jumpToPageEvent
        if (target != null && target in 0 until state.pageCount) {
            listState.scrollToItem(target)
            onConsumeJumpEvent()
        }
    }

    // Reset zoom when switching into drawing tools so coordinates remain 1:1 intuitive
    LaunchedEffect(state.editorTool) {
        if (state.editorTool != EditorTool.NONE) {
            zoomScale = 1f
            panOffset = Offset.Zero
            showChrome = true
        }
    }

    val canvasBg = when (state.readingMode) {
        ReadingMode.NORMAL -> if (state.isDarkTheme) Color(0xFF141824) else Color(0xFFE2E8F0)
        ReadingMode.NIGHT -> Color(0xFF0A0C12)
        ReadingMode.SEPIA -> Color(0xFFE6DCC8)
    }

    val pageColorFilter = remember(state.readingMode) {
        when (state.readingMode) {
            ReadingMode.NORMAL -> null
            ReadingMode.NIGHT -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        -0.90f, 0f, 0f, 0f, 238f,
                        0f, -0.90f, 0f, 0f, 240f,
                        0f, 0f, -0.88f, 0f, 245f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            ReadingMode.SEPIA -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        0.96f, 0.04f, 0f, 0f, 0f,
                        0f, 0.91f, 0.03f, 0f, 0f,
                        0f, 0f, 0.78f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
    }

    val isDrawingActive = state.editorTool == EditorTool.PEN ||
        state.editorTool == EditorTool.HIGHLIGHTER ||
        state.editorTool == EditorTool.ERASER

    val screenWidthPx = with(LocalDensity.current) {
        LocalConfiguration.current.screenWidthDp.dp.toPx().roundToInt()
    }
    val renderWidthPx = (screenWidthPx * 1.45f).roundToInt().coerceIn(720, 1800)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
    ) {
        // Main Zoomable/Scrollable PDF Viewport
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(state.editorTool) {
                    if (state.editorTool != EditorTool.NONE) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pointerCount = event.changes.count { it.pressed }
                            if (pointerCount >= 2) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val nextScale = (zoomScale * zoomChange).coerceIn(1f, 3.5f)
                                zoomScale = nextScale
                                panOffset = if (nextScale > 1.02f) {
                                    val maxX = (size.width * (nextScale - 1f)) / 2f
                                    val maxY = (size.height * (nextScale - 1f)) / 2f
                                    Offset(
                                        x = (panOffset.x + panChange.x).coerceIn(-maxX, maxX),
                                        y = (panOffset.y + panChange.y).coerceIn(-maxY, maxY)
                                    )
                                } else {
                                    Offset.Zero
                                }
                                event.changes.forEach { it.consume() }
                            } else if (pointerCount == 1 && zoomScale > 1.05f) {
                                val panChange = event.calculatePan()
                                val maxX = (size.width * (zoomScale - 1f)) / 2f
                                panOffset = Offset(
                                    x = (panOffset.x + panChange.x).coerceIn(-maxX, maxX),
                                    y = panOffset.y
                                )
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(state.editorTool) {
                    if (state.editorTool != EditorTool.NONE) return@pointerInput
                    detectTapGestures(
                        onTap = { showChrome = !showChrome },
                        onDoubleTap = {
                            if (zoomScale > 1.15f) {
                                zoomScale = 1f
                                panOffset = Offset.Zero
                            } else {
                                zoomScale = 2.15f
                            }
                        }
                    )
                }
        ) {
            LazyColumn(
                state = listState,
                userScrollEnabled = !isDrawingActive,
                contentPadding = PaddingValues(
                    top = 88.dp,
                    bottom = if (state.isEditPanelOpen) 172.dp else 112.dp,
                    start = 10.dp,
                    end = 10.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    }
            ) {
                items(
                    count = state.pageCount,
                    key = { idx -> "${state.renderVersion}_$idx" }
                ) { pageIndex ->
                    val pageAnnotations = remember(state.annotations, pageIndex) {
                        state.annotations.filter { it.pageIndex == pageIndex }
                    }
                    val aspect = state.pageSizes.getOrNull(pageIndex)?.aspectRatio ?: 0.707f

                    PdfPageCanvasItem(
                        pageIndex = pageIndex,
                        aspectRatio = aspect,
                        renderVersion = state.renderVersion,
                        renderWidthPx = renderWidthPx,
                        rendererManager = rendererManager,
                        colorFilter = pageColorFilter,
                        editorTool = state.editorTool,
                        activeColorArgb = when (state.editorTool) {
                            EditorTool.HIGHLIGHTER -> state.highlightColorArgb
                            else -> state.penColorArgb
                        },
                        strokeWidthNorm = state.strokeWidthNorm,
                        annotations = pageAnnotations,
                        onAddStroke = { pts -> onAddStroke(pageIndex, pts) },
                        onTapForText = { nx, ny -> pendingTextTarget = Triple(pageIndex, nx, ny) },
                        onTapForSignature = { nx, ny ->
                            val saved = state.savedSignatureBytes
                            if (saved != null) {
                                onAddSignature(pageIndex, nx, ny, saved)
                            } else {
                                pendingSigTarget = Triple(pageIndex, nx, ny)
                                showSignaturePad = true
                            }
                        },
                        onEraseAt = { nx, ny -> onEraseAt(pageIndex, nx, ny) }
                    )
                }
            }
        }

        // Floating Reset Zoom Pill
        if (zoomScale > 1.08f) {
            Surface(
                onClick = {
                    zoomScale = 1f
                    panOffset = Offset.Zero
                },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 68.dp, end = 16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.ZoomOutMap, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${(zoomScale * 100).roundToInt()}% • Reset", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Top Bar
        AnimatedVisibility(
            visible = showChrome || state.isEditPanelOpen,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                tonalElevation = 4.dp,
                shadowElevation = 4.dp,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = (if (state.hasUnsavedChanges) "• " else "") + state.activeDisplayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Hal ${state.currentPage + 1} dari ${state.pageCount}  •  ${state.readingMode.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(onClick = { showSearchSheet = true }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Cari teks")
                    }

                    IconButton(onClick = onToggleBookmark) {
                        val isBookmarked = state.bookmarks.contains(state.currentPage)
                        Icon(
                            imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "Bookmark halaman",
                            tint = if (isBookmarked) CoralBookmark else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    IconButton(onClick = onSaveAs) {
                        Icon(
                            imageVector = Icons.Rounded.Save,
                            contentDescription = "Simpan PDF",
                            tint = if (state.hasUnsavedChanges) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Menu lainnya")
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Mode Baca: ${state.readingMode.label}") },
                                leadingIcon = { Icon(Icons.Rounded.Contrast, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onCycleReadingMode()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Kelola Halaman (Putar/Urut/Hapus)") },
                                leadingIcon = { Icon(Icons.Rounded.GridView, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenPageManager()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Pisah / Ekstrak Halaman") },
                                leadingIcon = { Icon(Icons.Rounded.ContentCut, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showSplitDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Daftar Bookmark (${state.bookmarks.size})") },
                                leadingIcon = { Icon(Icons.Rounded.Bookmarks, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showBookmarksSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Buat / Ubah Tanda Tangan") },
                                leadingIcon = { Icon(Icons.Rounded.Gesture, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    pendingSigTarget = null
                                    showSignaturePad = true
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Simpan Sebagai (Save As)...") },
                                leadingIcon = { Icon(Icons.Rounded.Save, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onSaveAs()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Bagikan PDF") },
                                leadingIcon = { Icon(Icons.Rounded.Share, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onShare()
                                }
                            )
                        }
                    }
                }
            }
        }

        // Bottom Bar (Reader Controls OR Editor Toolbar)
        AnimatedVisibility(
            visible = showChrome || state.isEditPanelOpen,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    if (state.isEditPanelOpen) {
                        EditorToolbarContent(
                            state = state,
                            onSelectTool = onSelectTool,
                            onSelectColor = onSelectColor,
                            onSetStrokeWidth = onSetStrokeWidth,
                            onUndo = onUndo,
                            onRedo = onRedo,
                            onOpenSignaturePad = {
                                pendingSigTarget = null
                                showSignaturePad = true
                            },
                            onCloseEditor = onToggleEditPanel
                        )
                    } else {
                        ReaderBottomBarContent(
                            currentPage = state.currentPage,
                            pageCount = state.pageCount,
                            onScrubToPage = { idx ->
                                coroutineScope.launch { listState.scrollToItem(idx) }
                            },
                            onOpenJumpDialog = { showJumpDialog = true },
                            onOpenPageManager = onOpenPageManager,
                            onOpenEditor = onToggleEditPanel
                        )
                    }
                }
            }
        }
    }

    // Text Annotation Input Dialog
    pendingTextTarget?.let { (pageIdx, nx, ny) ->
        var textInput by remember { mutableStateOf("") }
        var sizeRatio by remember { mutableFloatStateOf(0.028f) }

        AlertDialog(
            onDismissRequest = { pendingTextTarget = null },
            title = { Text("Tambah Teks di Halaman ${pageIdx + 1}", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { textInput = it },
                        label = { Text("Isi teks / catatan") },
                        placeholder = { Text("Ketik catatan di sini...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Ukuran huruf", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = sizeRatio,
                        onValueChange = { sizeRatio = it },
                        valueRange = 0.018f..0.055f
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = textInput.isNotBlank(),
                    onClick = {
                        onAddText(pageIdx, nx, ny, textInput, sizeRatio)
                        pendingTextTarget = null
                    }
                ) {
                    Text("Tambahkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingTextTarget = null }) {
                    Text("Batal")
                }
            }
        )
    }

    // Signature Pad Dialog
    if (showSignaturePad) {
        SignaturePadDialog(
            onDismiss = {
                showSignaturePad = false
                pendingSigTarget = null
            },
            onSaveSignature = { pngBytes ->
                onSaveSignature(pngBytes)
                pendingSigTarget?.let { (pageIdx, nx, ny) ->
                    onAddSignature(pageIdx, nx, ny, pngBytes)
                }
                showSignaturePad = false
                pendingSigTarget = null
            }
        )
    }

    // Jump to Page Dialog
    if (showJumpDialog) {
        var pageInput by remember { mutableStateOf("${state.currentPage + 1}") }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text("Lompat ke Halaman") },
            text = {
                OutlinedTextField(
                    value = pageInput,
                    onValueChange = { pageInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Nomor halaman (1 - ${state.pageCount})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val num = pageInput.toIntOrNull()
                        if (num != null && num in 1..state.pageCount) {
                            onRequestJumpToPage(num - 1)
                        }
                        showJumpDialog = false
                    }
                ) { Text("Buka") }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) { Text("Batal") }
            }
        )
    }

    // Split / Extract Pages Dialog
    if (showSplitDialog) {
        var rangeText by remember { mutableStateOf("1-${minOf(3, state.pageCount)}") }
        AlertDialog(
            onDismissRequest = { showSplitDialog = false },
            title = { Text("Pisah / Ekstrak Halaman") },
            text = {
                Column {
                    Text(
                        text = "Masukkan nomor atau rentang halaman yang ingin diekstrak menjadi file PDF baru (total ${state.pageCount} halaman).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = rangeText,
                        onValueChange = { rangeText = it },
                        label = { Text("Contoh: 1-3, 5, 8") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = rangeText.isNotBlank(),
                    onClick = {
                        showSplitDialog = false
                        onExtractPages(rangeText)
                    }
                ) { Text("Ekstrak") }
            },
            dismissButton = {
                TextButton(onClick = { showSplitDialog = false }) { Text("Batal") }
            }
        )
    }

    // Search Bottom Sheet
    if (showSearchSheet) {
        var query by remember { mutableStateOf(state.searchQuery) }
        ModalBottomSheet(onDismissRequest = { showSearchSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding()
            ) {
                Text("Cari Teks di PDF", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Kata kunci...") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { onSearch(query) }) {
                        Text("Cari")
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (state.isSearching) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 16.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Memindai halaman...")
                    }
                } else if (state.searchResults.isEmpty() && state.searchQuery.isNotBlank()) {
                    Text(
                        text = "Tidak ditemukan hasil untuk \"${state.searchQuery}\".",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                    ) {
                        items(state.searchResults) { match ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showSearchSheet = false
                                        onRequestJumpToPage(match.pageIndex)
                                    }
                                    .padding(vertical = 10.dp)
                            ) {
                                Text(
                                    text = "Halaman ${match.pageIndex + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "...${match.snippet}...",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Bookmarks Sheet
    if (showBookmarksSheet) {
        ModalBottomSheet(onDismissRequest = { showBookmarksSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding()
            ) {
                Text("Halaman Ditandai (Bookmark)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                if (state.bookmarks.isEmpty()) {
                    Text(
                        text = "Belum ada bookmark. Ketuk ikon pita di pojok kanan atas untuk menandai halaman.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    val sorted = state.bookmarks.sorted()
                    sorted.forEach { pg ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showBookmarksSheet = false
                                    onRequestJumpToPage(pg)
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = CoralBookmark)
                            Spacer(Modifier.width(12.dp))
                            Text("Halaman ${pg + 1}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        }
                        HorizontalDivider()
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ReaderBottomBarContent(
    currentPage: Int,
    pageCount: Int,
    onScrubToPage: (Int) -> Unit,
    onOpenJumpDialog: () -> Unit,
    onOpenPageManager: () -> Unit,
    onOpenEditor: () -> Unit
) {
    if (pageCount > 1) {
        Slider(
            value = currentPage.toFloat(),
            onValueChange = { onScrubToPage(it.roundToInt().coerceIn(0, pageCount - 1)) },
            valueRange = 0f..(pageCount - 1).toFloat(),
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        OutlinedButton(
            onClick = onOpenJumpDialog,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Hal ${currentPage + 1} / $pageCount",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onOpenPageManager,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Halaman")
            }

            Button(
                onClick = onOpenEditor,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Edit PDF", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun EditorToolbarContent(
    state: KaiUiState,
    onSelectTool: (EditorTool) -> Unit,
    onSelectColor: (Long) -> Unit,
    onSetStrokeWidth: (Float) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenSignaturePad: () -> Unit,
    onCloseEditor: () -> Unit
) {
    // Hint text
    val hint = when (state.editorTool) {
        EditorTool.NONE -> "Mode Gulir: geser untuk pindah halaman"
        EditorTool.PEN -> "Coret langsung di halaman PDF"
        EditorTool.HIGHLIGHTER -> "Sapukan stabilo di atas teks"
        EditorTool.TEXT -> "Ketuk posisi di halaman untuk menambah teks"
        EditorTool.SIGNATURE -> if (state.savedSignatureBytes != null) {
            "Ketuk halaman untuk menempel tanda tangan"
        } else {
            "Ketuk halaman atau tombol Buat TTD untuk menggambar tanda tangan"
        }
        EditorTool.ERASER -> "Ketuk atau usap coretan/teks untuk menghapus"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = hint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Row {
            IconButton(
                onClick = onUndo,
                enabled = state.annotations.isNotEmpty(),
                modifier = Modifier.size(34.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", modifier = Modifier.size(20.dp))
            }
            IconButton(
                onClick = onRedo,
                enabled = state.redoStack.isNotEmpty(),
                modifier = Modifier.size(34.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo", modifier = Modifier.size(20.dp))
            }
            IconButton(
                onClick = onCloseEditor,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Tutup Editor", modifier = Modifier.size(20.dp))
            }
        }
    }

    Spacer(Modifier.height(6.dp))

    // Tool chips
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ToolChip("Gulir", Icons.Rounded.PanTool, state.editorTool == EditorTool.NONE) {
            onSelectTool(EditorTool.NONE)
        }
        ToolChip("Pena", Icons.Rounded.Draw, state.editorTool == EditorTool.PEN) {
            onSelectTool(EditorTool.PEN)
        }
        ToolChip("Stabilo", Icons.Rounded.Brush, state.editorTool == EditorTool.HIGHLIGHTER) {
            onSelectTool(EditorTool.HIGHLIGHTER)
        }
        ToolChip("Teks", Icons.Rounded.TextFields, state.editorTool == EditorTool.TEXT) {
            onSelectTool(EditorTool.TEXT)
        }
        ToolChip("TTD", Icons.Rounded.Gesture, state.editorTool == EditorTool.SIGNATURE) {
            onSelectTool(EditorTool.SIGNATURE)
        }
        ToolChip("Hapus", Icons.Rounded.AutoFixHigh, state.editorTool == EditorTool.ERASER) {
            onSelectTool(EditorTool.ERASER)
        }
    }

    // Contextual color / width / signature bar
    if (state.editorTool == EditorTool.PEN || state.editorTool == EditorTool.HIGHLIGHTER || state.editorTool == EditorTool.TEXT) {
        Spacer(Modifier.height(8.dp))
        val palette = if (state.editorTool == EditorTool.HIGHLIGHTER) HighlightColors else PenColors
        val activeColor = when (state.editorTool) {
            EditorTool.HIGHLIGHTER -> state.highlightColorArgb
            EditorTool.TEXT -> state.textColorArgb
            else -> state.penColorArgb
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                palette.forEach { argb ->
                    val selected = argb == activeColor
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                                shape = CircleShape
                            )
                            .clickable { onSelectColor(argb) }
                    )
                }
            }

            if (state.editorTool == EditorTool.PEN) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(0.003f to 8.dp, 0.0055f to 12.dp, 0.010f to 16.dp).forEach { (w, dotSize) ->
                        val isSelected = kotlin.math.abs(state.strokeWidthNorm - w) < 0.001f
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent
                                )
                                .clickable { onSetStrokeWidth(w) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(dotSize)
                                    .clip(CircleShape)
                                    .background(Color(state.penColorArgb))
                            )
                        }
                    }
                }
            }
        }
    } else if (state.editorTool == EditorTool.SIGNATURE) {
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            OutlinedButton(
                onClick = onOpenSignaturePad,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Rounded.Gesture, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (state.savedSignatureBytes != null) "Gambar Ulang TTD" else "Buat Tanda Tangan")
            }
        }
    }
}

@Composable
private fun ToolChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) }
    )
}

@Composable
private fun PdfPageCanvasItem(
    pageIndex: Int,
    aspectRatio: Float,
    renderVersion: Int,
    renderWidthPx: Int,
    rendererManager: PdfRendererManager,
    colorFilter: ColorFilter?,
    editorTool: EditorTool,
    activeColorArgb: Long,
    strokeWidthNorm: Float,
    annotations: List<PdfAnnotation>,
    onAddStroke: (List<NormPoint>) -> Unit,
    onTapForText: (Float, Float) -> Unit,
    onTapForSignature: (Float, Float) -> Unit,
    onEraseAt: (Float, Float) -> Unit
) {
    var bitmap by remember(pageIndex, renderVersion) { mutableStateOf<Bitmap?>(null) }
    var boxSize by remember { mutableStateOf(IntSize(1, 1)) }
    var activeStrokePoints by remember { mutableStateOf<List<NormPoint>>(emptyList()) }

    LaunchedEffect(pageIndex, renderVersion, renderWidthPx) {
        bitmap = rendererManager.renderPage(pageIndex, renderWidthPx)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio.coerceIn(0.45f, 2.2f))
            .shadow(4.dp, RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White)
            .onSizeChanged { boxSize = it }
            .pointerInput(editorTool, boxSize) {
                when (editorTool) {
                    EditorTool.PEN, EditorTool.HIGHLIGHTER -> {
                        detectDragGestures(
                            onDragStart = { pos ->
                                val w = boxSize.width.coerceAtLeast(1).toFloat()
                                val h = boxSize.height.coerceAtLeast(1).toFloat()
                                activeStrokePoints = listOf(
                                    NormPoint((pos.x / w).coerceIn(0f, 1f), (pos.y / h).coerceIn(0f, 1f))
                                )
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val w = boxSize.width.coerceAtLeast(1).toFloat()
                                val h = boxSize.height.coerceAtLeast(1).toFloat()
                                val pt = NormPoint(
                                    (change.position.x / w).coerceIn(0f, 1f),
                                    (change.position.y / h).coerceIn(0f, 1f)
                                )
                                activeStrokePoints = activeStrokePoints + pt
                            },
                            onDragEnd = {
                                if (activeStrokePoints.size >= 2) {
                                    onAddStroke(activeStrokePoints)
                                }
                                activeStrokePoints = emptyList()
                            },
                            onDragCancel = {
                                activeStrokePoints = emptyList()
                            }
                        )
                    }
                    EditorTool.ERASER -> {
                        detectDragGestures(
                            onDragStart = { pos ->
                                val w = boxSize.width.coerceAtLeast(1).toFloat()
                                val h = boxSize.height.coerceAtLeast(1).toFloat()
                                onEraseAt(pos.x / w, pos.y / h)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val w = boxSize.width.coerceAtLeast(1).toFloat()
                                val h = boxSize.height.coerceAtLeast(1).toFloat()
                                onEraseAt(change.position.x / w, change.position.y / h)
                            }
                        )
                    }
                    EditorTool.TEXT, EditorTool.SIGNATURE -> {
                        detectTapGestures { pos ->
                            val w = boxSize.width.coerceAtLeast(1).toFloat()
                            val h = boxSize.height.coerceAtLeast(1).toFloat()
                            val nx = (pos.x / w).coerceIn(0f, 1f)
                            val ny = (pos.y / h).coerceIn(0f, 1f)
                            if (editorTool == EditorTool.TEXT) {
                                onTapForText(nx, ny)
                            } else {
                                onTapForSignature(nx, ny)
                            }
                        }
                    }
                    EditorTool.NONE -> Unit
                }
            }
    ) {
        val pageBmp = bitmap
        if (pageBmp != null) {
            Image(
                bitmap = pageBmp.asImageBitmap(),
                contentDescription = "Halaman ${pageIndex + 1}",
                contentScale = ContentScale.FillBounds,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier
                    .size(28.dp)
                    .align(Alignment.Center),
                strokeWidth = 2.5.dp
            )
        }

        // Vector strokes & highlighter overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            annotations.filterIsInstance<StrokeAnnotation>().forEach { stroke ->
                if (stroke.points.size < 2) return@forEach
                val path = Path().apply {
                    moveTo(stroke.points.first().x * size.width, stroke.points.first().y * size.height)
                    for (i in 1 until stroke.points.size) {
                        lineTo(stroke.points[i].x * size.width, stroke.points[i].y * size.height)
                    }
                }
                drawPath(
                    path = path,
                    color = Color(stroke.colorArgb).copy(alpha = if (stroke.isHighlight) 0.36f else 1f),
                    style = Stroke(
                        width = (stroke.strokeWidthNorm * size.width).coerceAtLeast(2f),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // Live drawing stroke preview
            if (activeStrokePoints.size >= 2) {
                val isHighlight = editorTool == EditorTool.HIGHLIGHTER
                val path = Path().apply {
                    moveTo(activeStrokePoints.first().x * size.width, activeStrokePoints.first().y * size.height)
                    for (i in 1 until activeStrokePoints.size) {
                        lineTo(activeStrokePoints[i].x * size.width, activeStrokePoints[i].y * size.height)
                    }
                }
                val widthNorm = if (isHighlight) (strokeWidthNorm * 3.8f).coerceAtLeast(0.024f) else strokeWidthNorm
                drawPath(
                    path = path,
                    color = Color(activeColorArgb).copy(alpha = if (isHighlight) 0.36f else 1f),
                    style = Stroke(
                        width = (widthNorm * size.width).coerceAtLeast(2f),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }

        // Text annotations overlay
        val density = LocalDensity.current
        annotations.filterIsInstance<TextAnnotation>().forEach { textAnn ->
            val xPx = (textAnn.xNorm * boxSize.width).roundToInt()
            val yPx = (textAnn.yNorm * boxSize.height).roundToInt()
            val fontSizeSp = with(density) { (textAnn.fontSizeRatio * boxSize.width).toSp() }
            Text(
                text = textAnn.text,
                color = Color(textAnn.colorArgb),
                fontWeight = FontWeight.Bold,
                fontSize = if (fontSizeSp.value > 6f) fontSizeSp else 12.sp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = with(density) { xPx.toDp() }, top = with(density) { yPx.toDp() })
            )
        }

        // Signature PNG annotations overlay
        annotations.filterIsInstance<SignatureAnnotation>().forEach { sigAnn ->
            val sigBmp = remember(sigAnn.id) {
                BitmapFactory.decodeByteArray(sigAnn.pngBytes, 0, sigAnn.pngBytes.size)
            }
            if (sigBmp != null) {
                val xDp = with(density) { (sigAnn.xNorm * boxSize.width).toDp() }
                val yDp = with(density) { (sigAnn.yNorm * boxSize.height).toDp() }
                val wDp = with(density) { (sigAnn.widthNorm * boxSize.width).toDp() }
                val hDp = with(density) { (sigAnn.heightNorm * boxSize.height).toDp() }
                Image(
                    bitmap = sigBmp.asImageBitmap(),
                    contentDescription = "Tanda tangan",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = xDp, top = yDp)
                        .size(width = wDp, height = hDp)
                )
            }
        }

        // Subtle Page Number Badge
        Surface(
            color = Color.Black.copy(alpha = 0.45f),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
        ) {
            Text(
                text = "${pageIndex + 1}",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}
