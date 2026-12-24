package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.security.BiometricCapabilities
import com.example.security.SecuritySettingsState
import com.example.security.UnlockMethod
import com.example.ui.components.NumericPinPad
import com.example.ui.components.PatternLockPad
import com.example.ui.components.VaultShieldEmblem
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.WarnAmber

@Composable
fun LockScreen(
    securityState: SecuritySettingsState,
    biometricCaps: BiometricCapabilities,
    lockoutRemainingSec: Long,
    onSetupComplete: (pin: String?, pattern: List<Int>?, unlockMethod: UnlockMethod, backupPassword: String?, enableBiometric: Boolean) -> Unit,
    onAttemptPinUnlock: (String) -> Boolean,
    onAttemptPatternUnlock: (List<Int>) -> Boolean,
    onAttemptBackupPasswordUnlock: (String) -> Boolean,
    onRequestBiometricPrompt: () -> Unit
) {
    val primaryGlow = MaterialTheme.colorScheme.primary
    val bgColor = MaterialTheme.colorScheme.background

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryGlow.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.16f),
                        radius = size.width * 0.85f
                    )
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        if (!securityState.isVaultConfigured) {
            VaultSetupContent(
                biometricCaps = biometricCaps,
                onComplete = onSetupComplete
            )
        } else {
            VaultUnlockContent(
                securityState = securityState,
                biometricCaps = biometricCaps,
                lockoutRemainingSec = lockoutRemainingSec,
                onAttemptPinUnlock = onAttemptPinUnlock,
                onAttemptPatternUnlock = onAttemptPatternUnlock,
                onAttemptBackupPasswordUnlock = onAttemptBackupPasswordUnlock,
                onRequestBiometricPrompt = onRequestBiometricPrompt
            )
        }
    }
}

