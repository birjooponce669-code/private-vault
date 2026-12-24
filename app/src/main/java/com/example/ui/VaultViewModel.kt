package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PrivateVaultApp
import com.example.data.BackupSummary
import com.example.data.DeviceStorageStats
import com.example.data.ExportMode
import com.example.data.ExportSummary
import com.example.data.FolderEntity
import com.example.data.ImportProgress
import com.example.data.ImportSummary
import com.example.data.MediaItemEntity
import com.example.data.MediaType
import com.example.data.PreviewImportFile
import com.example.data.RestoreSummary
import com.example.data.SecurityLogEntity
import com.example.data.SourceOrigin
import com.example.security.AccentPalette
import com.example.security.AutoLockTimeout
import com.example.security.BiometricAuthHelper
import com.example.security.BiometricCapabilities
import com.example.security.PrivacyAuditHelper
import com.example.security.PrivacyAuditReport
import com.example.security.SecuritySettingsState
import com.example.security.UnlockMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

enum class VaultTab {
    HOME,
    PHOTOS,
    VIDEOS,
    FOLDERS,
    SETTINGS
}

enum class SortOrder(val labelEs: String) {
    DATE_DESC("Más recientes"),
    DATE_ASC("Más antiguos"),
    NAME_ASC("Nombre A-Z"),
    SIZE_DESC("Mayor tamaño")
}

sealed interface ActiveViewer {
    data class PhotoPager(val items: List<MediaItemEntity>, val startIndex: Int) : ActiveViewer
    data class VideoPlayer(val item: MediaItemEntity) : ActiveViewer
}

data class PendingImportRequest(
    val uris: List<Uri>,
    val sourceOrigin: String,
    val previews: List<PreviewImportFile>,
    val isLoadingPreviews: Boolean = false
)

data class PendingOperationProgress(
    val title: String,
    val progress: ImportProgress,
    val cancellable: Boolean = true
)

sealed interface VaultEvent {
    data class Message(val text: String, val isError: Boolean = false) : VaultEvent
    data class PromptDeleteOriginals(val uris: List<Uri>, val importedCount: Int) : VaultEvent
    data class LaunchShareIntent(val uri: Uri, val mimeType: String, val title: String) : VaultEvent
    data class ShowExportSummary(val summary: ExportSummary) : VaultEvent
    data class ShowBackupSummary(val summary: BackupSummary) : VaultEvent
    data class ShowRestoreSummary(val summary: RestoreSummary) : VaultEvent
    data class RequestAuthForAction(val title: String, val subtitle: String, val onVerified: () -> Unit) : VaultEvent
    data object RequestBiometricUnlock : VaultEvent
}

data class VaultDashboardStats(
    val photoCount: Int = 0,
    val videoCount: Int = 0,
    val folderCount: Int = 0,
    val trashCount: Int = 0,
    val storageStats: DeviceStorageStats = DeviceStorageStats(0L, 0L, 0L, 0L, 0L, 0L, 0L)
)

class VaultViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PrivateVaultApp
    private val container = app.container
    val repository = container.repository
    val mediaLoader = container.mediaLoader
    val cryptoEngine = container.cryptoEngine
    private val prefs = container.securityPreferences

    private val _securityState = MutableStateFlow(prefs.loadState())
    val securityState: StateFlow<SecuritySettingsState> = _securityState.asStateFlow()

    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _lockoutRemainingSec = MutableStateFlow(0L)
    val lockoutRemainingSec: StateFlow<Long> = _lockoutRemainingSec.asStateFlow()

    private val _biometricCaps = MutableStateFlow(BiometricAuthHelper.checkCapabilities(application))
    val biometricCaps: StateFlow<BiometricCapabilities> = _biometricCaps.asStateFlow()

    private val _activeTab = MutableStateFlow(VaultTab.HOME)
    val activeTab: StateFlow<VaultTab> = _activeTab.asStateFlow()

    private val _currentFolderId = MutableStateFlow<String?>(null)
    val currentFolderId: StateFlow<String?> = _currentFolderId.asStateFlow()

    private val _sortOrder = MutableStateFlow(SortOrder.DATE_DESC)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _favoritesOnly = MutableStateFlow(false)
    val favoritesOnly: StateFlow<Boolean> = _favoritesOnly.asStateFlow()

    private val _activeViewer = MutableStateFlow<ActiveViewer?>(null)
    val activeViewer: StateFlow<ActiveViewer?> = _activeViewer.asStateFlow()

    private val _pendingImport = MutableStateFlow<PendingImportRequest?>(null)
    val pendingImport: StateFlow<PendingImportRequest?> = _pendingImport.asStateFlow()

    private val _operationProgress = MutableStateFlow<PendingOperationProgress?>(null)
    val operationProgress: StateFlow<PendingOperationProgress?> = _operationProgress.asStateFlow()

    private val _auditReport = MutableStateFlow<PrivacyAuditReport?>(null)
    val auditReport: StateFlow<PrivacyAuditReport?> = _auditReport.asStateFlow()

    private val _sharedIncomingUris = MutableStateFlow<List<Uri>>(emptyList())

    private val _events = MutableSharedFlow<VaultEvent>(extraBufferCapacity = 16)
    val events = _events.asSharedFlow()

    val folders: StateFlow<List<FolderEntity>> = repository.activeFolders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trashedFolders: StateFlow<List<FolderEntity>> = repository.trashedFolders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mediaItems: StateFlow<List<MediaItemEntity>> = repository.activeMedia
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trashedMedia: StateFlow<List<MediaItemEntity>> = repository.trashedMedia
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val securityLogs: StateFlow<List<SecurityLogEntity>> = repository.securityLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dashboardStats: StateFlow<VaultDashboardStats> = combine(
        mediaItems,
        folders,
        trashedMedia,
        trashedFolders
    ) { media, activeFolders, tMedia, tFolders ->
        val photoCount = media.count { it.mediaType == MediaType.PHOTO }
        val videoCount = media.count { it.mediaType == MediaType.VIDEO }
        val photoBytes = media.filter { it.mediaType == MediaType.PHOTO }.sumOf { it.encryptedSizeBytes }
        val videoBytes = media.filter { it.mediaType == MediaType.VIDEO }.sumOf { it.encryptedSizeBytes }
        val storage = repository.storageManager.computeStorageStats(photoBytes, videoBytes)
        VaultDashboardStats(
            photoCount = photoCount,
            videoCount = videoCount,
            folderCount = activeFolders.size,
            trashCount = tMedia.size + tFolders.size,
            storageStats = storage
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VaultDashboardStats())

    private var activeOperationJob: Job? = null
    private val cancelFlag = AtomicBoolean(false)
    private var lockoutTickerJob: Job? = null
    private var suppressAutoLockUntilMs: Long = 0L

    private val _isSettingUpVault = MutableStateFlow(false)
    val isSettingUpVault: StateFlow<Boolean> = _isSettingUpVault.asStateFlow()

    private val _isUnlocking = MutableStateFlow(false)
    val isUnlocking: StateFlow<Boolean> = _isUnlocking.asStateFlow()

    private val _setupError = MutableStateFlow<String?>(null)
    val setupError: StateFlow<String?> = _setupError.asStateFlow()

    init {
        viewModelScope.launch {
            repository.seedStarterFoldersIfNeeded { prefs.markFoldersSeeded() }
            repository.purgeExpiredTrash(prefs.loadState().trashRetentionDays)
            refreshLockoutTimer()
        }
    }

    // ---------- Auth & Lock Lifecycle ----------

    /**
     * Prevents immediate auto-lock when launching official system pickers,
     * backup SAF dialogs, biometric prompt, or share chooser.
     */
    fun suppressNextAutoLock(windowMs: Long = 10 * 60_000L) {
        suppressAutoLockUntilMs = System.currentTimeMillis() + windowMs
    }

    fun refreshBiometrics() {
        _biometricCaps.value = BiometricAuthHelper.checkCapabilities(app)
    }

    fun onAppBackgrounded() {
        val now = System.currentTimeMillis()
        if (_isUnlocked.value && now >= suppressAutoLockUntilMs) {
            prefs.markBackgroundedNow()
            // Clear any temporary shared plaintext file whenever app truly loses foreground
            repository.storageManager.clearShareTempCache()
        }
    }

    fun onAppResumed() {
        refreshBiometrics()
        refreshLockoutTimer()
        val suppressed = System.currentTimeMillis() < suppressAutoLockUntilMs
        suppressAutoLockUntilMs = 0L
        repository.storageManager.clearShareTempCache()
        if (!suppressed && _isUnlocked.value && prefs.shouldAutoLockNow()) {
            lockVault(reason = "Bloqueo automático por inactividad")
        }
        prefs.clearBackgroundedMarker()
    }

    fun lockVault(reason: String = "Bóveda bloqueada manualmente") {
        suppressAutoLockUntilMs = 0L
        _isUnlocked.value = false
        _activeViewer.value = null
        mediaLoader.clearMemoryCaches()
        repository.storageManager.clearShareTempCache()
        prefs.clearBackgroundedMarker()
        viewModelScope.launch { repository.logEvent("LOCK", reason) }
    }

    fun clearSetupError() {
        _setupError.value = null
    }

    fun setupInitialVault(
        pin: String?,
        pattern: List<Int>?,
        unlockMethod: UnlockMethod,
        backupPassword: String?,
        enableBiometric: Boolean
    ) {
        if (_isSettingUpVault.value) return
        _isSettingUpVault.value = true
        _setupError.value = null
        viewModelScope.launch {
            try {
                val updatedState = withTimeout(20_000L) {
                    withContext(Dispatchers.Default) {
                        // Force-create master key inside Android Keystore on background thread
                        cryptoEngine.masterKey()
                        if (!pin.isNullOrBlank()) {
                            prefs.savePin(pin, setAsActive = unlockMethod == UnlockMethod.PIN)
                        }
                        if (!pattern.isNullOrEmpty()) {
                            prefs.savePattern(pattern, setAsActive = unlockMethod == UnlockMethod.PATTERN)
                        }
                        prefs.setUnlockMethod(unlockMethod)
                        if (!backupPassword.isNullOrBlank()) {
                            prefs.saveBackupPassword(backupPassword)
                        }
                        prefs.setBiometricEnabled(enableBiometric)
                        prefs.loadState()
                    }
                }
                _securityState.value = updatedState
                _isUnlocked.value = true
                val methodLabel = if (unlockMethod == UnlockMethod.PATTERN) "patrón" else "PIN"
                repository.logEvent("SETUP", "Bóveda inicializada con AES-256-GCM y $methodLabel")
                consumePendingSharedUrisIfAny()
            } catch (_: TimeoutCancellationException) {
                val msg = "La activación tardó demasiado. Toca 'Activar Private Vault' para reintentar."
                _setupError.value = msg
                emitMessage(msg, isError = true)
            } catch (e: Exception) {
                val msg = e.message ?: "No se pudo inicializar el cifrado. Inténtalo de nuevo."
                _setupError.value = msg
                emitMessage(msg, isError = true)
            } finally {
                _isSettingUpVault.value = false
            }
        }
    }

    fun attemptPinUnlockAsync(pin: String, onResult: (Boolean) -> Unit) {
        if (_isUnlocking.value) return
        _isUnlocking.value = true
        viewModelScope.launch {
            try {
                val ok = withContext(Dispatchers.Default) { attemptPinUnlock(pin) }
                onResult(ok)
            } finally {
                _isUnlocking.value = false
            }
        }
    }

    fun attemptPatternUnlockAsync(nodes: List<Int>, onResult: (Boolean) -> Unit) {
        if (_isUnlocking.value) return
        _isUnlocking.value = true
        viewModelScope.launch {
            try {
                val ok = withContext(Dispatchers.Default) { attemptPatternUnlock(nodes) }
                onResult(ok)
            } finally {
                _isUnlocking.value = false
            }
        }
    }

    fun attemptBackupPasswordUnlockAsync(password: String, onResult: (Boolean) -> Unit) {
        if (_isUnlocking.value) return
        _isUnlocking.value = true
        viewModelScope.launch {
            try {
                val ok = withContext(Dispatchers.Default) { attemptBackupPasswordUnlock(password) }
                onResult(ok)
            } finally {
                _isUnlocking.value = false
            }
        }
    }

    fun attemptPinUnlock(pin: String): Boolean {
        val rem = prefs.getRemainingLockoutMillis()
        if (rem > 0L) {
            startLockoutCountdown(rem)
            return false
        }
        return if (prefs.verifyPin(pin)) {
            prefs.resetFailedAttempts()
            _securityState.value = prefs.loadState()
            _lockoutRemainingSec.value = 0L
            _isUnlocked.value = true
            viewModelScope.launch {
                repository.logEvent("UNLOCK_PIN", "Acceso autorizado mediante PIN")
                consumePendingSharedUrisIfAny()
            }
            true
        } else {
            val (attempts, until) = prefs.recordFailedAttempt()
            _securityState.value = prefs.loadState()
            if (until > System.currentTimeMillis()) {
                startLockoutCountdown(until - System.currentTimeMillis())
                viewModelScope.launch {
                    repository.logEvent("LOCKOUT", "Bloqueo temporal tras $attempts intentos fallidos", isWarning = true)
                }
            } else {
                viewModelScope.launch {
                    repository.logEvent("AUTH_FAIL", "Intento fallido de PIN (#$attempts)", isWarning = true)
                }
            }
            false
        }
    }

    fun attemptBackupPasswordUnlock(password: String): Boolean {
        val rem = prefs.getRemainingLockoutMillis()
        if (rem > 0L) {
            startLockoutCountdown(rem)
            return false
        }
        return if (prefs.verifyBackupPassword(password)) {
            prefs.resetFailedAttempts()
            _securityState.value = prefs.loadState()
            _lockoutRemainingSec.value = 0L
            _isUnlocked.value = true
            viewModelScope.launch {
                repository.logEvent("UNLOCK_BACKUP_PW", "Acceso autorizado mediante contraseña de respaldo")
                consumePendingSharedUrisIfAny()
            }
            true
        } else {
            val (attempts, until) = prefs.recordFailedAttempt()
            _securityState.value = prefs.loadState()
            if (until > System.currentTimeMillis()) {
                startLockoutCountdown(until - System.currentTimeMillis())
            }
            viewModelScope.launch {
                repository.logEvent("AUTH_FAIL", "Intento fallido de contraseña de respaldo (#$attempts)", isWarning = true)
            }
            false
        }
    }

    fun onBiometricUnlockSucceeded() {
        prefs.resetFailedAttempts()
        _securityState.value = prefs.loadState()
        _lockoutRemainingSec.value = 0L
        _isUnlocked.value = true
        viewModelScope.launch {
            repository.logEvent("UNLOCK_BIO", "Acceso autorizado mediante biometría")
            consumePendingSharedUrisIfAny()
        }
    }

    fun attemptPatternUnlock(nodes: List<Int>): Boolean {
        val rem = prefs.getRemainingLockoutMillis()
        if (rem > 0L) {
            startLockoutCountdown(rem)
            return false
        }
        return if (prefs.verifyPattern(nodes)) {
            prefs.resetFailedAttempts()
            _securityState.value = prefs.loadState()
            _lockoutRemainingSec.value = 0L
            _isUnlocked.value = true
            viewModelScope.launch {
                repository.logEvent("UNLOCK_PATTERN", "Acceso autorizado mediante patrón")
                consumePendingSharedUrisIfAny()
            }
            true
        } else {
            val (attempts, until) = prefs.recordFailedAttempt()
            _securityState.value = prefs.loadState()
            if (until > System.currentTimeMillis()) {
                startLockoutCountdown(until - System.currentTimeMillis())
                viewModelScope.launch {
                    repository.logEvent("LOCKOUT", "Bloqueo temporal tras $attempts intentos fallidos", isWarning = true)
                }
            } else {
                viewModelScope.launch {
                    repository.logEvent("AUTH_FAIL", "Intento fallido de patrón (#$attempts)", isWarning = true)
                }
            }
            false
        }
    }

    fun verifyPinOnly(pin: String): Boolean {
        val ok = prefs.verifyPin(pin)
        if (!ok) {
            prefs.recordFailedAttempt()
            _securityState.value = prefs.loadState()
            viewModelScope.launch {
                repository.logEvent("AUTH_FAIL", "Verificación de PIN fallida para operación sensible", isWarning = true)
            }
        } else {
            prefs.resetFailedAttempts()
            _securityState.value = prefs.loadState()
        }
        return ok
    }

    fun verifyPatternOnly(nodes: List<Int>): Boolean {
        val ok = prefs.verifyPattern(nodes)
        if (!ok) {
            prefs.recordFailedAttempt()
            _securityState.value = prefs.loadState()
            viewModelScope.launch {
                repository.logEvent("AUTH_FAIL", "Verificación de patrón fallida para operación sensible", isWarning = true)
            }
        } else {
            prefs.resetFailedAttempts()
            _securityState.value = prefs.loadState()
        }
        return ok
    }

    private fun refreshLockoutTimer() {
        val rem = prefs.getRemainingLockoutMillis()
        if (rem > 0L) startLockoutCountdown(rem) else _lockoutRemainingSec.value = 0L
    }

    private fun startLockoutCountdown(initialMs: Long) {
        lockoutTickerJob?.cancel()
        lockoutTickerJob = viewModelScope.launch {
            var remaining = initialMs
            while (remaining > 0L) {
                _lockoutRemainingSec.value = (remaining + 999L) / 1000L
                delay(1000L)
                remaining = prefs.getRemainingLockoutMillis()
            }
            _lockoutRemainingSec.value = 0L
        }
    }

    // ---------- Settings Mutators ----------

    fun updatePin(newPin: String) {
        viewModelScope.launch {
            try {
                val updated = withContext(Dispatchers.Default) {
                    prefs.savePin(newPin, setAsActive = true)
                    prefs.loadState()
                }
                _securityState.value = updated
                repository.logEvent("PIN_CHANGE", "PIN de seguridad actualizado (${newPin.length} dígitos)")
                emitMessage("PIN actualizado correctamente")
            } catch (e: Exception) {
                emitMessage(e.message ?: "PIN inválido", isError = true)
            }
        }
    }

    fun updatePattern(nodes: List<Int>) {
        viewModelScope.launch {
            try {
                val updated = withContext(Dispatchers.Default) {
                    prefs.savePattern(nodes, setAsActive = true)
                    prefs.loadState()
                }
                _securityState.value = updated
                repository.logEvent("PATTERN_CHANGE", "Patrón de desbloqueo actualizado (${nodes.size} puntos)")
                emitMessage("Patrón guardado y activado")
            } catch (e: Exception) {
                emitMessage(e.message ?: "Patrón inválido", isError = true)
            }
        }
    }

    fun setUnlockMethod(method: UnlockMethod) {
        val state = prefs.loadState()
        if (method == UnlockMethod.PIN && !state.isPinConfigured) {
            emitMessage("Configura un PIN primero", isError = true)
            return
        }
        if (method == UnlockMethod.PATTERN && !state.isPatternConfigured) {
            emitMessage("Configura un patrón primero", isError = true)
            return
        }
        prefs.setUnlockMethod(method)
        _securityState.value = prefs.loadState()
        viewModelScope.launch { repository.logEvent("SETTING", "Método principal de acceso: ${method.labelEs}") }
    }

    fun updateBackupPassword(newPassword: String) {
        viewModelScope.launch {
            try {
                val updated = withContext(Dispatchers.Default) {
                    prefs.saveBackupPassword(newPassword)
                    prefs.loadState()
                }
                _securityState.value = updated
                repository.logEvent("BACKUP_PW_SET", "Contraseña de respaldo actualizada")
                emitMessage("Contraseña de respaldo guardada")
            } catch (e: Exception) {
                emitMessage(e.message ?: "Contraseña inválida", isError = true)
            }
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.setBiometricEnabled(enabled)
        _securityState.value = prefs.loadState()
        viewModelScope.launch { repository.logEvent("SETTING", "Huella digital: ${if (enabled) "activada" else "desactivada"}") }
    }

    fun setFacePreferred(enabled: Boolean) {
        prefs.setFaceRecognitionPreferred(enabled)
        _securityState.value = prefs.loadState()
    }

    fun setAutoLockOnBackground(enabled: Boolean) {
        prefs.setAutoLockOnBackground(enabled)
        _securityState.value = prefs.loadState()
    }

    fun setAutoLockTimeout(timeout: AutoLockTimeout) {
        prefs.setAutoLockTimeout(timeout)
        _securityState.value = prefs.loadState()
    }

    fun setScreenshotProtection(enabled: Boolean) {
        prefs.setScreenshotProtection(enabled)
        _securityState.value = prefs.loadState()
        viewModelScope.launch { repository.logEvent("SETTING", "Protección de capturas: ${if (enabled) "activada" else "desactivada"}") }
    }

    fun setTrashRetentionDays(days: Int) {
        prefs.setTrashRetentionDays(days)
        _securityState.value = prefs.loadState()
        viewModelScope.launch { repository.purgeExpiredTrash(days) }
    }

    fun setDarkModeEnabled(enabled: Boolean) {
        prefs.setDarkModeEnabled(enabled)
        _securityState.value = prefs.loadState()
    }

    fun setAccentPalette(palette: AccentPalette) {
        prefs.setAccentPalette(palette)
        _securityState.value = prefs.loadState()
    }

    fun runPrivacyAudit() {
        viewModelScope.launch {
            val totalDb = repository.getTotalMediaCount()
            val report = PrivacyAuditHelper.runAudit(
                context = app,
                keyProvider = container.keyProvider,
                blobsDir = repository.storageManager.blobsDir,
                thumbsDir = repository.storageManager.thumbsDir,
                screenshotProtectionEnabled = _securityState.value.screenshotProtectionEnabled,
                expectedEncryptedCount = totalDb
            )
            _auditReport.value = report
            repository.logEvent("AUDIT", "Auditoría técnica: ${report.passedCount}/${report.items.size} verificaciones superadas")
        }
    }

    fun clearSecurityLogs() {
        viewModelScope.launch {
            repository.clearLogs()
            emitMessage("Registro de actividad limpiado")
        }
    }

    // ---------- Navigation & Filters ----------

    fun selectTab(tab: VaultTab) {
        _activeTab.value = tab
        if (tab != VaultTab.FOLDERS) {
            _searchQuery.value = ""
        }
    }

    fun openFolder(folderId: String?) {
        _currentFolderId.value = folderId
        _activeTab.value = VaultTab.FOLDERS
    }

    fun navigateFolderUp() {
        val currentId = _currentFolderId.value ?: return
        val parent = folders.value.firstOrNull { it.id == currentId }?.parentId
        _currentFolderId.value = parent
    }

    fun setSortOrder(order: SortOrder) {
        _sortOrder.value = order
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setFavoritesOnly(only: Boolean) {
        _favoritesOnly.value = only
    }

    fun openPhotoViewer(items: List<MediaItemEntity>, startIndex: Int) {
        if (items.isEmpty()) return
        _activeViewer.value = ActiveViewer.PhotoPager(items, startIndex.coerceIn(0, items.lastIndex))
    }

    fun openVideoPlayer(item: MediaItemEntity) {
        _activeViewer.value = ActiveViewer.VideoPlayer(item)
    }

    fun closeViewer() {
        _activeViewer.value = null
    }

    // ---------- Incoming Share Intent (Google Photos -> Private Vault) ----------

    fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        val uris = mutableListOf<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                if (uri != null) uris.add(uri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                val list = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                if (!list.isNullOrEmpty()) uris.addAll(list)
            }
        }
        if (uris.isNotEmpty()) {
            if (_isUnlocked.value) {
                prepareImport(uris, SourceOrigin.SHARED)
            } else {
                _sharedIncomingUris.value = uris
                emitMessage("Desbloquea Private Vault para importar los ${uris.size} archivo(s) compartidos")
            }
        }
    }

    private fun consumePendingSharedUrisIfAny() {
        val uris = _sharedIncomingUris.value
        if (uris.isNotEmpty()) {
            _sharedIncomingUris.value = emptyList()
            prepareImport(uris, SourceOrigin.SHARED)
        }
    }

    // ---------- Import Pipeline ----------

    fun prepareImport(uris: List<Uri>, sourceOrigin: String) {
        if (uris.isEmpty()) return
        _pendingImport.value = PendingImportRequest(
            uris = uris,
            sourceOrigin = sourceOrigin,
            previews = emptyList(),
            isLoadingPreviews = true
        )
        viewModelScope.launch {
            val previews = repository.inspectImportUris(uris)
            _pendingImport.value = PendingImportRequest(
                uris = uris,
                sourceOrigin = sourceOrigin,
                previews = previews,
                isLoadingPreviews = false
            )
        }
    }

    fun dismissPendingImport() {
        _pendingImport.value = null
    }

    fun executeImport(targetFolderId: String?) {
        val request = _pendingImport.value ?: return
        _pendingImport.value = null
        cancelFlag.set(false)

        activeOperationJob = viewModelScope.launch {
            _operationProgress.value = PendingOperationProgress(
                title = "Cifrando e importando archivos…",
                progress = ImportProgress(0, request.uris.size, "Preparando AES-256-GCM…", 0f),
                cancellable = true
            )
            val summary = repository.importMediaUris(
                uris = request.uris,
                targetFolderId = targetFolderId,
                sourceOrigin = request.sourceOrigin,
                isCancelled = { cancelFlag.get() },
                onProgress = { p ->
                    _operationProgress.value = PendingOperationProgress(
                        title = if (request.sourceOrigin == SourceOrigin.GOOGLE_PHOTOS) {
                            "Descargando y cifrando desde Google Fotos…"
                        } else {
                            "Cifrando con AES-256-GCM…"
                        },
                        progress = p,
                        cancellable = true
                    )
                }
            )
            _operationProgress.value = null
            showImportFeedback(summary, request.sourceOrigin)
        }
    }

    private suspend fun showImportFeedback(summary: ImportSummary, origin: String) {
        val msg = buildString {
            append("${summary.importedItems.size} archivo(s) cifrados")
            if (summary.skippedDuplicates > 0) append(" · ${summary.skippedDuplicates} duplicado(s) omitidos")
            if (summary.failedNames.isNotEmpty()) append(" · ${summary.failedNames.size} error(es)")
        }
        emitMessage(msg, isError = summary.importedItems.isEmpty() && summary.failedNames.isNotEmpty())

        if (summary.cloudWarnings.isNotEmpty()) {
            emitMessage(summary.cloudWarnings.first(), isError = true)
        }

        // ONLY offer deleting public gallery originals after verified import & NEVER for Google Photos
        if (origin == SourceOrigin.GALLERY && summary.sourceUrisImported.isNotEmpty()) {
            _events.emit(
                VaultEvent.PromptDeleteOriginals(
                    uris = summary.sourceUrisImported,
                    importedCount = summary.importedItems.size
                )
            )
        }
    }

    fun cancelActiveOperation() {
        cancelFlag.set(true)
        emitMessage("Cancelando operación de forma segura…")
    }

    // ---------- Folder Operations ----------

    fun createFolder(name: String, parentId: String?, iconName: String, colorHex: String, isFavorite: Boolean = false) {
        viewModelScope.launch {
            try {
                repository.createFolder(name, parentId, iconName, colorHex, isFavorite)
                emitMessage("Carpeta '$name' creada")
            } catch (e: Exception) {
                emitMessage(e.message ?: "Error al crear carpeta", isError = true)
            }
        }
    }

    fun editFolder(folderId: String, name: String, iconName: String, colorHex: String, coverMediaId: String?, isFavorite: Boolean) {
        viewModelScope.launch {
            repository.updateFolderAppearanceAndName(folderId, name, iconName, colorHex, coverMediaId, isFavorite)
            emitMessage("Carpeta actualizada")
        }
    }

    fun toggleFolderFavorite(folder: FolderEntity) {
        viewModelScope.launch { repository.toggleFolderFavorite(folder.id, !folder.isFavorite) }
    }

    fun moveFolder(folderId: String, newParentId: String?) {
        viewModelScope.launch {
            val ok = repository.moveFolder(folderId, newParentId)
            emitMessage(
                if (ok) "Carpeta movida correctamente" else "No puedes mover una carpeta dentro de sí misma",
                isError = !ok
            )
        }
    }

    fun trashFolder(folderId: String) {
        viewModelScope.launch {
            if (_currentFolderId.value == folderId) _currentFolderId.value = null
            repository.trashFolderRecursive(folderId)
            emitMessage("Carpeta enviada a la papelera")
        }
    }

    fun restoreFolder(folderId: String) {
        viewModelScope.launch {
            repository.restoreFolderRecursive(folderId)
            emitMessage("Carpeta restaurada")
        }
    }

    fun deleteFolderPermanently(folderId: String) {
        viewModelScope.launch {
            repository.deleteFolderPermanently(folderId)
            emitMessage("Carpeta eliminada definitivamente")
        }
    }

    // ---------- Media Operations ----------

    fun toggleFavorite(item: MediaItemEntity) {
        viewModelScope.launch {
            val newFav = !item.isFavorite
            repository.toggleMediaFavorite(listOf(item.id), newFav)
            // Keep active viewer item in sync
            _activeViewer.value = when (val v = _activeViewer.value) {
                is ActiveViewer.PhotoPager -> v.copy(
                    items = v.items.map { if (it.id == item.id) it.copy(isFavorite = newFav) else it }
                )
                is ActiveViewer.VideoPlayer -> if (v.item.id == item.id) ActiveViewer.VideoPlayer(v.item.copy(isFavorite = newFav)) else v
                null -> null
            }
        }
    }

    fun setFavoriteBatch(ids: List<String>, favorite: Boolean) {
        viewModelScope.launch {
            repository.toggleMediaFavorite(ids, favorite)
            emitMessage(if (favorite) "Marcados como favoritos" else "Quitados de favoritos")
        }
    }

    fun moveMediaBatch(ids: List<String>, targetFolderId: String?) {
        viewModelScope.launch {
            repository.moveMediaToFolder(ids, targetFolderId)
            emitMessage("${ids.size} archivo(s) movidos")
        }
    }

    fun copyMediaBatch(ids: List<String>, targetFolderId: String?) {
        viewModelScope.launch {
            val copied = repository.copyMediaToFolder(ids, targetFolderId)
            emitMessage("$copied archivo(s) copiados")
        }
    }

    fun trashMediaBatch(ids: List<String>) {
        viewModelScope.launch {
            repository.trashMedia(ids)
            val viewer = _activeViewer.value
            if (viewer is ActiveViewer.VideoPlayer && viewer.item.id in ids) {
                _activeViewer.value = null
            } else if (viewer is ActiveViewer.PhotoPager) {
                val remaining = viewer.items.filterNot { it.id in ids }
                _activeViewer.value = if (remaining.isEmpty()) null else ActiveViewer.PhotoPager(
                    remaining,
                    viewer.startIndex.coerceAtMost(remaining.lastIndex)
                )
            }
            emitMessage("${ids.size} archivo(s) enviados a la papelera")
        }
    }

    fun restoreMediaBatch(ids: List<String>) {
        viewModelScope.launch {
            repository.restoreMedia(ids)
            emitMessage("${ids.size} archivo(s) restaurados")
        }
    }

    fun deleteMediaPermanently(ids: List<String>) {
        viewModelScope.launch {
            repository.deleteMediaPermanently(ids)
            emitMessage("${ids.size} archivo(s) eliminados definitivamente")
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            repository.emptyTrash()
            emitMessage("Papelera vaciada correctamente")
        }
    }

    // ---------- Export & Share (Always Auth-Gated) ----------

    fun requestAuthenticatedExport(items: List<MediaItemEntity>, mode: ExportMode, subFolder: String = "PrivateVault") {
        viewModelScope.launch {
            _events.emit(
                VaultEvent.RequestAuthForAction(
                    title = "Autorizar exportación",
                    subtitle = if (mode == ExportMode.MOVE) {
                        "Verifica tu identidad para mover ${items.size} archivo(s) fuera de la bóveda"
                    } else {
                        "Verifica tu identidad para copiar ${items.size} archivo(s) al teléfono"
                    }
                ) {
                    executeExportMedia(items, mode, subFolder)
                }
            )
        }
    }

    private fun executeExportMedia(items: List<MediaItemEntity>, mode: ExportMode, subFolder: String) {
        viewModelScope.launch {
            _operationProgress.value = PendingOperationProgress(
                title = "Descifrando y exportando…",
                progress = ImportProgress(0, items.size, "Verificando integridad…", 0f),
                cancellable = false
            )
            val summary = repository.exportMediaToPublicGallery(
                items = items,
                mode = mode,
                subFolderName = subFolder,
                onProgress = { p ->
                    _operationProgress.value = PendingOperationProgress("Descifrando y exportando…", p, cancellable = false)
                }
            )
            _operationProgress.value = null
            if (mode == ExportMode.MOVE && summary.removedFromVaultCount > 0) {
                _activeViewer.value = null
            }
            _events.emit(VaultEvent.ShowExportSummary(summary))
        }
    }

    fun executeExportFolderTree(rootFolderId: String?, treeUri: Uri, mode: ExportMode) {
        viewModelScope.launch {
            _operationProgress.value = PendingOperationProgress(
                title = "Exportando estructura de carpetas…",
                progress = ImportProgress(0, 1, "Preparando subcarpetas…", 0f),
                cancellable = false
            )
            val summary = repository.exportFolderTreeToUri(
                rootFolderId = rootFolderId,
                treeUri = treeUri,
                mode = mode,
                onProgress = { p ->
                    _operationProgress.value = PendingOperationProgress("Exportando carpetas…", p, cancellable = false)
                }
            )
            _operationProgress.value = null
            _events.emit(VaultEvent.ShowExportSummary(summary))
        }
    }

    fun requestAuthenticatedShare(item: MediaItemEntity) {
        viewModelScope.launch {
            _events.emit(
                VaultEvent.RequestAuthForAction(
                    title = "Autorizar compartir",
                    subtitle = "Verifica tu identidad antes de compartir '${item.originalName}'"
                ) {
                    viewModelScope.launch {
                        try {
                            val uri = repository.prepareShareUri(item)
                            if (uri != null) {
                                _events.emit(VaultEvent.LaunchShareIntent(uri, item.mimeType, item.originalName))
                            } else {
                                emitMessage("No se encontró el archivo cifrado", isError = true)
                            }
                        } catch (e: Exception) {
                            emitMessage(e.message ?: "Error al preparar archivo", isError = true)
                        }
                    }
                }
            )
        }
    }

    // ---------- Local Encrypted Backup & Restore ----------

    fun createBackup(destUri: Uri, password: String) {
        viewModelScope.launch {
            try {
                _operationProgress.value = PendingOperationProgress(
                    title = "Creando respaldo cifrado…",
                    progress = ImportProgress(0, 1, "Derivando clave PBKDF2…", 0.05f),
                    cancellable = false
                )
                val summary = repository.createEncryptedBackup(destUri, password) { p ->
                    _operationProgress.value = PendingOperationProgress("Creando respaldo cifrado…", p, cancellable = false)
                }
                _operationProgress.value = null
                _events.emit(VaultEvent.ShowBackupSummary(summary))
            } catch (e: Exception) {
                _operationProgress.value = null
                emitMessage(e.message ?: "Error al crear respaldo", isError = true)
            }
        }
    }

    fun restoreBackup(sourceUri: Uri, password: String) {
        viewModelScope.launch {
            try {
                _operationProgress.value = PendingOperationProgress(
                    title = "Restaurando respaldo cifrado…",
                    progress = ImportProgress(0, 1, "Verificando contraseña…", 0.05f),
                    cancellable = false
                )
                val summary = repository.restoreEncryptedBackup(sourceUri, password) { p ->
                    _operationProgress.value = PendingOperationProgress("Restaurando respaldo…", p, cancellable = false)
                }
                _operationProgress.value = null
                _events.emit(VaultEvent.ShowRestoreSummary(summary))
            } catch (e: Exception) {
                _operationProgress.value = null
                emitMessage(e.message ?: "Error al restaurar respaldo", isError = true)
            }
        }
    }

    fun emitMessage(text: String, isError: Boolean = false) {
        viewModelScope.launch { _events.emit(VaultEvent.Message(text, isError)) }
    }
}
