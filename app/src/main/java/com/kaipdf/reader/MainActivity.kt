package com.kaipdf.reader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.kaipdf.reader.ui.AppScreen
import com.kaipdf.reader.ui.KaiPdfViewModel
import com.kaipdf.reader.ui.components.UpdateAvailableDialog
import com.kaipdf.reader.ui.screens.HomeScreen
import com.kaipdf.reader.ui.screens.PageManagerScreen
import com.kaipdf.reader.ui.screens.ReaderScreen
import com.kaipdf.reader.ui.theme.KaiPdfTheme
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity() {

    private val viewModel: KaiPdfViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )

        handleIncomingIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsState()
            val snackbarHostState = remember { SnackbarHostState() }
            var pendingPageImagePath by remember { mutableStateOf<String?>(null) }

            // Automatic silent update check against GitHub Releases on app launch
            LaunchedEffect(Unit) {
                viewModel.checkForAppUpdate(manual = false)
            }

            LaunchedEffect(state.snackbarMessage) {
                val msg = state.snackbarMessage
                if (msg != null) {
                    snackbarHostState.showSnackbar(msg)
                    viewModel.clearSnackbar()
                }
            }

            // Pick a single PDF to open
            val openPdfLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                uri?.let { viewModel.openPdfFromUri(it) }
            }

            // Pick multiple PDFs to merge
            val mergePdfLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments()
            ) { uris: List<Uri> ->
                if (uris.isNotEmpty()) {
                    viewModel.mergePdfUris(uris)
                }
            }

            // Pick multiple images to convert to PDF
            val imagesToPdfLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.GetMultipleContents()
            ) { uris: List<Uri> ->
                if (uris.isNotEmpty()) {
                    viewModel.convertImagesToPdf(uris)
                }
            }

            // Pick a single image to insert into Page Manager
            val insertPageImageLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.GetContent()
            ) { uri: Uri? ->
                if (uri != null) {
                    try {
                        val tmp = File(cacheDir, "insert_img_${System.currentTimeMillis()}.png")
                        contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(tmp).use { output -> input.copyTo(output) }
                        }
                        pendingPageImagePath = tmp.absolutePath
                    } catch (_: Exception) {
                    }
                }
            }

            // Save As PDF launcher
            val saveAsLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/pdf")
            ) { uri: Uri? ->
                uri?.let { viewModel.saveDocumentToUri(it) }
            }

            KaiPdfTheme(darkTheme = state.isDarkTheme) {
                Scaffold(
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
                ) { _ ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (state.screen) {
                            AppScreen.HOME -> {
                                HomeScreen(
                                    recents = state.recents,
                                    isDarkTheme = state.isDarkTheme,
                                    isCheckingUpdate = state.isCheckingUpdate,
                                    onCheckUpdate = { viewModel.checkForAppUpdate(manual = true) },
                                    onToggleTheme = { viewModel.toggleDarkTheme() },
                                    onOpenPdfPicker = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                                    onMergePdfPicker = { mergePdfLauncher.launch(arrayOf("application/pdf")) },
                                    onImagesToPdfPicker = { imagesToPdfLauncher.launch("image/*") },
                                    onCreateBlankPdf = { viewModel.createBlankPdf() },
                                    onOpenRecent = { viewModel.openRecentDocument(it) },
                                    onRemoveRecent = { viewModel.removeRecent(it) }
                                )
                            }

                            AppScreen.READER -> {
                                BackHandler {
                                    viewModel.closeDocumentToHome()
                                }
                                ReaderScreen(
                                    state = state,
                                    rendererManager = viewModel.rendererManager,
                                    onBack = { viewModel.closeDocumentToHome() },
                                    onPageChanged = { viewModel.onPageChanged(it) },
                                    onConsumeJumpEvent = { viewModel.consumeJumpEvent() },
                                    onRequestJumpToPage = { viewModel.requestJumpToPage(it) },
                                    onToggleBookmark = { viewModel.toggleBookmarkCurrentPage() },
                                    onCycleReadingMode = { viewModel.cycleReadingMode() },
                                    onToggleEditPanel = { viewModel.toggleEditPanel() },
                                    onSelectTool = { viewModel.selectEditorTool(it) },
                                    onSelectColor = { viewModel.selectColor(it) },
                                    onSetStrokeWidth = { viewModel.setStrokeWidthNorm(it) },
                                    onAddStroke = { p, pts -> viewModel.addStroke(p, pts) },
                                    onAddText = { p, x, y, txt, sz -> viewModel.addTextAnnotation(p, x, y, txt, sz) },
                                    onSaveSignature = { viewModel.saveReusableSignature(it) },
                                    onAddSignature = { p, x, y, png -> viewModel.addSignatureAnnotation(p, x, y, png) },
                                    onEraseAt = { p, x, y -> viewModel.eraseAt(p, x, y) },
                                    onUndo = { viewModel.undoAnnotation() },
                                    onRedo = { viewModel.redoAnnotation() },
                                    onSearch = { viewModel.searchText(it) },
                                    onOpenPageManager = { viewModel.openPageManager() },
                                    onExtractPages = { viewModel.extractPagesFromActive(it) },
                                    onSaveAs = {
                                        val suggested = state.activeDisplayName
                                            .removeSuffix(".pdf")
                                            .ifBlank { "Kai_Dokumen" } + "_edited.pdf"
                                        saveAsLauncher.launch(suggested)
                                    },
                                    onShare = {
                                        viewModel.prepareShareFile { shareFile ->
                                            val contentUri = FileProvider.getUriForFile(
                                                this@MainActivity,
                                                "${packageName}.fileprovider",
                                                shareFile
                                            )
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "application/pdf"
                                                putExtra(Intent.EXTRA_STREAM, contentUri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            startActivity(Intent.createChooser(shareIntent, "Bagikan PDF"))
                                        }
                                    }
                                )
                            }

                            AppScreen.PAGE_MANAGER -> {
                                BackHandler {
                                    viewModel.closePageManager()
                                }
                                PageManagerScreen(
                                    pageCount = state.pageCount,
                                    renderVersion = state.renderVersion,
                                    rendererManager = viewModel.rendererManager,
                                    pendingImagePath = pendingPageImagePath,
                                    onConsumePendingImage = { pendingPageImagePath = null },
                                    onRequestAddImage = { insertPageImageLauncher.launch("image/*") },
                                    onBack = { viewModel.closePageManager() },
                                    onApply = { items -> viewModel.applyPageManagerChanges(items) }
                                )
                            }
                        }

                        // Busy Loading Overlay
                        if (state.isBusy) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    tonalElevation = 8.dp
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp)
                                    ) {
                                        CircularProgressIndicator()
                                        Spacer(Modifier.height(14.dp))
                                        Text(
                                            text = state.busyMessage.ifBlank { "Memproses..." },
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }
                        }

                        // GitHub Releases Auto-Update Dialog
                        state.availableUpdate?.let { updateInfo ->
                            UpdateAvailableDialog(
                                info = updateInfo,
                                isDownloading = state.isDownloadingUpdate,
                                downloadedBytes = state.updateDownloadedBytes,
                                totalBytes = state.updateTotalBytes,
                                downloadedApk = state.downloadedUpdateApk,
                                needsInstallPermission = state.updateNeedsInstallPermission,
                                errorMessage = state.updateErrorMessage,
                                onDownloadAndInstall = { viewModel.downloadAndInstallUpdate() },
                                onInstallReadyApk = { viewModel.installDownloadedUpdateApk() },
                                onOpenPermissionSettings = { viewModel.openInstallPermissionSettings() },
                                onOpenInBrowser = {
                                    startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(updateInfo.releasePageUrl))
                                    )
                                },
                                onDismiss = { viewModel.dismissUpdateDialog() }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri = intent.data
            if (uri != null) {
                viewModel.openPdfFromUri(uri, tryPersistPermission = false)
            }
        }
    }
}
