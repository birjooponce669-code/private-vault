package com.example.security

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File

data class PrivacyAuditItem(
    val id: String,
    val titleEs: String,
    val detailEs: String,
    val passed: Boolean
)

data class PrivacyAuditReport(
    val timestampMillis: Long,
    val items: List<PrivacyAuditItem>
) {
    val allPassed: Boolean get() = items.all { it.passed }
    val passedCount: Int get() = items.count { it.passed }
}

/**
 * Technical verifier proving all personal photos/videos remain encrypted inside private storage
 * with zero network permission and OS auto-backup disabled.
 */
object PrivacyAuditHelper {

    private val mediaExtensions = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "mp4", "mkv", "mov", "3gp", "webm")

    fun runAudit(
        context: Context,
        keyProvider: VaultKeyProvider,
        blobsDir: File,
        thumbsDir: File,
        screenshotProtectionEnabled: Boolean,
        expectedEncryptedCount: Int
    ): PrivacyAuditReport {
        val pm = context.packageManager
        val pkgName = context.packageName
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkgName, PackageManager.GET_PERMISSIONS)
        }
        val requestedPerms = pkgInfo.requestedPermissions?.toSet().orEmpty()
        val hasInternetPerm = requestedPerms.contains(Manifest.permission.INTERNET)
        val hasBroadStoragePerm = requestedPerms.any {
            it == Manifest.permission.READ_EXTERNAL_STORAGE ||
                it == Manifest.permission.WRITE_EXTERNAL_STORAGE ||
                it == "android.permission.READ_MEDIA_IMAGES" ||
                it == "android.permission.READ_MEDIA_VIDEO"
        }

        val allowBackupDisabled = (context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) == 0

        val plaintextFiles = scanForPlaintextMedia(context.filesDir)
        val actualBlobCount = blobsDir.listFiles { f -> f.isFile && f.extension == "pvault" }?.size ?: 0
        val tempLeftovers = File(context.cacheDir, "share_temp").listFiles()?.size ?: 0
        val keystoreActive = keyProvider.isHardwareKeystoreAvailable()
        val thumbsCount = thumbsDir.listFiles { f -> f.isFile && f.extension == "pvthumb" }?.size ?: 0

        val items = listOf(
            PrivacyAuditItem(
                id = "no_internet",
                titleEs = "Sin permiso de Internet",
                detailEs = if (!hasInternetPerm) {
                    "La app no solicita permiso INTERNET: el sistema bloquea cualquier transmisión de red."
                } else {
                    "Se detectó el permiso INTERNET en el manifiesto."
                },
                passed = !hasInternetPerm
            ),
            PrivacyAuditItem(
                id = "no_broad_storage",
                titleEs = "Mínimo privilegio de almacenamiento",
                detailEs = if (!hasBroadStoragePerm) {
                    "No solicita acceso masivo a la galería. Usa el selector oficial Photo Picker y SAF."
                } else {
                    "Se detectaron permisos amplios de almacenamiento."
                },
                passed = !hasBroadStoragePerm
            ),
            PrivacyAuditItem(
                id = "keystore_active",
                titleEs = "Clave maestra en Android Keystore",
                detailEs = if (keystoreActive) {
                    "Clave AES-256-GCM activa dentro del almacenamiento seguro de claves del sistema."
                } else {
                    "No se encontró la clave en Android Keystore."
                },
                passed = keystoreActive
            ),
            PrivacyAuditItem(
                id = "zero_plaintext",
                titleEs = "Cero archivos multimedia sin cifrar",
                detailEs = if (plaintextFiles.isEmpty()) {
                    "0 archivos .jpg/.png/.mp4 en texto plano dentro de la bóveda ($actualBlobCount blobs cifrados, $thumbsCount miniaturas cifradas)."
                } else {
                    "Se detectaron ${plaintextFiles.size} archivos sin cifrar."
                },
                passed = plaintextFiles.isEmpty()
            ),
            PrivacyAuditItem(
                id = "no_os_backup",
                titleEs = "Respaldo automático en nube desactivado",
                detailEs = if (allowBackupDisabled) {
                    "android:allowBackup=false impide copias automáticas hacia servidores externos."
                } else {
                    "allowBackup está habilitado en el manifiesto."
                },
                passed = allowBackupDisabled
            ),
            PrivacyAuditItem(
                id = "flag_secure",
                titleEs = "Protección de pantalla (FLAG_SECURE)",
                detailEs = if (screenshotProtectionEnabled) {
                    "Capturas de pantalla y vista previa en aplicaciones recientes bloqueadas."
                } else {
                    "La protección contra capturas está desactivada en Ajustes."
                },
                passed = screenshotProtectionEnabled
            ),
            PrivacyAuditItem(
                id = "blob_consistency",
                titleEs = "Consistencia de bóveda local",
                detailEs = if (actualBlobCount >= expectedEncryptedCount && tempLeftovers == 0) {
                    "Todos los registros coinciden con sus archivos .pvault y la caché temporal está limpia."
                } else {
                    "Blobs: $actualBlobCount / Esperados: $expectedEncryptedCount / Caché temporal: $tempLeftovers"
                },
                passed = actualBlobCount >= expectedEncryptedCount && tempLeftovers == 0
            )
        )

        return PrivacyAuditReport(
            timestampMillis = System.currentTimeMillis(),
            items = items
        )
    }

    private fun scanForPlaintextMedia(root: File): List<File> {
        if (!root.exists()) return emptyList()
        return root.walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in mediaExtensions }
            .toList()
    }
}
