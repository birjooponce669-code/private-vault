package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FolderEntity
import com.example.data.MediaItemEntity
import com.example.data.SecurityLogEntity
import com.example.data.VaultMediaLoader
import com.example.data.VaultStorageManager
import com.example.security.AccentPalette
import com.example.security.AutoLockTimeout
import com.example.security.BiometricCapabilities
import com.example.security.PrivacyAuditReport
import com.example.security.SecuritySettingsState
import com.example.security.UnlockMethod
import com.example.ui.VaultDashboardStats
import com.example.ui.components.EncryptedThumbnail
import com.example.ui.components.PatternLockPad
import com.example.ui.components.VaultShieldEmblem
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.WarnAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SettingsSubPage {
    MAIN,
    STORAGE,
    BACKUP,
    TRASH,
    PRIVACY_AUDIT,
    ACTIVITY_LOG,
    APP_INFO
}

@Composable
fun SettingsScreen(
    securityState: SecuritySettingsState,
    biometricCaps: BiometricCapabilities,
    stats: VaultDashboardStats,
    folders: List<FolderEntity>,
    mediaItems: List<MediaItemEntity>,
    trashedFolders: List<FolderEntity>,
    trashedMedia: List<MediaItemEntity>,
    securityLogs: List<SecurityLogEntity>,
    auditReport: PrivacyAuditReport?,
    mediaLoader: VaultMediaLoader,
    onSetBiometric: (Boolean) -> Unit,
    onSetFacePreferred: (Boolean) -> Unit,
    onSetAutoLockBg: (Boolean) -> Unit,
    onSetAutoLockTimeout: (AutoLockTimeout) -> Unit,
    onSetScreenshotProtection: (Boolean) -> Unit,
    onSetTrashRetentionDays: (Int) -> Unit,
    onSetDarkMode: (Boolean) -> Unit,
    onSetAccentPalette: (AccentPalette) -> Unit,
    onUpdatePin: (String) -> Unit,
    onUpdatePattern: (List<Int>) -> Unit,
    onSetUnlockMethod: (UnlockMethod) -> Unit,
    onUpdateBackupPassword: (String) -> Unit,
    onLockNow: () -> Unit,
    onRequestCreateBackup: (password: String) -> Unit,
    onRequestRestoreBackup: (password: String) -> Unit,
    onRestoreMedia: (List<String>) -> Unit,
    onDeleteMediaPermanently: (List<String>) -> Unit,
    onRestoreFolder: (String) -> Unit,
    onDeleteFolderPermanently: (String) -> Unit,
    onEmptyTrash: () -> Unit,
    onRunPrivacyAudit: () -> Unit,
    onClearLogs: () -> Unit
) {
    var subPage by remember { mutableStateOf(SettingsSubPage.MAIN) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var showChangePatternDialog by remember { mutableStateOf(false) }
    var showBackupPwDialog by remember { mutableStateOf(false) }
    var showTimeoutDialog by remember { mutableStateOf(false) }
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }

    if (subPage != SettingsSubPage.MAIN) {
        BackHandler { subPage = SettingsSubPage.MAIN }
    }

    when (subPage) {
        SettingsSubPage.MAIN -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text("Configuración", style = MaterialTheme.typography.headlineMedium)
                }

                // Security section
                item { SettingsSectionTitle("Acceso y seguridad") }
                item {
                    SettingsCard {
                        SettingsSwitchRow(
                            icon = Icons.Default.Fingerprint,
                            iconTint = ElectricBlue,
                            title = "Huella digital / Biometría",
                            subtitle = biometricCaps.statusMessageEs,
                            checked = securityState.biometricEnabled && biometricCaps.isAvailable,
                            enabled = biometricCaps.isAvailable,
                            onCheckedChange = onSetBiometric
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsSwitchRow(
                            icon = Icons.Default.Face,
                            iconTint = CyanGlow,
                            title = "Preferir reconocimiento facial",
                            subtitle = if (biometricCaps.hasFaceHardware) "Compatible en este dispositivo" else "Usa el método biométrico disponible del sistema",
                            checked = securityState.faceRecognitionPreferred,
                            enabled = securityState.biometricEnabled && biometricCaps.isAvailable,
                            onCheckedChange = onSetFacePreferred
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.Lock,
                            iconTint = ElectricBlue,
                            title = "PIN de seguridad",
                            subtitle = if (securityState.isPinConfigured) {
                                "Actual: ${securityState.pinLength} dígitos · Tocar para cambiar"
                            } else {
                                "No configurado · Tocar para crear PIN de 4-6 dígitos"
                            },
                            onClick = { showChangePinDialog = true }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.GridOn,
                            iconTint = CyanGlow,
                            title = "Patrón de desbloqueo (4+ puntos)",
                            subtitle = if (securityState.isPatternConfigured) {
                                "Configurado · Tocar para cambiar patrón"
                            } else {
                                "No configurado · Tocar para crear patrón táctil"
                            },
                            onClick = { showChangePatternDialog = true },
                            testTag = "settings_pattern_row"
                        )
                        if (securityState.isPinConfigured && securityState.isPatternConfigured) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Preferir:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FilterChip(
                                    selected = securityState.unlockMethod == UnlockMethod.PIN,
                                    onClick = { onSetUnlockMethod(UnlockMethod.PIN) },
                                    label = { Text("PIN") }
                                )
                                FilterChip(
                                    selected = securityState.unlockMethod == UnlockMethod.PATTERN,
                                    onClick = { onSetUnlockMethod(UnlockMethod.PATTERN) },
                                    label = { Text("Patrón") }
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.Key,
                            iconTint = SafeEmerald,
                            title = "Contraseña de respaldo",
                            subtitle = if (securityState.hasBackupPassword) "Configurada · Tocar para actualizar" else "No configurada",
                            onClick = { showBackupPwDialog = true }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsSwitchRow(
                            icon = Icons.Default.Security,
                            iconTint = WarnAmber,
                            title = "Bloqueo automático",
                            subtitle = "Bloquear al salir o minimizar Private Vault",
                            checked = securityState.autoLockOnBackground,
                            onCheckedChange = onSetAutoLockBg
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.Timer,
                            iconTint = CyanGlow,
                            title = "Tiempo de bloqueo",
                            subtitle = securityState.autoLockTimeout.labelEs,
                            onClick = { showTimeoutDialog = true }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsSwitchRow(
                            icon = Icons.Default.ScreenshotMonitor,
                            iconTint = SafeEmerald,
                            title = "Bloquear capturas y recientes",
                            subtitle = "Activa FLAG_SECURE para ocultar contenido en apps recientes",
                            checked = securityState.screenshotProtectionEnabled,
                            onCheckedChange = onSetScreenshotProtection
                        )
                    }
                }

                // Data, Storage & Recovery
                item { SettingsSectionTitle("Almacenamiento y recuperación") }
                item {
                    SettingsCard {
                        SettingsActionRow(
                            icon = Icons.Default.Storage,
                            iconTint = ElectricBlue,
                            title = "Control de almacenamiento",
                            subtitle = "Ocupado por la bóveda: ${VaultStorageManager.formatBytes(stats.storageStats.vaultUsedBytes)}",
                            onClick = { subPage = SettingsSubPage.STORAGE }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.Backup,
                            iconTint = SafeEmerald,
                            title = "Respaldo y restauración local",
                            subtitle = "Copias cifradas sin nube (.pvaultbak)",
                            onClick = { subPage = SettingsSubPage.BACKUP },
                            testTag = "settings_backup_row"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.DeleteOutline,
                            iconTint = DangerCrimson,
                            title = "Papelera de reciclaje",
                            subtitle = "${stats.trashCount} elemento(s) · Retención: ${securityState.trashRetentionDays} días",
                            onClick = { subPage = SettingsSubPage.TRASH },
                            testTag = "settings_trash_row"
                        )
                    }
                }

                // Appearance
                item { SettingsSectionTitle("Apariencia") }
                item {
                    SettingsCard {
                        SettingsSwitchRow(
                            icon = Icons.Default.DarkMode,
                            iconTint = ElectricBlue,
                            title = "Modo oscuro",
                            subtitle = "Fondo negro y gris grafito predeterminado",
                            checked = securityState.darkModeEnabled,
                            onCheckedChange = onSetDarkMode
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Palette, null, tint = MaterialTheme.colorScheme.primary)
                                Text("Color de acento", style = MaterialTheme.typography.titleSmall)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AccentPalette.entries.forEach { palette ->
                                    FilterChip(
                                        selected = securityState.accentPalette == palette,
                                        onClick = { onSetAccentPalette(palette) },
                                        label = { Text(palette.labelEs.substringBefore(" "), maxLines = 1) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Privacy Verification & Logs
                item { SettingsSectionTitle("Auditoría e información") }
                item {
                    SettingsCard {
                        SettingsActionRow(
                            icon = Icons.Default.VerifiedUser,
                            iconTint = SafeEmerald,
                            title = "Verificación técnica de privacidad",
                            subtitle = "Comprueba cero red, cero texto plano y Keystore activo",
                            onClick = {
                                onRunPrivacyAudit()
                                subPage = SettingsSubPage.PRIVACY_AUDIT
                            },
                            testTag = "settings_audit_row"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.History,
                            iconTint = CyanGlow,
                            title = "Actividad de seguridad",
                            subtitle = "${securityLogs.size} eventos registrados localmente",
                            onClick = { subPage = SettingsSubPage.ACTIVITY_LOG }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.Info,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            title = "Información de Private Vault",
                            subtitle = "Versión 1.0 · Cifrado AES-256-GCM",
                            onClick = { subPage = SettingsSubPage.APP_INFO }
                        )
                    }
                }

                item {
                    OutlinedButton(
                        onClick = onLockNow,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(Icons.Default.Lock, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Bloquear bóveda ahora")
                    }
                }
            }
        }

        SettingsSubPage.STORAGE -> StorageSubScreen(
            stats = stats,
            folders = folders,
            mediaItems = mediaItems,
            onBack = { subPage = SettingsSubPage.MAIN }
        )

        SettingsSubPage.BACKUP -> BackupSubScreen(
            onBack = { subPage = SettingsSubPage.MAIN },
            onRequestCreateBackup = onRequestCreateBackup,
            onRequestRestoreBackup = onRequestRestoreBackup
        )

        SettingsSubPage.TRASH -> TrashSubScreen(
            retentionDays = securityState.trashRetentionDays,
            trashedFolders = trashedFolders,
            trashedMedia = trashedMedia,
            mediaLoader = mediaLoader,
            onBack = { subPage = SettingsSubPage.MAIN },
            onChangeRetention = onSetTrashRetentionDays,
            onRestoreMedia = onRestoreMedia,
            onDeleteMediaPermanently = onDeleteMediaPermanently,
            onRestoreFolder = onRestoreFolder,
            onDeleteFolderPermanently = onDeleteFolderPermanently,
            onRequestEmptyTrash = { showEmptyTrashConfirm = true }
        )

        SettingsSubPage.PRIVACY_AUDIT -> PrivacyAuditSubScreen(
            report = auditReport,
            onBack = { subPage = SettingsSubPage.MAIN },
            onRerun = onRunPrivacyAudit
        )

        SettingsSubPage.ACTIVITY_LOG -> ActivityLogSubScreen(
            logs = securityLogs,
            onBack = { subPage = SettingsSubPage.MAIN },
            onClear = onClearLogs
        )

        SettingsSubPage.APP_INFO -> AppInfoSubScreen(
            onBack = { subPage = SettingsSubPage.MAIN }
        )
    }

    if (showChangePinDialog) {
        ChangePinDialog(
            onDismiss = { showChangePinDialog = false },
            onSave = { newPin ->
                showChangePinDialog = false
                onUpdatePin(newPin)
            }
        )
    }

    if (showChangePatternDialog) {
        ChangePatternDialog(
            onDismiss = { showChangePatternDialog = false },
            onSave = { nodes ->
                showChangePatternDialog = false
                onUpdatePattern(nodes)
            }
        )
    }

    if (showBackupPwDialog) {
        ChangeBackupPasswordDialog(
            onDismiss = { showBackupPwDialog = false },
            onSave = { pw ->
                showBackupPwDialog = false
                onUpdateBackupPassword(pw)
            }
        )
    }

    if (showTimeoutDialog) {
        AlertDialog(
            onDismissRequest = { showTimeoutDialog = false },
            title = { Text("Tiempo de bloqueo automático") },
            text = {
                Column {
                    AutoLockTimeout.entries.forEach { t ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSetAutoLockTimeout(t)
                                    showTimeoutDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(t.labelEs, style = MaterialTheme.typography.bodyLarge)
                            if (securityState.autoLockTimeout == t) {
                                Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTimeoutDialog = false }) { Text("Cerrar") }
            }
        )
    }

    if (showEmptyTrashConfirm) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashConfirm = false },
            title = { Text("Vaciar papelera definitivamente") },
            text = { Text("Esta acción eliminará de forma irreversible todos los archivos y carpetas cifrados que están en la papelera.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = DangerCrimson),
                    onClick = {
                        showEmptyTrashConfirm = false
                        onEmptyTrash()
                    }
                ) {
                    Text("Eliminar todo")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashConfirm = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun StorageSubScreen(
    stats: VaultDashboardStats,
    folders: List<FolderEntity>,
    mediaItems: List<MediaItemEntity>,
    onBack: () -> Unit
) {
    val s = stats.storageStats
    val folderSizes = remember(folders, mediaItems) {
        val direct = mediaItems.groupBy { it.folderId }.mapValues { (_, list) -> list.sumOf { it.encryptedSizeBytes } to list.size }
        folders.map { f ->
            val info = direct[f.id] ?: (0L to 0)
            Triple(f, info.first, info.second)
        }.sortedByDescending { it.second }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubPageTopBar("Control de almacenamiento", onBack)
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SettingsCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Resumen del teléfono", style = MaterialTheme.typography.titleMedium)
                        MetricBarRow("Capacidad total", VaultStorageManager.formatBytes(s.totalDeviceBytes), 1f, MaterialTheme.colorScheme.outline)
                        MetricBarRow(
                            "Espacio disponible",
                            VaultStorageManager.formatBytes(s.availableDeviceBytes),
                            if (s.totalDeviceBytes > 0) s.availableDeviceBytes.toFloat() / s.totalDeviceBytes else 0f,
                            if (s.isLowSpace) WarnAmber else SafeEmerald
                        )
                        MetricBarRow(
                            "Private Vault (cifrado)",
                            VaultStorageManager.formatBytes(s.vaultUsedBytes),
                            s.vaultFractionOfDevice.coerceAtLeast(if (s.vaultUsedBytes > 0) 0.02f else 0f),
                            MaterialTheme.colorScheme.primary
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        MetricPlainRow("Fotografías (${stats.photoCount})", VaultStorageManager.formatBytes(s.photosEncryptedBytes))
                        MetricPlainRow("Videos (${stats.videoCount})", VaultStorageManager.formatBytes(s.videosEncryptedBytes))
                        MetricPlainRow("Miniaturas cifradas", VaultStorageManager.formatBytes(s.thumbnailsEncryptedBytes))
                        MetricPlainRow("Base de datos SQLite", VaultStorageManager.formatBytes(s.metadataBytes))
                        if (s.isLowSpace) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Warning, null, tint = WarnAmber, modifier = Modifier.size(18.dp))
                                Text("Atención: queda menos de 500 MB libres en el dispositivo.", color = WarnAmber, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            item { SettingsSectionTitle("Tamaño por carpeta") }
            items(folderSizes, key = { it.first.id }) { (folder, bytes, count) ->
                SettingsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(folder.logicalPath, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("$count archivos", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            VaultStorageManager.formatBytes(bytes),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupSubScreen(
    onBack: () -> Unit,
    onRequestCreateBackup: (password: String) -> Unit,
    onRequestRestoreBackup: (password: String) -> Unit
) {
    var backupPassword by remember { mutableStateOf("") }
    var restorePassword by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        SubPageTopBar("Respaldo y restauración local", onBack)
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = WarnAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, WarnAmber.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Default.Warning, null, tint = WarnAmber, modifier = Modifier.size(20.dp))
                        Text(
                            "Importante: los archivos cifrados dentro del espacio privado de Private Vault se eliminan si desinstalas la app. Crea un respaldo local cifrado (.pvaultbak) antes de desinstalar o cambiar de teléfono.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            item {
                SettingsCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Crear respaldo cifrado", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Incluye tus carpetas, subcarpetas, fotografías y videos cifrados con PBKDF2-SHA256 + AES-256-GCM. No utiliza nube.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = backupPassword,
                            onValueChange = { backupPassword = it; errorMsg = null },
                            label = { Text("Contraseña para proteger el respaldo (mín. 6)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                if (backupPassword.length < 6) {
                                    errorMsg = "Usa al menos 6 caracteres para proteger el respaldo"
                                } else {
                                    onRequestCreateBackup(backupPassword)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Backup, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Elegir destino y crear respaldo")
                        }
                    }
                }
            }

            item {
                SettingsCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Restaurar respaldo cifrado", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Selecciona un archivo .pvaultbak guardado en tu teléfono. Verificaremos la integridad SHA-256 de cada archivo antes de importarlo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = restorePassword,
                            onValueChange = { restorePassword = it; errorMsg = null },
                            label = { Text("Contraseña del respaldo") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = {
                                if (restorePassword.length < 6) {
                                    errorMsg = "Ingresa la contraseña del respaldo"
                                } else {
                                    onRequestRestoreBackup(restorePassword)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Restore, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Seleccionar respaldo y restaurar")
                        }
                    }
                }
            }

            errorMsg?.let { err ->
                item { Text(err, color = DangerCrimson, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
private fun TrashSubScreen(
    retentionDays: Int,
    trashedFolders: List<FolderEntity>,
    trashedMedia: List<MediaItemEntity>,
    mediaLoader: VaultMediaLoader,
    onBack: () -> Unit,
    onChangeRetention: (Int) -> Unit,
    onRestoreMedia: (List<String>) -> Unit,
    onDeleteMediaPermanently: (List<String>) -> Unit,
    onRestoreFolder: (String) -> Unit,
    onDeleteFolderPermanently: (String) -> Unit,
    onRequestEmptyTrash: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("es")) }
    var confirmDeleteMedia by remember { mutableStateOf<MediaItemEntity?>(null) }
    var confirmDeleteFolder by remember { mutableStateOf<FolderEntity?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        SubPageTopBar(
            title = "Papelera de reciclaje",
            onBack = onBack,
            trailing = {
                if (trashedFolders.isNotEmpty() || trashedMedia.isNotEmpty()) {
                    TextButton(onClick = onRequestEmptyTrash) {
                        Text("Vaciar", color = DangerCrimson)
                    }
                }
            }
        )

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Tiempo de permanencia antes de borrado automático:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(7, 15, 30, 60, 90).forEach { days ->
                            FilterChip(
                                selected = retentionDays == days,
                                onClick = { onChangeRetention(days) },
                                label = { Text("${days}d") }
                            )
                        }
                    }
                }
            }

            if (trashedFolders.isEmpty() && trashedMedia.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.DeleteOutline, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(36.dp))
                            Text("La papelera está vacía", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }

            if (trashedFolders.isNotEmpty()) {
                item { SettingsSectionTitle("Carpetas eliminadas (${trashedFolders.size})") }
                items(trashedFolders, key = { it.id }) { folder ->
                    SettingsCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(folder.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Eliminada: ${folder.trashedAt?.let { dateFormat.format(Date(it)) } ?: "-"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onRestoreFolder(folder.id) }) {
                                Icon(Icons.Default.Restore, "Restaurar", tint = SafeEmerald)
                            }
                            IconButton(onClick = { confirmDeleteFolder = folder }) {
                                Icon(Icons.Default.DeleteForever, "Eliminar definitivamente", tint = DangerCrimson)
                            }
                        }
                    }
                }
            }

            if (trashedMedia.isNotEmpty()) {
                item { SettingsSectionTitle("Archivos eliminados (${trashedMedia.size})") }
                items(trashedMedia, key = { it.id }) { item ->
                    SettingsCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            EncryptedThumbnail(item, mediaLoader, modifier = Modifier.size(52.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.originalName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "Eliminado: ${item.trashedAt?.let { dateFormat.format(Date(it)) } ?: "-"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onRestoreMedia(listOf(item.id)) }) {
                                Icon(Icons.Default.Restore, "Restaurar", tint = SafeEmerald)
                            }
                            IconButton(onClick = { confirmDeleteMedia = item }) {
                                Icon(Icons.Default.DeleteForever, "Eliminar definitivamente", tint = DangerCrimson)
                            }
                        }
                    }
                }
            }
        }
    }

    confirmDeleteMedia?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmDeleteMedia = null },
            title = { Text("Eliminar definitivamente") },
            text = { Text("¿Seguro que deseas eliminar '${item.originalName}' de forma permanente? No se podrá recuperar.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = DangerCrimson),
                    onClick = {
                        confirmDeleteMedia = null
                        onDeleteMediaPermanently(listOf(item.id))
                    }
                ) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteMedia = null }) { Text("Cancelar") } }
        )
    }

    confirmDeleteFolder?.let { folder ->
        AlertDialog(
            onDismissRequest = { confirmDeleteFolder = null },
            title = { Text("Eliminar carpeta definitivamente") },
            text = { Text("¿Seguro que deseas eliminar '${folder.name}' y todo su contenido cifrado para siempre?") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = DangerCrimson),
                    onClick = {
                        confirmDeleteFolder = null
                        onDeleteFolderPermanently(folder.id)
                    }
                ) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteFolder = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun PrivacyAuditSubScreen(
    report: PrivacyAuditReport?,
    onBack: () -> Unit,
    onRerun: () -> Unit
) {
    LaunchedEffect(Unit) { if (report == null) onRerun() }

    Column(modifier = Modifier.fillMaxSize()) {
        SubPageTopBar("Verificación de privacidad", onBack)
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (report != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (report.allPassed) SafeEmerald.copy(alpha = 0.14f) else WarnAmber.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                if (report.allPassed) Icons.Default.VerifiedUser else Icons.Default.Warning,
                                null,
                                tint = if (report.allPassed) SafeEmerald else WarnAmber,
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Text(
                                    "${report.passedCount} / ${report.items.size} controles superados",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    "Verificación en vivo sobre el almacenamiento, manifiesto y Keystore.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                items(report.items, key = { it.id }) { check ->
                    SettingsCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                if (check.passed) Icons.Default.CheckCircle else Icons.Default.Error,
                                null,
                                tint = if (check.passed) SafeEmerald else DangerCrimson,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(check.titleEs, style = MaterialTheme.typography.titleSmall)
                                Text(check.detailEs, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            item {
                Button(onClick = onRerun, modifier = Modifier.fillMaxWidth()) {
                    Text("Ejecutar verificación nuevamente")
                }
            }
        }
    }
}

@Composable
private fun ActivityLogSubScreen(
    logs: List<SecurityLogEntity>,
    onBack: () -> Unit,
    onClear: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM, HH:mm:ss", Locale.forLanguageTag("es")) }

    Column(modifier = Modifier.fillMaxSize()) {
        SubPageTopBar(
            title = "Actividad de seguridad",
            onBack = onBack,
            trailing = {
                if (logs.isNotEmpty()) {
                    TextButton(onClick = onClear) { Text("Limpiar") }
                }
            }
        )
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (logs.isEmpty()) {
                item {
                    Text(
                        "No hay eventos registrados todavía.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
            items(logs, key = { it.id }) { log ->
                SettingsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (log.isWarning) WarnAmber else ElectricBlue)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(log.description, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${log.eventType} · ${dateFormat.format(Date(log.timestamp))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppInfoSubScreen(onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        SubPageTopBar("Información", onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            VaultShieldEmblem(size = 80.dp)
            Text("PRIVATE VAULT", style = MaterialTheme.typography.headlineMedium)
            Text("Versión 1.0 · Edición Android Segura", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(8.dp))
            SettingsCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricPlainRow("Cifrado en reposo", "AES-256-GCM por bloques")
                    MetricPlainRow("Custodia de claves", "Android Keystore")
                    MetricPlainRow("Derivación de contraseñas", "PBKDF2-HMAC-SHA256")
                    MetricPlainRow("Base de datos", "SQLite (Room local)")
                    MetricPlainRow("Permiso de red", "Desactivado")
                    MetricPlainRow("Publicidad / Analíticas", "Ninguna")
                }
            }
        }
    }
}

@Composable
private fun SubPageTopBar(
    title: String,
    onBack: () -> Unit,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Regresar")
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f)
        )
        trailing()
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column { content() }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, null, tint = iconTint, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, null, tint = iconTint, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MetricBarRow(label: String, value: String, fraction: Float, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(value, style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily))
        }
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
    }
}

@Composable
private fun MetricPlainRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily))
    }
}

@Composable
private fun ChangePinDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cambiar PIN de seguridad") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pin1,
                    onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) { pin1 = it; error = null } },
                    label = { Text("Nuevo PIN (4 a 6 dígitos)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
                OutlinedTextField(
                    value = pin2,
                    onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) { pin2 = it; error = null } },
                    label = { Text("Confirmar PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
                error?.let { Text(it, color = DangerCrimson, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        pin1.length !in 4..6 -> error = "El PIN debe tener entre 4 y 6 dígitos"
                        pin1 != pin2 -> error = "Los PIN no coinciden"
                        else -> onSave(pin1)
                    }
                }
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun ChangeBackupPasswordDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var pw1 by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Contraseña de respaldo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pw1,
                    onValueChange = { pw1 = it; error = null },
                    label = { Text("Nueva contraseña (mín. 6)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
                OutlinedTextField(
                    value = pw2,
                    onValueChange = { pw2 = it; error = null },
                    label = { Text("Confirmar contraseña") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
                error?.let { Text(it, color = DangerCrimson, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        pw1.length < 6 -> error = "Mínimo 6 caracteres"
                        pw1 != pw2 -> error = "Las contraseñas no coinciden"
                        else -> onSave(pw1)
                    }
                }
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun ChangePatternDialog(
    onDismiss: () -> Unit,
    onSave: (List<Int>) -> Unit
) {
    var first by remember { mutableStateOf<List<Int>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (first == null) "Nuevo patrón (mín. 4 puntos)" else "Confirmar patrón") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (first == null) "Conecta al menos 4 puntos en la cuadrícula." else "Dibuja nuevamente el mismo patrón para guardarlo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PatternLockPad(
                    isError = error != null,
                    onPatternComplete = { nodes ->
                        val pending = first
                        if (pending == null) {
                            if (nodes.size < 4) {
                                error = "Conecta al menos 4 puntos"
                            } else {
                                first = nodes
                                error = null
                            }
                        } else {
                            if (nodes == pending) {
                                onSave(nodes)
                            } else {
                                error = "Los patrones no coinciden. Inténtalo de nuevo."
                            }
                        }
                    }
                )
                error?.let { Text(it, color = DangerCrimson, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {},
        dismissButton = {
            if (first != null) {
                TextButton(onClick = { first = null; error = null }) { Text("Reiniciar") }
            }
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

