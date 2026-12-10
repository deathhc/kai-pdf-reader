package com.kaipdf.reader.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kaipdf.reader.BuildConfig
import com.kaipdf.reader.data.EditorTool
import com.kaipdf.reader.data.ManagedPageItem
import com.kaipdf.reader.data.NormPoint
import com.kaipdf.reader.data.PdfAnnotation
import com.kaipdf.reader.data.ReadingMode
import com.kaipdf.reader.data.RecentDocument
import com.kaipdf.reader.data.RecentFilesStore
import com.kaipdf.reader.data.SearchMatch
import com.kaipdf.reader.data.SignatureAnnotation
import com.kaipdf.reader.data.StrokeAnnotation
import com.kaipdf.reader.data.TextAnnotation
import com.kaipdf.reader.pdf.PageSizeInfo
import com.kaipdf.reader.pdf.PdfEditorEngine
import com.kaipdf.reader.pdf.PdfRendererManager
import com.kaipdf.reader.update.AppUpdater
import com.kaipdf.reader.update.ReleaseUpdateInfo
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot

enum class AppScreen {
    HOME,
    READER,
    PAGE_MANAGER
}

data class KaiUiState(
    val screen: AppScreen = AppScreen.HOME,
    val isDarkTheme: Boolean = false,
    val recents: List<RecentDocument> = emptyList(),

    // Active PDF state
    val activeUriString: String? = null,
    val activeDisplayName: String = "",
    val workingFile: File? = null,
    val renderVersion: Int = 0,
    val pageCount: Int = 0,
    val pageSizes: List<PageSizeInfo> = emptyList(),
    val currentPage: Int = 0,
    val jumpToPageEvent: Int? = null,
    val bookmarks: Set<Int> = emptySet(),
    val readingMode: ReadingMode = ReadingMode.NORMAL,

    // Editor state
    val isEditPanelOpen: Boolean = false,
    val editorTool: EditorTool = EditorTool.NONE,
    val penColorArgb: Long = 0xFFDC2626L, // Red default for clear visibility
    val highlightColorArgb: Long = 0xFFFACC15L, // Yellow highlighter
    val textColorArgb: Long = 0xFF1E1B4BL, // Deep Indigo
    val strokeWidthNorm: Float = 0.0055f,
    val annotations: List<PdfAnnotation> = emptyList(),
    val redoStack: List<PdfAnnotation> = emptyList(),
    val hasUnsavedChanges: Boolean = false,
    val savedSignatureBytes: ByteArray? = null,

    // Search
    val searchQuery: String = "",
    val searchResults: List<SearchMatch> = emptyList(),
    val isSearching: Boolean = false,

    // Auto-Update (GitHub Releases)
    val isCheckingUpdate: Boolean = false,
    val availableUpdate: ReleaseUpdateInfo? = null,
    val isDownloadingUpdate: Boolean = false,
    val updateDownloadedBytes: Long = 0L,
    val updateTotalBytes: Long = 0L,
    val downloadedUpdateApk: File? = null,
    val updateNeedsInstallPermission: Boolean = false,
    val updateErrorMessage: String? = null,

    // Feedback
    val isBusy: Boolean = false,
    val busyMessage: String = "",
    val snackbarMessage: String? = null
)

class KaiPdfViewModel(application: Application) : AndroidViewModel(application) {

    private val store = RecentFilesStore(application)
    val rendererManager = PdfRendererManager()

    private val _uiState = MutableStateFlow(
        KaiUiState(
            isDarkTheme = store.isDarkTheme() ?: false,
            recents = store.loadRecents(),
            savedSignatureBytes = store.loadSavedSignature()
        )
    )
    val uiState: StateFlow<KaiUiState> = _uiState.asStateFlow()

    private val workDir: File
        get() = File(getApplication<Application>().cacheDir, "kai_work").apply { mkdirs() }