@Composable
private fun VaultSetupContent(
    biometricCaps: BiometricCapabilities,
    onComplete: (pin: String?, pattern: List<Int>?, unlockMethod: UnlockMethod, backupPassword: String?, enableBiometric: Boolean) -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    var chosenMethod by remember { mutableStateOf(UnlockMethod.PIN) }
    var chosenLength by remember { mutableIntStateOf(4) }
    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var firstPattern by remember { mutableStateOf<List<Int>>(emptyList()) }
    var backupPassword by remember { mutableStateOf("") }
    var enableBiometric by remember { mutableStateOf(biometricCaps.isAvailable) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .widthIn(max = 460.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        VaultShieldEmblem(size = 76.dp)

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "PRIVATE VAULT",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = when {
                    step == 0 && chosenMethod == UnlockMethod.PIN -> "Crea tu PIN de seguridad (4 a 6 dígitos)"
                    step == 0 -> "Dibuja tu patrón de desbloqueo (mínimo 4 puntos)"
                    step == 1 && chosenMethod == UnlockMethod.PIN -> "Confirma tu PIN para activar el cifrado AES-256-GCM"
                    step == 1 -> "Dibuja nuevamente el mismo patrón para confirmarlo"
                    else -> "Configura tu contraseña de respaldo y huella digital"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        if (step == 0) {
            // Choose between PIN or tactile 4+ point pattern
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = chosenMethod == UnlockMethod.PIN,
                    onClick = {
                        chosenMethod = UnlockMethod.PIN
                        firstPin = ""
                        firstPattern = emptyList()
                        errorMsg = null
                    },
                    label = { Text("PIN numérico") },
                    leadingIcon = { Icon(Icons.Default.Pin, null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("setup_choose_pin")
                )
                FilterChip(
                    selected = chosenMethod == UnlockMethod.PATTERN,
                    onClick = {
                        chosenMethod = UnlockMethod.PATTERN
                        firstPin = ""
                        firstPattern = emptyList()
                        errorMsg = null
                    },
                    label = { Text("Patrón 4+ puntos") },
                    leadingIcon = { Icon(Icons.Default.GridOn, null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("setup_choose_pattern")
                )
            }

            if (chosenMethod == UnlockMethod.PIN) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(4, 5, 6).forEach { len ->
                        FilterChip(
                            selected = chosenLength == len,
                            onClick = {
                                chosenLength = len
                                firstPin = ""
                                errorMsg = null
                            },
                            label = { Text("$len dígitos") }
                        )
                    }
                }
                NumericPinPad(
                    pinValue = firstPin,
                    maxLength = chosenLength,
                    onDigit = {
                        errorMsg = null
                        val next = firstPin + it
                        firstPin = next
                        if (next.length == chosenLength) step = 1
                    },
                    onBackspace = { if (firstPin.isNotEmpty()) firstPin = firstPin.dropLast(1) }
                )
            } else {
                PatternLockPad(
                    isError = errorMsg != null,
                    onPatternComplete = { nodes ->
                        if (nodes.size < 4) {
                            errorMsg = "Conecta al menos 4 puntos para crear tu patrón."
                        } else {
                            errorMsg = null
                            firstPattern = nodes
                            step = 1
                        }
                    }
                )
            }
        } else if (step == 1) {
            if (chosenMethod == UnlockMethod.PIN) {
                NumericPinPad(
                    pinValue = confirmPin,
                    maxLength = chosenLength,
                    onDigit = {
                        errorMsg = null
                        val next = confirmPin + it
                        confirmPin = next
                        if (next.length == chosenLength) {
                            if (next == firstPin) {
                                step = 2
                            } else {
                                errorMsg = "Los PIN no coinciden. Inténtalo de nuevo."
                                confirmPin = ""
                            }
                        }
                    },
                    onBackspace = { if (confirmPin.isNotEmpty()) confirmPin = confirmPin.dropLast(1) }
                )
            } else {
                PatternLockPad(
                    isError = errorMsg != null,
                    onPatternComplete = { nodes ->
                        if (nodes == firstPattern) {
                            errorMsg = null
                            step = 2
                        } else {
                            errorMsg = "Los patrones no coinciden. Dibújalo nuevamente."
                        }
                    }
                )
            }
            TextButton(onClick = {
                step = 0
                firstPin = ""
                confirmPin = ""
                firstPattern = emptyList()
                errorMsg = null
            }) {
                Text(if (chosenMethod == UnlockMethod.PIN) "Cambiar PIN" else "Redibujar patrón")
            }
        } else {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = backupPassword,
                        onValueChange = { backupPassword = it; errorMsg = null },
                        label = { Text("Contraseña de respaldo (mín. 6 caracteres)") },
                        supportingText = { Text("Sirve para recuperar el acceso si olvidas tu PIN o patrón.") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        leadingIcon = { Icon(Icons.Default.Key, null) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_backup_password_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Huella digital / Reconocimiento facial", style = MaterialTheme.typography.titleSmall)
                            Text(
                                biometricCaps.statusMessageEs,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = enableBiometric && biometricCaps.isAvailable,
                            onCheckedChange = { enableBiometric = it },
                            enabled = biometricCaps.isAvailable
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            "Almacenamiento 100% local · Cifrado AES-256-GCM · Sin nube",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }

            Button(
                onClick = {
                    if (backupPassword.isNotEmpty() && backupPassword.length < 6) {
                        errorMsg = "La contraseña de respaldo debe tener al menos 6 caracteres"
                    } else {
                        onComplete(
                            if (chosenMethod == UnlockMethod.PIN) firstPin else null,
                            if (chosenMethod == UnlockMethod.PATTERN) firstPattern else null,
                            chosenMethod,
                            backupPassword.ifBlank { null },
                            enableBiometric && biometricCaps.isAvailable
                        )
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("activate_vault_button")
            ) {
                Icon(Icons.Default.Shield, null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text("Activar Private Vault", style = MaterialTheme.typography.labelLarge)
            }
        }

        AnimatedVisibility(visible = errorMsg != null) {
            Text(
                text = errorMsg.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = DangerCrimson,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun VaultUnlockContent(
    securityState: SecuritySettingsState,
    biometricCaps: BiometricCapabilities,
    lockoutRemainingSec: Long,
    onAttemptPinUnlock: (String) -> Boolean,
    onAttemptPatternUnlock: (List<Int>) -> Boolean,
    onAttemptBackupPasswordUnlock: (String) -> Boolean,
    onRequestBiometricPrompt: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var useBackupPassword by remember { mutableStateOf(false) }
    var activeMethod by remember(securityState.unlockMethod) { mutableStateOf(securityState.unlockMethod) }
    var backupPassword by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val canBio = securityState.biometricEnabled && biometricCaps.isAvailable && lockoutRemainingSec == 0L

    LaunchedEffect(Unit) {
        if (canBio) {
            onRequestBiometricPrompt()
        }
    }

    Column(
        modifier = Modifier
            .widthIn(max = 460.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            VaultShieldEmblem(size = 82.dp)
            Text(
                text = "PRIVATE VAULT",
                style = MaterialTheme.typography.headlineLarge
            )
            Text(
                text = when {
                    lockoutRemainingSec > 0L -> "Bóveda bloqueada temporalmente"
                    useBackupPassword -> "Ingresa tu contraseña de respaldo"
                    activeMethod == UnlockMethod.PATTERN -> "Dibuja tu patrón de desbloqueo"
                    else -> "Ingresa tu PIN de ${securityState.pinLength} dígitos"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (lockoutRemainingSec > 0L) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = WarnAmber.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "Espera ${lockoutRemainingSec}s antes de reintentar",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        color = WarnAmber,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            if (securityState.isPinConfigured && securityState.isPatternConfigured && !useBackupPassword) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = activeMethod == UnlockMethod.PIN,
                        onClick = { activeMethod = UnlockMethod.PIN; pin = ""; errorMsg = null },
                        label = { Text("PIN") }
                    )
                    FilterChip(
                        selected = activeMethod == UnlockMethod.PATTERN,
                        onClick = { activeMethod = UnlockMethod.PATTERN; pin = ""; errorMsg = null },
                        label = { Text("Patrón") }
                    )
                }
            }
        }

        if (useBackupPassword) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = backupPassword,
                    onValueChange = { backupPassword = it; errorMsg = null },
                    label = { Text("Contraseña de respaldo") },
                    singleLine = true,
                    enabled = lockoutRemainingSec == 0L,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (!onAttemptBackupPasswordUnlock(backupPassword)) {
                            errorMsg = "Contraseña incorrecta"
                            backupPassword = ""
                        }
                    },
                    enabled = backupPassword.isNotEmpty() && lockoutRemainingSec == 0L,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text("Desbloquear")
                }
                OutlinedButton(
                    onClick = { useBackupPassword = false; errorMsg = null },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(if (activeMethod == UnlockMethod.PATTERN) "Volver al patrón" else "Volver al PIN")
                }
            }
        } else if (activeMethod == UnlockMethod.PATTERN) {
            PatternLockPad(
                enabled = lockoutRemainingSec == 0L,
                isError = errorMsg != null,
                onPatternComplete = { nodes ->
                    if (nodes.size < 4) {
                        errorMsg = "Conecta al menos 4 puntos."
                    } else if (!onAttemptPatternUnlock(nodes)) {
                        errorMsg = "Patrón incorrecto. Inténtalo nuevamente."
                    } else {
                        errorMsg = null
                    }
                }
            )
        } else {
            NumericPinPad(
                pinValue = pin,
                maxLength = securityState.pinLength,
                enabled = lockoutRemainingSec == 0L,
                showBiometricButton = canBio,
                onBiometricClick = onRequestBiometricPrompt,
                onDigit = { digit ->
                    errorMsg = null
                    val next = pin + digit
                    pin = next
                    if (next.length == securityState.pinLength) {
                        val ok = onAttemptPinUnlock(next)
                        if (!ok) {
                            errorMsg = "PIN incorrecto. Verifica e inténtalo nuevamente."
                            pin = ""
                        }
                    }
                },
                onBackspace = { if (pin.isNotEmpty()) pin = pin.dropLast(1) }
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AnimatedVisibility(visible = errorMsg != null) {
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = DangerCrimson,
                    fontWeight = FontWeight.Medium
                )
            }
            if (securityState.hasBackupPassword && !useBackupPassword) {
                TextButton(
                    onClick = { useBackupPassword = true; errorMsg = null },
                    modifier = Modifier.testTag("use_backup_password_button")
                ) {
                    Icon(Icons.Default.Key, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Usar contraseña de respaldo")
                }
            }
            if (canBio && !useBackupPassword) {
                TextButton(
                    onClick = onRequestBiometricPrompt,
                    modifier = Modifier.testTag("unlock_fingerprint_button")
                ) {
                    Icon(Icons.Default.Fingerprint, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Desbloquear con huella digital / rostro")
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                Text(
                    "Protección AES-256-GCM · Sin conexión a servidores",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
