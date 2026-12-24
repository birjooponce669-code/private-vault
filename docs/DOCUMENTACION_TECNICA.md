# PRIVATE VAULT — Documentación Técnica

## 1. Arquitectura y Tecnologías
- **Plataforma:** Android nativo (Kotlin + Jetpack Compose + Material 3).
- **Mínimo SDK:** Android 7.0 (API 24) · **Target SDK:** 37.
- **ID de aplicación:** `com.aistudio.privatevault.pvxmtq`.
- **Base de datos local:** SQLite mediante **Room** (`private_vault_local.db`), con tablas indexadas para `folders`, `media_items` y `security_logs`.
- **Criptografía en reposo:** **AES-256-GCM por bloques (1 MiB)** con formato propietario `PVLT` v1:
  - Encabezado de 48 bytes con tamaño original, identificador aleatorio de archivo y conteo de bloques.
  - Cada bloque usa IV aleatorio de 12 bytes, etiqueta de autenticación GCM de 128 bits y AAD que enlaza identidad, índice y longitud del bloque.
  - Escritura atómica mediante archivo temporal (`.tmp`) y renombrado al finalizar.
  - Verificación de integridad **SHA-256** al importar, exportar y restaurar respaldos.
- **Custodia de claves:** **Android Keystore** (`AES/GCM/NoPadding`, 256 bits, no exportable).
- **Autenticación:** API oficial `androidx.biometric.BiometricPrompt` (huella digital y reconocimiento facial según compatibilidad) + PIN maestro de 4 a 6 dígitos y contraseña de respaldo derivados con **PBKDF2-HMAC-SHA256** (120 000 iteraciones) y sellados con Android Keystore.
- **Reproducción cifrada de video:** `EncryptedMediaDataSource` (`MediaDataSource`) descifra únicamente los bloques solicitados directamente en memoria RAM (caché LRU de 2 bloques). Ningún byte descifrado se escribe en disco.

## 2. Privacidad y Permisos
- **Sin permiso `INTERNET`:** Android bloquea a nivel de sistema cualquier envío de datos por red desde Private Vault.
- **Sin permisos amplios de almacenamiento:** No solicita `READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES` ni `READ_MEDIA_VIDEO`. Usa el selector oficial **Photo Picker** (`PickMultipleVisualMedia`) y **Storage Access Framework** (`OpenMultipleDocuments`, `OpenDocumentTree`).
- **Google Fotos:** Compatible mediante el selector oficial del sistema (si Google Fotos está habilitado como proveedor multimedia en la nube), `OpenMultipleDocuments` y el flujo nativo **Compartir -> Private Vault** (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`). No modifica ni elimina archivos en Google Fotos.
- **Protección de pantalla:** `FLAG_SECURE` habilitado por defecto para bloquear capturas de pantalla y ocultar el contenido en la vista de aplicaciones recientes.
- **Sin respaldo automático en nube del SO:** `android:allowBackup="false"` con reglas de exclusión estrictas en `backup_rules.xml` y `data_extraction_rules.xml`.

## 3. Respaldo y Restauración Local (`.pvaultbak`)
- Archivo local cifrado con contraseña del usuario (**PBKDF2-HMAC-SHA256** + **AES-256-GCM**).
- Conserva estructura completa de carpetas, subcarpetas, nombres originales, fechas, favoritos y hashes SHA-256.
- Protege contra desinstalaciones o cambio de dispositivo sin usar servidores externos.

## 4. Compilación e Instalación
```bash
# Compilar APK de depuración
./gradlew :app:assembleDebug

# Ejecutar pruebas unitarias y Robolectric
./gradlew :app:testDebugUnitTest
```
El APK generado se ubica en: `app/build/outputs/apk/debug/app-debug.apk`.