    fun toggleDarkTheme() {
        val next = !_uiState.value.isDarkTheme
        store.setDarkTheme(next)
        _uiState.update { it.copy(isDarkTheme = next) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun consumeJumpEvent() {
        _uiState.update { it.copy(jumpToPageEvent = null) }
    }

    fun checkForAppUpdate(manual: Boolean = false) {
        if (_uiState.value.isCheckingUpdate || _uiState.value.isDownloadingUpdate) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdate = true, updateErrorMessage = null) }
            try {
                val update = AppUpdater.checkForUpdate()
                if (update != null) {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = update,
                            downloadedUpdateApk = null,
                            updateNeedsInstallPermission = false,
                            updateErrorMessage = null
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            snackbarMessage = if (manual) {
                                "Kai PDF Reader sudah versi terbaru (v${BuildConfig.VERSION_NAME})"
                            } else {
                                it.snackbarMessage
                            }
                        )
                    }
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isCheckingUpdate = false,
                        snackbarMessage = if (manual) {
                            "Gagal memeriksa pembaruan. Periksa koneksi internet Anda."
                        } else {
                            it.snackbarMessage
                        }
                    )
                }
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val info = _uiState.value.availableUpdate ?: return
        if (_uiState.value.isDownloadingUpdate) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloadingUpdate = true,
                    updateDownloadedBytes = 0L,
                    updateTotalBytes = info.apkSizeBytes,
                    updateErrorMessage = null,
                    updateNeedsInstallPermission = false
                )
            }
            try {
                val app = getApplication<Application>()
                val apkFile = AppUpdater.downloadApk(app, info) { dl, total ->
                    _uiState.update {
                        it.copy(
                            updateDownloadedBytes = dl,
                            updateTotalBytes = total
                        )
                    }
                }
                val canInstall = AppUpdater.canRequestPackageInstalls(app)
                _uiState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        downloadedUpdateApk = apkFile,
                        updateNeedsInstallPermission = !canInstall
                    )
                }
                if (canInstall) {
                    AppUpdater.launchApkInstaller(app, apkFile)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        updateErrorMessage = "Gagal mengunduh APK: ${e.localizedMessage ?: "Coba lewat Browser"}"
                    )
                }
            }
        }
    }

    fun installDownloadedUpdateApk() {
        val apkFile = _uiState.value.downloadedUpdateApk ?: return
        val app = getApplication<Application>()
        if (!AppUpdater.canRequestPackageInstalls(app)) {
            _uiState.update { it.copy(updateNeedsInstallPermission = true) }
            AppUpdater.openUnknownSourcesSettings(app)
            return
        }
        _uiState.update { it.copy(updateNeedsInstallPermission = false) }
        AppUpdater.launchApkInstaller(app, apkFile)
    }

    fun openInstallPermissionSettings() {
        AppUpdater.openUnknownSourcesSettings(getApplication())
    }

    fun dismissUpdateDialog() {
        if (_uiState.value.isDownloadingUpdate) return
        _uiState.update {
            it.copy(
                availableUpdate = null,
                updateErrorMessage = null,
                updateNeedsInstallPermission = false
            )
        }
    }

    fun openPdfFromUri(uri: Uri, tryPersistPermission: Boolean = true) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Membuka dokumen PDF...") }
            try {
                val app = getApplication<Application>()
                if (tryPersistPermission) {
                    try {
                        app.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (_: Exception) {
                        // Some providers (e.g., WhatsApp / Downloads) don't grant persistable permission
                    }
                }

                val name = PdfEditorEngine.getFileName(app, uri)
                val size = PdfEditorEngine.getFileSize(app, uri)
                val safeName = "work_${System.currentTimeMillis()}.pdf"
                val workFile = File(workDir, safeName)
                PdfEditorEngine.copyUriToTempFile(app, uri, workFile)

                // Also keep a local copy inside internal docs so recents reopen reliably even if URI expires
                val storedCopy = File(store.getDocumentsDir(), "doc_${uri.toString().hashCode()}.pdf")
                withContext(Dispatchers.IO) {
                    workFile.copyTo(storedCopy, overwrite = true)
                }

                val count = rendererManager.openFile(workFile)
                val existing = store.loadRecents().firstOrNull { it.uriString == uri.toString() }
                val startPage = (existing?.lastPage ?: 0).coerceIn(0, (count - 1).coerceAtLeast(0))
                val savedBookmarks = existing?.bookmarks?.filter { it in 0 until count }?.toSet() ?: emptySet()

                val recentDoc = RecentDocument(
                    uriString = uri.toString(),
                    displayName = name,
                    pageCount = count,
                    lastPage = startPage,
                    fileSizeBytes = if (size > 0) size else workFile.length(),
                    lastOpenedMillis = System.currentTimeMillis(),
                    bookmarks = savedBookmarks.toList(),
                    localPath = storedCopy.absolutePath
                )
                store.upsertRecent(recentDoc)

                _uiState.update {
                    it.copy(
                        screen = AppScreen.READER,
                        recents = store.loadRecents(),
                        activeUriString = uri.toString(),
                        activeDisplayName = name,
                        workingFile = workFile,
                        renderVersion = it.renderVersion + 1,
                        pageCount = count,
                        pageSizes = rendererManager.pageSizes,
                        currentPage = startPage,
                        jumpToPageEvent = if (startPage > 0) startPage else null,
                        bookmarks = savedBookmarks,
                        isEditPanelOpen = false,
                        editorTool = EditorTool.NONE,
                        annotations = emptyList(),
                        redoStack = emptyList(),
                        hasUnsavedChanges = false,
                        searchQuery = "",
                        searchResults = emptyList(),
                        isBusy = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        snackbarMessage = "Gagal membuka PDF: ${e.localizedMessage ?: "Format tidak didukung"}"
                    )
                }
            }
        }
    }

    fun openRecentDocument(doc: RecentDocument) {
        val localFile = doc.localPath?.let { File(it) }
        if (localFile != null && localFile.exists()) {
            openLocalPdfFile(
                sourceFile = localFile,
                displayName = doc.displayName,
                existingUriString = doc.uriString,
                startPage = doc.lastPage,
                bookmarks = doc.bookmarks.toSet()
            )
        } else {
            openPdfFromUri(Uri.parse(doc.uriString), tryPersistPermission = false)
        }
    }

    fun openLocalPdfFile(
        sourceFile: File,
        displayName: String,
        existingUriString: String? = null,
        startPage: Int = 0,
        bookmarks: Set<Int> = emptySet(),
        markUnsaved: Boolean = false
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Memuat dokumen...") }
            try {
                val workFile = File(workDir, "work_${System.currentTimeMillis()}.pdf")
                withContext(Dispatchers.IO) {
                    sourceFile.copyTo(workFile, overwrite = true)
                }
                val count = rendererManager.openFile(workFile)
                val uriKey = existingUriString ?: "local://${sourceFile.name}"
                val clampedStart = startPage.coerceIn(0, (count - 1).coerceAtLeast(0))

                store.upsertRecent(
                    RecentDocument(
                        uriString = uriKey,
                        displayName = displayName,
                        pageCount = count,
                        lastPage = clampedStart,
                        fileSizeBytes = sourceFile.length(),
                        lastOpenedMillis = System.currentTimeMillis(),
                        bookmarks = bookmarks.toList(),
                        localPath = sourceFile.absolutePath
                    )
                )

                _uiState.update {
                    it.copy(
                        screen = AppScreen.READER,
                        recents = store.loadRecents(),
                        activeUriString = uriKey,
                        activeDisplayName = displayName,
                        workingFile = workFile,
                        renderVersion = it.renderVersion + 1,
                        pageCount = count,
                        pageSizes = rendererManager.pageSizes,
                        currentPage = clampedStart,
                        jumpToPageEvent = if (clampedStart > 0) clampedStart else null,
                        bookmarks = bookmarks,
                        isEditPanelOpen = false,
                        editorTool = EditorTool.NONE,
                        annotations = emptyList(),
                        redoStack = emptyList(),
                        hasUnsavedChanges = markUnsaved,
                        searchQuery = "",
                        searchResults = emptyList(),
                        isBusy = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        snackbarMessage = "Gagal memuat dokumen: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    fun createBlankPdf() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Membuat catatan PDF kosong...") }
            try {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
                val name = "Catatan_Kai_$stamp.pdf"
                val outFile = File(store.getDocumentsDir(), name)
                withContext(Dispatchers.IO) {
                    PDDocument().use { doc ->
                        doc.addPage(PDPage(PDRectangle.A4))
                        doc.save(outFile)
                    }
                }
                openLocalPdfFile(outFile, name, markUnsaved = true)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, snackbarMessage = "Gagal membuat PDF: ${e.localizedMessage}")
                }
            }
        }
    }

    fun mergePdfUris(uris: List<Uri>) {
        if (uris.size < 2) {
            _uiState.update { it.copy(snackbarMessage = "Pilih minimal 2 file PDF untuk digabungkan.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Menggabungkan ${uris.size} file PDF...") }
            try {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
                val name = "Gabungan_$stamp.pdf"
                val outFile = File(store.getDocumentsDir(), name)
                PdfEditorEngine.mergePdfs(getApplication(), uris, outFile)
                openLocalPdfFile(outFile, name, markUnsaved = true)
                _uiState.update { it.copy(snackbarMessage = "Berhasil menggabungkan ${uris.size} PDF!") }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, snackbarMessage = "Gagal menggabungkan PDF: ${e.localizedMessage}")
                }
            }
        }
    }

    fun convertImagesToPdf(imageUris: List<Uri>) {
        if (imageUris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Mengonversi ${imageUris.size} gambar ke PDF...") }
            try {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
                val name = "Gambar_Ke_PDF_$stamp.pdf"
                val outFile = File(store.getDocumentsDir(), name)
                PdfEditorEngine.imagesToPdf(getApplication(), imageUris, outFile)
                openLocalPdfFile(outFile, name, markUnsaved = true)
                _uiState.update { it.copy(snackbarMessage = "Berhasil membuat PDF dari ${imageUris.size} gambar!") }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, snackbarMessage = "Gagal konversi gambar: ${e.localizedMessage}")
                }
            }
        }
    }

    fun extractPagesFromActive(rangeExpr: String) {
        val currentWork = _uiState.value.workingFile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Mengekstrak halaman $rangeExpr...") }
            try {
                val baseWork = if (_uiState.value.annotations.isNotEmpty()) {
                    PdfEditorEngine.flattenAnnotations(currentWork, currentWork, _uiState.value.annotations)
                } else {
                    currentWork
                }
                val baseName = _uiState.value.activeDisplayName.removeSuffix(".pdf")
                val stamp = SimpleDateFormat("HHmmss", Locale.getDefault()).format(Date())
                val newName = "${baseName}_ekstrak_$stamp.pdf"
                val outFile = File(store.getDocumentsDir(), newName)
                PdfEditorEngine.extractPages(baseWork, rangeExpr, outFile)
                openLocalPdfFile(outFile, newName, markUnsaved = true)
                _uiState.update { it.copy(snackbarMessage = "Halaman ($rangeExpr) berhasil diekstrak!") }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, snackbarMessage = e.localizedMessage ?: "Format halaman tidak valid.")
                }
            }
        }
    }

    fun removeRecent(uriString: String) {
        store.removeRecent(uriString)
        _uiState.update { it.copy(recents = store.loadRecents()) }
    }

    fun closeDocumentToHome() {
        val state = _uiState.value
        state.activeUriString?.let { uriKey ->
            store.updateProgress(uriKey, state.currentPage, state.bookmarks.toList(), state.pageCount)
        }
        viewModelScope.launch {
            rendererManager.close()
            _uiState.update {
                it.copy(
                    screen = AppScreen.HOME,
                    recents = store.loadRecents(),
                    activeUriString = null,
                    workingFile = null,
                    pageCount = 0,
                    pageSizes = emptyList(),
                    annotations = emptyList(),
                    redoStack = emptyList(),
                    isEditPanelOpen = false,
                    editorTool = EditorTool.NONE,
                    hasUnsavedChanges = false
                )
            }
        }
    }

    fun onPageChanged(pageIndex: Int) {
        val state = _uiState.value
        if (pageIndex == state.currentPage || pageIndex !in 0 until state.pageCount) return
        _uiState.update { it.copy(currentPage = pageIndex) }
        state.activeUriString?.let { uriKey ->
            store.updateProgress(uriKey, pageIndex, state.bookmarks.toList(), state.pageCount)
        }
    }

    fun requestJumpToPage(pageIndex: Int) {
        val clamped = pageIndex.coerceIn(0, (_uiState.value.pageCount - 1).coerceAtLeast(0))
        _uiState.update { it.copy(currentPage = clamped, jumpToPageEvent = clamped) }
    }

    fun toggleBookmarkCurrentPage() {
        val state = _uiState.value
        val page = state.currentPage
        val updated = state.bookmarks.toMutableSet()
        val added = if (updated.contains(page)) {
            updated.remove(page)
            false
        } else {
            updated.add(page)
            true
        }
        state.activeUriString?.let { uriKey ->
            store.updateProgress(uriKey, page, updated.toList(), state.pageCount)
        }
        _uiState.update {
            it.copy(
                bookmarks = updated,
                snackbarMessage = if (added) "Halaman ${page + 1} ditandai (Bookmark)" else "Bookmark halaman ${page + 1} dihapus"
            )
        }
    }

    fun cycleReadingMode() {
        val modes = ReadingMode.entries
        val next = modes[(_uiState.value.readingMode.ordinal + 1) % modes.size]
        _uiState.update {
            it.copy(
                readingMode = next,
                snackbarMessage = "Mode baca: ${next.label}"
            )
        }
    }

    fun toggleEditPanel() {
        _uiState.update { state ->
            val opening = !state.isEditPanelOpen
            state.copy(
                isEditPanelOpen = opening,
                editorTool = if (opening) {
                    if (state.editorTool == EditorTool.NONE) EditorTool.PEN else state.editorTool
                } else {
                    EditorTool.NONE
                }
            )
        }
    }

    fun selectEditorTool(tool: EditorTool) {
        _uiState.update { it.copy(editorTool = tool) }
    }

    fun selectColor(colorArgb: Long) {
        _uiState.update { state ->
            when (state.editorTool) {
                EditorTool.HIGHLIGHTER -> state.copy(highlightColorArgb = colorArgb)
                EditorTool.TEXT -> state.copy(textColorArgb = colorArgb)
                else -> state.copy(penColorArgb = colorArgb)
            }
        }
    }

    fun setStrokeWidthNorm(widthNorm: Float) {
        _uiState.update { it.copy(strokeWidthNorm = widthNorm) }
    }

    fun addStroke(pageIndex: Int, points: List<NormPoint>) {
        if (points.size < 2) return
        val state = _uiState.value
        val isHighlight = state.editorTool == EditorTool.HIGHLIGHTER
        val stroke = StrokeAnnotation(
            pageIndex = pageIndex,
            points = points,
            colorArgb = if (isHighlight) state.highlightColorArgb else state.penColorArgb,
            strokeWidthNorm = if (isHighlight) (state.strokeWidthNorm * 3.8f).coerceAtLeast(0.024f) else state.strokeWidthNorm,
            isHighlight = isHighlight
        )
        _uiState.update {
            it.copy(
                annotations = it.annotations + stroke,
                redoStack = emptyList(),
                hasUnsavedChanges = true
            )
        }
    }

    fun addTextAnnotation(pageIndex: Int, xNorm: Float, yNorm: Float, text: String, fontSizeRatio: Float) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val ann = TextAnnotation(
            pageIndex = pageIndex,
            xNorm = xNorm.coerceIn(0.02f, 0.90f),
            yNorm = yNorm.coerceIn(0.03f, 0.95f),
            text = clean,
            colorArgb = _uiState.value.textColorArgb,
            fontSizeRatio = fontSizeRatio
        )
        _uiState.update {
            it.copy(
                annotations = it.annotations + ann,
                redoStack = emptyList(),
                hasUnsavedChanges = true
            )
        }
    }

    fun saveReusableSignature(pngBytes: ByteArray) {
        store.saveSignature(pngBytes)
        _uiState.update { it.copy(savedSignatureBytes = pngBytes) }
    }

    fun addSignatureAnnotation(pageIndex: Int, xNorm: Float, yNorm: Float, pngBytes: ByteArray) {
        val widthNorm = 0.30f
        val heightNorm = 0.11f
        val ann = SignatureAnnotation(
            pageIndex = pageIndex,
            xNorm = (xNorm - widthNorm / 2f).coerceIn(0.02f, 1f - widthNorm - 0.02f),
            yNorm = (yNorm - heightNorm / 2f).coerceIn(0.02f, 1f - heightNorm - 0.02f),
            widthNorm = widthNorm,
            heightNorm = heightNorm,
            pngBytes = pngBytes
        )
        _uiState.update {
            it.copy(
                annotations = it.annotations + ann,
                redoStack = emptyList(),
                hasUnsavedChanges = true
            )
        }
    }

    fun eraseAt(pageIndex: Int, xNorm: Float, yNorm: Float) {
        val threshold = 0.045f
        val current = _uiState.value.annotations
        val target = current.lastOrNull { ann ->
            if (ann.pageIndex != pageIndex) return@lastOrNull false
            when (ann) {
                is StrokeAnnotation -> ann.points.any { hypot(it.x - xNorm, it.y - yNorm) < threshold }
                is TextAnnotation -> xNorm in (ann.xNorm - 0.04f)..(ann.xNorm + 0.30f) &&
                    yNorm in (ann.yNorm - 0.04f)..(ann.yNorm + 0.08f)
                is SignatureAnnotation -> xNorm in ann.xNorm..(ann.xNorm + ann.widthNorm) &&
                    yNorm in ann.yNorm..(ann.yNorm + ann.heightNorm)
            }
        } ?: return

        _uiState.update {
            it.copy(
                annotations = it.annotations.filterNot { a -> a.id == target.id },
                redoStack = it.redoStack + target,
                hasUnsavedChanges = true
            )
        }
    }

    fun undoAnnotation() {
        val list = _uiState.value.annotations
        if (list.isEmpty()) return
        val removed = list.last()
        _uiState.update {
            it.copy(
                annotations = list.dropLast(1),
                redoStack = it.redoStack + removed
            )
        }
    }

    fun redoAnnotation() {
        val stack = _uiState.value.redoStack
        if (stack.isEmpty()) return
        val restored = stack.last()
        _uiState.update {
            it.copy(
                annotations = it.annotations + restored,
                redoStack = stack.dropLast(1),
                hasUnsavedChanges = true
            )
        }
    }

    fun searchText(query: String) {
        val file = _uiState.value.workingFile ?: return
        _uiState.update { it.copy(searchQuery = query, isSearching = true) }
        viewModelScope.launch {
            try {
                val matches = PdfEditorEngine.searchText(file, query)
                _uiState.update { it.copy(searchResults = matches, isSearching = false) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        snackbarMessage = "Pencarian gagal: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    fun openPageManager() {
        val file = _uiState.value.workingFile ?: return
        viewModelScope.launch {
            if (_uiState.value.annotations.isNotEmpty()) {
                _uiState.update { it.copy(isBusy = true, busyMessage = "Menerapkan anotasi...") }
                try {
                    PdfEditorEngine.flattenAnnotations(file, file, _uiState.value.annotations)
                    val count = rendererManager.openFile(file)
                    _uiState.update {
                        it.copy(
                            annotations = emptyList(),
                            redoStack = emptyList(),
                            pageCount = count,
                            pageSizes = rendererManager.pageSizes,
                            renderVersion = it.renderVersion + 1,
                            hasUnsavedChanges = true,
                            isBusy = false,
                            screen = AppScreen.PAGE_MANAGER
                        )
                    }
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(isBusy = false, snackbarMessage = "Gagal memproses anotasi: ${e.localizedMessage}")
                    }
                }
            } else {
                _uiState.update { it.copy(screen = AppScreen.PAGE_MANAGER) }
            }
        }
    }

    fun closePageManager() {
        _uiState.update { it.copy(screen = AppScreen.READER) }
    }

    fun applyPageManagerChanges(items: List<ManagedPageItem>) {
        val file = _uiState.value.workingFile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Menyusun ulang halaman PDF...") }
            try {
                PdfEditorEngine.applyPageEdits(file, file, items)
                val count = rendererManager.openFile(file)
                _uiState.update {
                    it.copy(
                        screen = AppScreen.READER,
                        pageCount = count,
                        pageSizes = rendererManager.pageSizes,
                        currentPage = it.currentPage.coerceIn(0, (count - 1).coerceAtLeast(0)),
                        renderVersion = it.renderVersion + 1,
                        hasUnsavedChanges = true,
                        isBusy = false,
                        snackbarMessage = "Perubahan halaman diterapkan ($count halaman)"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, snackbarMessage = "Gagal mengubah halaman: ${e.localizedMessage}")
                }
            }
        }
    }

    fun saveDocumentToUri(targetUri: Uri) {
        val file = _uiState.value.workingFile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Menyimpan PDF...") }
            try {
                if (_uiState.value.annotations.isNotEmpty()) {
                    PdfEditorEngine.flattenAnnotations(file, file, _uiState.value.annotations)
                }
                PdfEditorEngine.copyFileToUri(getApplication(), file, targetUri)
                val count = rendererManager.openFile(file)
                val newName = PdfEditorEngine.getFileName(getApplication(), targetUri)

                // Update internal backup too
                val storedCopy = File(store.getDocumentsDir(), "doc_${targetUri.toString().hashCode()}.pdf")
                withContext(Dispatchers.IO) { file.copyTo(storedCopy, overwrite = true) }
                store.upsertRecent(
                    RecentDocument(
                        uriString = targetUri.toString(),
                        displayName = newName,
                        pageCount = count,
                        lastPage = _uiState.value.currentPage,
                        fileSizeBytes = file.length(),
                        lastOpenedMillis = System.currentTimeMillis(),
                        bookmarks = _uiState.value.bookmarks.toList(),
                        localPath = storedCopy.absolutePath
                    )
                )

                _uiState.update {
                    it.copy(
                        activeUriString = targetUri.toString(),
                        activeDisplayName = newName,
                        recents = store.loadRecents(),
                        annotations = emptyList(),
                        redoStack = emptyList(),
                        pageCount = count,
                        pageSizes = rendererManager.pageSizes,
                        renderVersion = it.renderVersion + 1,
                        hasUnsavedChanges = false,
                        isBusy = false,
                        snackbarMessage = "PDF berhasil disimpan: $newName"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, snackbarMessage = "Gagal menyimpan PDF: ${e.localizedMessage}")
                }
            }
        }
    }

    fun prepareShareFile(onReady: (File) -> Unit) {
        val file = _uiState.value.workingFile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Menyiapkan file untuk dibagikan...") }
            try {
                val safeName = _uiState.value.activeDisplayName
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    .let { if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf" }
                val shareOut = File(getApplication<Application>().cacheDir, safeName)
                PdfEditorEngine.flattenAnnotations(file, shareOut, _uiState.value.annotations)
                _uiState.update { it.copy(isBusy = false) }
                onReady(shareOut)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, snackbarMessage = "Gagal menyiapkan file: ${e.localizedMessage}")
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        viewModelScope.launch { rendererManager.close() }
    }
}
