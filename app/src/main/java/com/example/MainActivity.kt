package com.example

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ExportMode
import com.example.data.MediaType
import com.example.data.SourceOrigin
import com.example.data.VaultStorageManager
import com.example.security.BiometricAuthHelper
import com.example.security.UnlockMethod
import com.example.ui.ActiveViewer
import com.example.ui.VaultEvent
import com.example.ui.VaultTab
import com.example.ui.VaultViewModel
import com.example.ui.components.ConfirmImportDialog
import com.example.ui.components.ImportSourceSheet
import com.example.ui.components.OperationProgressDialog
import com.example.ui.components.PatternVerificationDialog
import com.example.ui.components.PinVerificationDialog
import com.example.ui.screens.FoldersScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LockScreen
import com.example.ui.screens.MediaGridScreen
import com.example.ui.screens.PhotoViewerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.theme.PrivateVaultTheme
import kotlinx.coroutines.flow.collectLatest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : FragmentActivity() {

    private val viewModel: VaultViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyScreenshotProtection(viewModel.securityState.value.screenshotProtectionEnabled)
        viewModel.handleIncomingShareIntent(intent)

        setContent {
            val securityState by viewModel.securityState.collectAsStateWithLifecycle()
            LaunchedEffect(securityState.screenshotProtectionEnabled) {
                applyScreenshotProtection(securityState.screenshotProtectionEnabled)
            }

            PrivateVaultTheme(
                darkTheme = securityState.darkModeEnabled,
                accentPalette = securityState.accentPalette
            ) {
                PrivateVaultRoot(
                    activity = this,
                    viewModel = viewModel
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleIncomingShareIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            viewModel.onAppBackgrounded()
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
    }

    private fun applyScreenshotProtection(enabled: Boolean) {
        if (enabled) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

@Composable
private fun PrivateVaultRoot(
    activity: FragmentActivity,
    viewModel: VaultViewModel
) {
    val securityState by viewModel.securityState.collectAsStateWithLifecycle()
    val isUnlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
    val isSettingUpVault by viewModel.isSettingUpVault.collectAsStateWithLifecycle()
    val isUnlocking by viewModel.isUnlocking.collectAsStateWithLifecycle()
    val setupError by viewModel.setupError.collectAsStateWithLifecycle()
    val lockoutRemainingSec by viewModel.lockoutRemainingSec.collectAsStateWithLifecycle()
    val biometricCaps by viewModel.biometricCaps.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val currentFolderId by viewModel.currentFolderId.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val favoritesOnly by viewModel.favoritesOnly.collectAsStateWithLifecycle()
    val activeViewer by viewModel.activeViewer.collectAsStateWithLifecycle()
    val pendingImport by viewModel.pendingImport.collectAsStateWithLifecycle()
    val operationProgress by viewModel.operationProgress.collectAsStateWithLifecycle()
    val auditReport by viewModel.auditReport.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val trashedFolders by viewModel.trashedFolders.collectAsStateWithLifecycle()
    val mediaItems by viewModel.mediaItems.collectAsStateWithLifecycle()
    val trashedMedia by viewModel.trashedMedia.collectAsStateWithLifecycle()
    val securityLogs by viewModel.securityLogs.collectAsStateWithLifecycle()
    val stats by viewModel.dashboardStats.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showImportSheet by remember { mutableStateOf(false) }
    var pendingDeleteOriginals by remember { mutableStateOf<Pair<List<Uri>, Int>?>(null) }
    var exportSummaryDialog by remember { mutableStateOf<com.example.data.ExportSummary?>(null) }
    var backupSummaryDialog by remember { mutableStateOf<com.example.data.BackupSummary?>(null) }
    var restoreSummaryDialog by remember { mutableStateOf<com.example.data.RestoreSummary?>(null) }
    var pinAuthRequest by remember { mutableStateOf<VaultEvent.RequestAuthForAction?>(null) }

    var pendingFolderExport by remember { mutableStateOf<Pair<String?, ExportMode>?>(null) }
    var pendingBackupPassword by remember { mutableStateOf<String?>(null) }
    var pendingRestorePassword by remember { mutableStateOf<String?>(null) }
    var lastImportOrigin by remember { mutableStateOf(SourceOrigin.GALLERY) }

    // Official Zero-Permission Android Photo Picker (Gallery & Google Photos cloud provider)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.prepareImport(uris, lastImportOrigin)
        }
    }

    // SAF Document picker for un-recompressed originals / Google Photos DocumentsUI provider
    val openDocumentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.prepareImport(uris, lastImportOrigin)
        }
    }

    // SAF OpenDocumentTree for folder hierarchy export
    val exportFolderTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val pending = pendingFolderExport
        pendingFolderExport = null
        if (treeUri != null && pending != null) {
            viewModel.executeExportFolderTree(pending.first, treeUri, pending.second)
        }
    }

    // SAF CreateDocument for encrypted local backup (.pvaultbak)
    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val pw = pendingBackupPassword
        pendingBackupPassword = null
        if (uri != null && !pw.isNullOrBlank()) {
            viewModel.createBackup(uri, pw)
        }
    }

    // SAF OpenDocument for restoring local encrypted backup
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val pw = pendingRestorePassword
        pendingRestorePassword = null
        if (uri != null && !pw.isNullOrBlank()) {
            viewModel.restoreBackup(uri, pw)
        }
    }

    // Official MediaStore.createDeleteRequest (API 30+) for deleting originals ONLY with explicit user consent
    val deleteOriginalsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.emitMessage("Originales eliminados de la galería pública")
        } else {
            viewModel.emitMessage("Los originales se conservaron en la galería")
        }
    }

    fun launchBiometric(
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onFallbackToPin: (() -> Unit)? = null
    ) {
        if (!securityState.biometricEnabled || !biometricCaps.isAvailable) {
            onFallbackToPin?.invoke()
            return
        }
        viewModel.suppressNextAutoLock()
        BiometricAuthHelper.promptAuthenticate(
            activity = activity,
            title = title,
            subtitle = subtitle,
            negativeButtonText = activity.getString(R.string.biometric_use_pin),
            preferFaceWeak = securityState.faceRecognitionPreferred,
            onSuccess = onSuccess,
            onError = { _, cancelled ->
                if (!cancelled) onFallbackToPin?.invoke()
            }
        )
    }

    LaunchedEffect(Unit) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is VaultEvent.Message -> snackbarHostState.showSnackbar(event.text)
                is VaultEvent.PromptDeleteOriginals -> pendingDeleteOriginals = event.uris to event.importedCount
                is VaultEvent.LaunchShareIntent -> {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = event.mimeType
                        putExtra(Intent.EXTRA_STREAM, event.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    viewModel.suppressNextAutoLock()
                    activity.startActivity(Intent.createChooser(shareIntent, "Compartir archivo"))
                }
                is VaultEvent.ShowExportSummary -> exportSummaryDialog = event.summary
                is VaultEvent.ShowBackupSummary -> backupSummaryDialog = event.summary
                is VaultEvent.ShowRestoreSummary -> restoreSummaryDialog = event.summary
                is VaultEvent.RequestAuthForAction -> {
                    if (securityState.biometricEnabled && biometricCaps.isAvailable) {
                        launchBiometric(
                            title = event.title,
                            subtitle = event.subtitle,
                            onSuccess = event.onVerified,
                            onFallbackToPin = { pinAuthRequest = event }
                        )
                    } else {
                        pinAuthRequest = event
                    }
                }
                VaultEvent.RequestBiometricUnlock -> {
                    launchBiometric(
                        title = activity.getString(R.string.biometric_prompt_title),
                        subtitle = activity.getString(R.string.biometric_prompt_subtitle),
                        onSuccess = { viewModel.onBiometricUnlockSucceeded() }
                    )
                }
            }
        }
    }

    if (!isUnlocked) {
        LockScreen(
            securityState = securityState,
            biometricCaps = biometricCaps,
            lockoutRemainingSec = lockoutRemainingSec,
            isSettingUp = isSettingUpVault,
            isUnlocking = isUnlocking,
            setupError = setupError,
            onClearSetupError = { viewModel.clearSetupError() },
            onSetupComplete = { pin, pattern, method, backupPw, enableBio ->
                viewModel.setupInitialVault(pin, pattern, method, backupPw, enableBio)
            },
            onAttemptPinUnlock = { pin, cb -> viewModel.attemptPinUnlockAsync(pin, cb) },
            onAttemptPatternUnlock = { nodes, cb -> viewModel.attemptPatternUnlockAsync(nodes, cb) },
            onAttemptBackupPasswordUnlock = { pw, cb -> viewModel.attemptBackupPasswordUnlockAsync(pw, cb) },
            onRequestBiometricPrompt = {
                launchBiometric(
                    title = activity.getString(R.string.biometric_prompt_title),
                    subtitle = activity.getString(R.string.biometric_prompt_subtitle),
                    onSuccess = { viewModel.onBiometricUnlockSucceeded() }
                )
            }
        )
        return
    }

    // Active Fullscreen Viewers overlay the entire app
    val viewer = activeViewer
    if (viewer != null) {
        when (viewer) {
            is ActiveViewer.PhotoPager -> {
                PhotoViewerScreen(
                    items = viewer.items,
                    startIndex = viewer.startIndex,
                    folders = folders,
                    mediaLoader = viewModel.mediaLoader,
                    onClose = { viewModel.closeViewer() },
                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                    onMoveToFolder = { item, folderId -> viewModel.moveMediaBatch(listOf(item.id), folderId) },
                    onExport = { item, mode -> viewModel.requestAuthenticatedExport(listOf(item), mode) },
                    onShare = { item -> viewModel.requestAuthenticatedShare(item) },
                    onTrash = { item -> viewModel.trashMediaBatch(listOf(item.id)) }
                )
            }
            is ActiveViewer.VideoPlayer -> {
                VideoPlayerScreen(
                    item = viewer.item,
                    folders = folders,
                    storageManager = viewModel.repository.storageManager,
                    cryptoEngine = viewModel.cryptoEngine,
                    onClose = { viewModel.closeViewer() },
                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                    onMoveToFolder = { item, folderId -> viewModel.moveMediaBatch(listOf(item.id), folderId) },
                    onExport = { item, mode -> viewModel.requestAuthenticatedExport(listOf(item), mode) },
                    onShare = { item -> viewModel.requestAuthenticatedShare(item) },
                    onTrash = { item -> viewModel.trashMediaBatch(listOf(item.id)) }
                )
            }
        }
    } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 700.dp

            val navItems = listOf(
                Triple(VaultTab.HOME, "Inicio", Icons.Default.Home to Icons.Outlined.Home),
                Triple(VaultTab.PHOTOS, "Fotos", Icons.Default.Photo to Icons.Outlined.Photo),
                Triple(VaultTab.VIDEOS, "Videos", Icons.Default.Videocam to Icons.Outlined.Videocam),
                Triple(VaultTab.FOLDERS, "Carpetas", Icons.Default.Folder to Icons.Outlined.Folder),
                Triple(VaultTab.SETTINGS, "Ajustes", Icons.Default.Settings to Icons.Outlined.Settings)
            )

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                floatingActionButton = {
                    if (activeTab != VaultTab.SETTINGS) {
                        FloatingActionButton(
                            onClick = { showImportSheet = true },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_import_media")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Agregar fotografías y videos")
                        }
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            navItems.forEach { (tab, label, icons) ->
                                val selected = activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = { Icon(if (selected) icons.first else icons.second, contentDescription = label) },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                            navItems.forEach { (tab, label, icons) ->
                                val selected = activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = { Icon(if (selected) icons.first else icons.second, contentDescription = label) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when (activeTab) {
                            VaultTab.HOME -> HomeScreen(
                                stats = stats,
                                recentMedia = mediaItems,
                                folders = folders,
                                allMedia = mediaItems,
                                mediaLoader = viewModel.mediaLoader,
                                onLockClick = { viewModel.lockVault() },
                                onImportClick = { showImportSheet = true },
                                onOpenPhotos = { viewModel.selectTab(VaultTab.PHOTOS) },
                                onOpenVideos = { viewModel.selectTab(VaultTab.VIDEOS) },
                                onOpenFolders = { viewModel.selectTab(VaultTab.FOLDERS) },
                                onOpenFolder = { fid -> viewModel.openFolder(fid) },
                                onOpenMedia = { item ->
                                    if (item.mediaType == MediaType.VIDEO) {
                                        viewModel.openVideoPlayer(item)
                                    } else {
                                        val photos = mediaItems.filter { it.mediaType == MediaType.PHOTO }
                                        val idx = photos.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                        viewModel.openPhotoViewer(photos, idx)
                                    }
                                },
                                onOpenStorageSettings = { viewModel.selectTab(VaultTab.SETTINGS) }
                            )

                            VaultTab.PHOTOS -> MediaGridScreen(
                                mediaType = MediaType.PHOTO,
                                allMedia = mediaItems,
                                folders = folders,
                                sortOrder = sortOrder,
                                searchQuery = searchQuery,
                                favoritesOnly = favoritesOnly,
                                mediaLoader = viewModel.mediaLoader,
                                onSortChange = { viewModel.setSortOrder(it) },
                                onSearchChange = { viewModel.setSearchQuery(it) },
                                onFavoritesToggle = { viewModel.setFavoritesOnly(it) },
                                onOpenItem = { list, idx -> viewModel.openPhotoViewer(list, idx) },
                                onImportClick = { showImportSheet = true },
                                onMoveBatch = { ids, fid -> viewModel.moveMediaBatch(ids, fid) },
                                onCopyBatch = { ids, fid -> viewModel.copyMediaBatch(ids, fid) },
                                onFavoriteBatch = { ids, fav -> viewModel.setFavoriteBatch(ids, fav) },
                                onTrashBatch = { ids -> viewModel.trashMediaBatch(ids) },
                                onExportBatch = { items, mode -> viewModel.requestAuthenticatedExport(items, mode) }
                            )

                            VaultTab.VIDEOS -> MediaGridScreen(
                                mediaType = MediaType.VIDEO,
                                allMedia = mediaItems,
                                folders = folders,
                                sortOrder = sortOrder,
                                searchQuery = searchQuery,
                                favoritesOnly = favoritesOnly,
                                mediaLoader = viewModel.mediaLoader,
                                onSortChange = { viewModel.setSortOrder(it) },
                                onSearchChange = { viewModel.setSearchQuery(it) },
                                onFavoritesToggle = { viewModel.setFavoritesOnly(it) },
                                onOpenItem = { list, idx -> viewModel.openVideoPlayer(list[idx]) },
                                onImportClick = { showImportSheet = true },
                                onMoveBatch = { ids, fid -> viewModel.moveMediaBatch(ids, fid) },
                                onCopyBatch = { ids, fid -> viewModel.copyMediaBatch(ids, fid) },
                                onFavoriteBatch = { ids, fav -> viewModel.setFavoriteBatch(ids, fav) },
                                onTrashBatch = { ids -> viewModel.trashMediaBatch(ids) },
                                onExportBatch = { items, mode -> viewModel.requestAuthenticatedExport(items, mode) }
                            )

                            VaultTab.FOLDERS -> FoldersScreen(
                                folders = folders,
                                allMedia = mediaItems,
                                currentFolderId = currentFolderId,
                                searchQuery = searchQuery,
                                mediaLoader = viewModel.mediaLoader,
                                onSearchChange = { viewModel.setSearchQuery(it) },
                                onOpenFolder = { fid -> viewModel.openFolder(fid) },
                                onNavigateUp = { viewModel.navigateFolderUp() },
                                onOpenMedia = { list, idx ->
                                    val chosen = list[idx]
                                    if (chosen.mediaType == MediaType.VIDEO) {
                                        viewModel.openVideoPlayer(chosen)
                                    } else {
                                        val photos = list.filter { it.mediaType == MediaType.PHOTO }
                                        val pIdx = photos.indexOfFirst { it.id == chosen.id }.coerceAtLeast(0)
                                        viewModel.openPhotoViewer(photos, pIdx)
                                    }
                                },
                                onCreateFolder = { name, parentId, icon, color, isFav ->
                                    viewModel.createFolder(name, parentId, icon, color, isFav)
                                },
                                onEditFolder = { fid, name, icon, color, cover, fav -> viewModel.editFolder(fid, name, icon, color, cover, fav) },
                                onToggleFolderFavorite = { f -> viewModel.toggleFolderFavorite(f) },
                                onMoveFolder = { fid, newParent -> viewModel.moveFolder(fid, newParent) },
                                onTrashFolder = { fid -> viewModel.trashFolder(fid) },
                                onExportFolderTree = { fid, mode ->
                                    pendingFolderExport = fid to mode
                                    val authEvent = VaultEvent.RequestAuthForAction(
                                        title = "Autorizar exportación de carpeta",
                                        subtitle = "Verifica tu identidad antes de exportar la estructura seleccionada"
                                    ) {
                                        viewModel.suppressNextAutoLock()
                                        exportFolderTreeLauncher.launch(null)
                                    }
                                    if (securityState.biometricEnabled && biometricCaps.isAvailable) {
                                        launchBiometric(authEvent.title, authEvent.subtitle, authEvent.onVerified) {
                                            pinAuthRequest = authEvent
                                        }
                                    } else {
                                        pinAuthRequest = authEvent
                                    }
                                },
                                onImportHere = { showImportSheet = true }
                            )

                            VaultTab.SETTINGS -> SettingsScreen(
                                securityState = securityState,
                                biometricCaps = biometricCaps,
                                stats = stats,
                                folders = folders,
                                mediaItems = mediaItems,
                                trashedFolders = trashedFolders,
                                trashedMedia = trashedMedia,
                                securityLogs = securityLogs,
                                auditReport = auditReport,
                                mediaLoader = viewModel.mediaLoader,
                                onSetBiometric = { viewModel.setBiometricEnabled(it) },
                                onSetFacePreferred = { viewModel.setFacePreferred(it) },
                                onSetAutoLockBg = { viewModel.setAutoLockOnBackground(it) },
                                onSetAutoLockTimeout = { viewModel.setAutoLockTimeout(it) },
                                onSetScreenshotProtection = { viewModel.setScreenshotProtection(it) },
                                onSetTrashRetentionDays = { viewModel.setTrashRetentionDays(it) },
                                onSetDarkMode = { viewModel.setDarkModeEnabled(it) },
                                onSetAccentPalette = { viewModel.setAccentPalette(it) },
                                onUpdatePin = { viewModel.updatePin(it) },
                                onUpdatePattern = { viewModel.updatePattern(it) },
                                onSetUnlockMethod = { viewModel.setUnlockMethod(it) },
                                onUpdateBackupPassword = { viewModel.updateBackupPassword(it) },
                                onLockNow = { viewModel.lockVault() },
                                onRequestCreateBackup = { pw ->
                                    pendingBackupPassword = pw
                                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                    viewModel.suppressNextAutoLock()
                                    createBackupLauncher.launch("private_vault_$stamp.pvaultbak")
                                },
                                onRequestRestoreBackup = { pw ->
                                    pendingRestorePassword = pw
                                    viewModel.suppressNextAutoLock()
                                    restoreBackupLauncher.launch(arrayOf("*/*"))
                                },
                                onRestoreMedia = { viewModel.restoreMediaBatch(it) },
                                onDeleteMediaPermanently = { viewModel.deleteMediaPermanently(it) },
                                onRestoreFolder = { viewModel.restoreFolder(it) },
                                onDeleteFolderPermanently = { viewModel.deleteFolderPermanently(it) },
                                onEmptyTrash = { viewModel.emptyTrash() },
                                onRunPrivacyAudit = { viewModel.runPrivacyAudit() },
                                onClearLogs = { viewModel.clearSecurityLogs() }
                            )
                        }
                    }
                }
            }
        }
    }

    // Bottom Sheet & Dialogs
    if (showImportSheet) {
        ImportSourceSheet(
            onDismiss = { showImportSheet = false },
            onPickFromGallery = {
                lastImportOrigin = SourceOrigin.GALLERY
                viewModel.suppressNextAutoLock()
                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            },
            onPickFromGooglePhotos = {
                lastImportOrigin = SourceOrigin.GOOGLE_PHOTOS
                viewModel.suppressNextAutoLock()
                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            },
            onPickDocuments = {
                lastImportOrigin = SourceOrigin.GOOGLE_PHOTOS
                viewModel.suppressNextAutoLock()
                openDocumentsLauncher.launch(arrayOf("image/*", "video/*"))
            }
        )
    }

    pendingImport?.let { req ->
        ConfirmImportDialog(
            request = req,
            folders = folders,
            initialFolderId = if (activeTab == VaultTab.FOLDERS) currentFolderId else null,
            onDismiss = { viewModel.dismissPendingImport() },
            onConfirm = { targetFolderId -> viewModel.executeImport(targetFolderId) }
        )
    }

    operationProgress?.let { op ->
        OperationProgressDialog(
            state = op,
            onCancel = { viewModel.cancelActiveOperation() }
        )
    }

    pendingDeleteOriginals?.let { (uris, count) ->
        AlertDialog(
            onDismissRequest = { pendingDeleteOriginals = null },
            title = { Text("Importación cifrada verificada") },
            text = {
                Text("Se verificaron $count archivo(s) cifrados con AES-256-GCM dentro de Private Vault. ¿Deseas eliminar los originales de la galería pública del teléfono?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteOriginals = null
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            try {
                                val pi = MediaStore.createDeleteRequest(activity.contentResolver, uris)
                                viewModel.suppressNextAutoLock()
                                deleteOriginalsLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                            } catch (_: Exception) {
                                viewModel.emitMessage("El selector no permitió borrar estos archivos automáticamente. Puedes borrarlos desde tu Galería.")
                            }
                        } else {
                            viewModel.emitMessage("En esta versión de Android puedes eliminar los originales manualmente desde la Galería.")
                        }
                    }
                ) { Text("Sí, eliminar originales") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteOriginals = null }) { Text("Conservar originales") }
            }
        )
    }

    exportSummaryDialog?.let { summary ->
        AlertDialog(
            onDismissRequest = { exportSummaryDialog = null },
            title = { Text("Resumen de exportación") },
            text = {
                Text(
                    buildString {
                        append("Modalidad: ${if (summary.mode == ExportMode.MOVE) "MOVER" else "COPIAR"}\n")
                        append("Destino: ${summary.locationLabel}\n")
                        append("Exportados verificados: ${summary.exportedCount}\n")
                        if (summary.skippedDuplicates > 0) append("Duplicados omitidos: ${summary.skippedDuplicates}\n")
                        if (summary.failedCount > 0) append("Errores: ${summary.failedCount} (conservados en bóveda)\n")
                        if (summary.removedFromVaultCount > 0) append("Eliminados de la bóveda: ${summary.removedFromVaultCount}")
                    }
                )
            },
            confirmButton = {
                Button(onClick = { exportSummaryDialog = null }) { Text("Aceptar") }
            }
        )
    }

    backupSummaryDialog?.let { summary ->
        AlertDialog(
            onDismissRequest = { backupSummaryDialog = null },
            title = { Text("Respaldo cifrado creado") },
            text = {
                Text(
                    "Se respaldaron ${summary.foldersCount} carpeta(s) y ${summary.mediaCount} archivo(s) (${VaultStorageManager.formatBytes(summary.sizeBytes)}). Guárdalo en un lugar seguro junto con tu contraseña."
                )
            },
            confirmButton = { Button(onClick = { backupSummaryDialog = null }) { Text("Aceptar") } }
        )
    }

    restoreSummaryDialog?.let { summary ->
        AlertDialog(
            onDismissRequest = { restoreSummaryDialog = null },
            title = { Text("Respaldo restaurado") },
            text = {
                Text(
                    "Carpetas restauradas: ${summary.restoredFolders}\nArchivos restaurados: ${summary.restoredMedia}\nDuplicados omitidos: ${summary.skippedDuplicates}\nFallos de integridad: ${summary.failedIntegrity}"
                )
            },
            confirmButton = { Button(onClick = { restoreSummaryDialog = null }) { Text("Aceptar") } }
        )
    }

    pinAuthRequest?.let { req ->
        val usePattern = securityState.unlockMethod == UnlockMethod.PATTERN && securityState.isPatternConfigured
        if (usePattern) {
            PatternVerificationDialog(
                title = req.title,
                subtitle = req.subtitle,
                onDismiss = { pinAuthRequest = null },
                onVerifyPattern = { viewModel.verifyPatternOnly(it) },
                onSuccess = {
                    pinAuthRequest = null
                    req.onVerified()
                }
            )
        } else {
            PinVerificationDialog(
                title = req.title,
                subtitle = req.subtitle,
                pinLength = securityState.pinLength,
                onDismiss = { pinAuthRequest = null },
                onVerifyPin = { viewModel.verifyPinOnly(it) },
                onSuccess = {
                    pinAuthRequest = null
                    req.onVerified()
                }
            )
        }
    }
}
