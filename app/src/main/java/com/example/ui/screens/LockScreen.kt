package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.security.BiometricCapabilities
import com.example.security.SecuritySettingsState
import com.example.security.UnlockMethod
import com.example.ui.components.NumericPinPad
import com.example.ui.components.PatternLockPad
import com.example.ui.components.VaultShieldEmblem
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.WarnAmber

@Composable
fun LockScreen(
    securityState: SecuritySettingsState,
    biometricCaps: BiometricCapabilities,
    lockoutRemainingSec: Long,
    isSettingUp: Boolean = false,
    isUnlocking: Boolean = false,
    setupError: String? = null,
    onClearSetupError: () -> Unit = {},
    onSetupComplete: (pin: String?, pattern: List<Int>?, unlockMethod: UnlockMethod, backupPassword: String?, enableBiometric: Boolean) -> Unit,
    onAttemptPinUnlock: (String, (Boolean) -> Unit) -> Unit,
    onAttemptPatternUnlock: (List<Int>, (Boolean) -> Unit) -> Unit,
    onAttemptBackupPasswordUnlock: (String, (Boolean) -> Unit) -> Unit,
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
                        colors = listOf(primaryGlow.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.14f),
                        radius = size.width * 0.9f
                    )
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        if (!securityState.isVaultConfigured) {
            VaultSetupFlow(
                biometricCaps = biometricCaps,
                isSettingUp = isSettingUp,
                setupError = setupError,
                onClearSetupError = onClearSetupError,
                onComplete = onSetupComplete
            )
        } else {
            VaultUnlockContent(
                securityState = securityState,
                biometricCaps = biometricCaps,
                lockoutRemainingSec = lockoutRemainingSec,
                isUnlocking = isUnlocking,
                onAttemptPinUnlock = onAttemptPinUnlock,
                onAttemptPatternUnlock = onAttemptPatternUnlock,
                onAttemptBackupPasswordUnlock = onAttemptBackupPasswordUnlock,
                onRequestBiometricPrompt = onRequestBiometricPrompt
            )
        }
    }
}

@Composable
private fun VaultSetupFlow(
    biometricCaps: BiometricCapabilities,
    isSettingUp: Boolean,
    setupError: String?,
    onClearSetupError: () -> Unit,
    onComplete: (pin: String?, pattern: List<Int>?, unlockMethod: UnlockMethod, backupPassword: String?, enableBiometric: Boolean) -> Unit
) {
    // 0 = Welcome presentation, 1 = Create PIN/Pattern, 2 = Confirm PIN/Pattern, 3 = Backup & Biometrics
    var step by remember { mutableIntStateOf(0) }
    var chosenMethod by remember { mutableStateOf(UnlockMethod.PIN) }
    var chosenLength by remember { mutableIntStateOf(4) }
    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var firstPattern by remember { mutableStateOf<List<Int>>(emptyList()) }
    var backupPassword by remember { mutableStateOf("") }
    var showBackupPassword by remember { mutableStateOf(false) }
    var enableBiometric by remember(biometricCaps.isAvailable) { mutableStateOf(biometricCaps.isAvailable) }
    var localError by remember { mutableStateOf<String?>(null) }

    val displayError = localError ?: setupError

    BackHandler(enabled = step > 0 && !isSettingUp) {
        localError = null
        onClearSetupError()
        when (step) {
            1 -> step = 0
            2 -> {
                confirmPin = ""
                firstPin = ""
                firstPattern = emptyList()
                step = 1
            }
            3 -> step = 2
        }
    }

    AnimatedContent(
        targetState = step,
        transitionSpec = {
            if (targetState > initialState) {
                (fadeIn() + slideInHorizontally { it / 6 }) togetherWith (fadeOut() + slideOutHorizontally { -it / 6 })
            } else {
                (fadeIn() + slideInHorizontally { -it / 6 }) togetherWith (fadeOut() + slideOutHorizontally { it / 6 })
            }
        },
        label = "setup_step_transition",
        modifier = Modifier
            .widthIn(max = 460.dp)
            .fillMaxSize()
    ) { currentStep ->
        when (currentStep) {
            0 -> WelcomePresentationStep(
                onGetStarted = {
                    localError = null
                    onClearSetupError()
                    step = 1
                }
            )

            1 -> SetupStepShell(
                stepNumber = 1,
                totalSteps = 3,
                title = if (chosenMethod == UnlockMethod.PIN) "Crea tu PIN" else "Dibuja tu patrón",
                subtitle = if (chosenMethod == UnlockMethod.PIN) {
                    "Elige una clave de $chosenLength dígitos para proteger tus archivos."
                } else {
                    "Conecta al menos 4 puntos para crear tu patrón de acceso."
                },
                backLabel = "Inicio",
                onBack = { localError = null; step = 0 },
                errorMsg = displayError
            ) {
                // Clean segmented selector: PIN vs Pattern
                SegmentedMethodToggle(
                    selected = chosenMethod,
                    onSelect = { method ->
                        chosenMethod = method
                        firstPin = ""
                        confirmPin = ""
                        firstPattern = emptyList()
                        localError = null
                        onClearSetupError()
                    }
                )

                if (chosenMethod == UnlockMethod.PIN) {
                    SegmentedPinLengthToggle(
                        selectedLength = chosenLength,
                        onSelect = { len ->
                            chosenLength = len
                            firstPin = ""
                            localError = null
                        }
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    NumericPinPad(
                        pinValue = firstPin,
                        maxLength = chosenLength,
                        onDigit = { digit ->
                            localError = null
                            onClearSetupError()
                            val next = firstPin + digit
                            firstPin = next
                            if (next.length == chosenLength) step = 2
                        },
                        onBackspace = { if (firstPin.isNotEmpty()) firstPin = firstPin.dropLast(1) }
                    )
                } else {
                    Spacer(modifier = Modifier.height(6.dp))
                    PatternLockPad(
                        isError = displayError != null,
                        onPatternComplete = { nodes ->
                            if (nodes.size < 4) {
                                localError = "Conecta al menos 4 puntos para crear tu patrón."
                            } else {
                                localError = null
                                firstPattern = nodes
                                step = 2
                            }
                        }
                    )
                }
            }

            2 -> SetupStepShell(
                stepNumber = 2,
                totalSteps = 3,
                title = if (chosenMethod == UnlockMethod.PIN) "Confirma tu PIN" else "Confirma tu patrón",
                subtitle = if (chosenMethod == UnlockMethod.PIN) {
                    "Ingresa nuevamente los mismos $chosenLength dígitos."
                } else {
                    "Dibuja el mismo patrón una vez más para confirmarlo."
                },
                backLabel = "Cambiar",
                onBack = {
                    localError = null
                    firstPin = ""
                    confirmPin = ""
                    firstPattern = emptyList()
                    step = 1
                },
                errorMsg = displayError
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                if (chosenMethod == UnlockMethod.PIN) {
                    NumericPinPad(
                        pinValue = confirmPin,
                        maxLength = chosenLength,
                        onDigit = { digit ->
                            localError = null
                            onClearSetupError()
                            val next = confirmPin + digit
                            confirmPin = next
                            if (next.length == chosenLength) {
                                if (next == firstPin) {
                                    step = 3
                                } else {
                                    localError = "Los PIN no coinciden. Inténtalo de nuevo."
                                    confirmPin = ""
                                }
                            }
                        },
                        onBackspace = { if (confirmPin.isNotEmpty()) confirmPin = confirmPin.dropLast(1) }
                    )
                } else {
                    PatternLockPad(
                        isError = displayError != null,
                        onPatternComplete = { nodes ->
                            if (nodes == firstPattern) {
                                localError = null
                                step = 3
                            } else {
                                localError = "Los patrones no coinciden. Dibújalo nuevamente."
                            }
                        }
                    )
                }
            }

            else -> SetupStepShell(
                stepNumber = 3,
                totalSteps = 3,
                title = "Último paso",
                subtitle = "Activa tu biometría y agrega una contraseña de respaldo opcional.",
                backLabel = "Atrás",
                backEnabled = !isSettingUp,
                onBack = {
                    localError = null
                    onClearSetupError()
                    step = 2
                },
                errorMsg = null
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        OutlinedTextField(
                            value = backupPassword,
                            onValueChange = {
                                backupPassword = it
                                localError = null
                                onClearSetupError()
                            },
                            label = { Text("Contraseña de respaldo (opcional)") },
                            placeholder = { Text("Déjala vacía si no la necesitas") },
                            supportingText = {
                                Text("No es obligatoria. Solo sirve si algún día olvidas tu ${if (chosenMethod == UnlockMethod.PIN) "PIN" else "patrón"} (mín. 6 caracteres si decides agregarla).")
                            },
                            singleLine = true,
                            enabled = !isSettingUp,
                            visualTransformation = if (showBackupPassword) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showBackupPassword = !showBackupPassword },
                                    enabled = !isSettingUp
                                ) {
                                    Icon(
                                        imageVector = if (showBackupPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showBackupPassword) "Ocultar contraseña" else "Mostrar contraseña"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_backup_password_input")
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ElectricBlue.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Fingerprint,
                                    contentDescription = null,
                                    tint = ElectricBlue,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Huella digital / Rostro", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    biometricCaps.statusMessageEs,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = enableBiometric && biometricCaps.isAvailable,
                                onCheckedChange = { enableBiometric = it },
                                enabled = biometricCaps.isAvailable && !isSettingUp
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SafeEmerald.copy(alpha = 0.1f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = SafeEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    "100% local · Cifrado AES-256-GCM · Sin nube",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SafeEmerald,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = displayError != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DangerCrimson.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = displayError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerCrimson,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Button(
                    onClick = {
                        if (backupPassword.isNotEmpty() && backupPassword.length < 6) {
                            localError = "La contraseña de respaldo debe tener al menos 6 caracteres."
                        } else {
                            localError = null
                            onClearSetupError()
                            onComplete(
                                if (chosenMethod == UnlockMethod.PIN) firstPin else null,
                                if (chosenMethod == UnlockMethod.PATTERN) firstPattern else null,
                                chosenMethod,
                                backupPassword.ifBlank { null },
                                enableBiometric && biometricCaps.isAvailable
                            )
                        }
                    },
                    enabled = !isSettingUp,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("activate_vault_button")
                ) {
                    if (isSettingUp) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.size(10.dp))
                        Text("Activando bóveda cifrada…", style = MaterialTheme.typography.labelLarge)
                    } else {
                        Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Activar Private Vault", style = MaterialTheme.typography.labelLarge)
                    }
                }

                if (isSettingUp) {
                    Text(
                        text = "Creando tu llave privada segura en el teléfono. Esto tarda solo unos segundos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomePresentationStep(
    onGetStarted: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // Hero identity
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            VaultShieldEmblem(size = 96.dp)
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
            ) {
                Text(
                    text = "BÓVEDA CIFRADA LOCAL",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
            Text(
                text = "PRIVATE VAULT",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Protege tus fotos y videos personales en un espacio privado, cifrado y guardado únicamente en tu teléfono.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }

        // 3 ordered feature highlights
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            WelcomeFeatureRow(
                icon = Icons.Default.Lock,
                tint = ElectricBlue,
                title = "Cifrado AES-256-GCM",
                subtitle = "Cada archivo se protege con llaves del Android Keystore."
            )
            WelcomeFeatureRow(
                icon = Icons.Default.Fingerprint,
                tint = CyanGlow,
                title = "Acceso rápido y seguro",
                subtitle = "Usa huella digital, rostro, PIN (4–6 dígitos) o patrón."
            )
            WelcomeFeatureRow(
                icon = Icons.Default.PhonelinkLock,
                tint = SafeEmerald,
                title = "100% local y sin nube",
                subtitle = "Sin servidores, sin internet y oculta en apps recientes."
            )
        }

        // CTA
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onGetStarted,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("welcome_get_started_button")
            ) {
                Text("Comenzar", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.size(8.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            Text(
                text = "Configuración rápida · Solo te tomará 30 segundos",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun WelcomeFeatureRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SetupStepShell(
    stepNumber: Int,
    totalSteps: Int,
    title: String,
    subtitle: String,
    backLabel: String,
    backEnabled: Boolean = true,
    onBack: () -> Unit,
    errorMsg: String?,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Minimal top step header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(
                onClick = onBack,
                enabled = backEnabled
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text(backLabel)
            }
            Text(
                text = "Paso $stepNumber de $totalSteps",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Clean horizontal progress indicator pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (i in 1..totalSteps) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(
                            if (i <= stepNumber) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                )
            }
        }

        // Compact heading
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 6.dp)
        ) {
            VaultShieldEmblem(size = 54.dp)
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        content()

        AnimatedVisibility(visible = errorMsg != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = DangerCrimson.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = DangerCrimson,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun SegmentedMethodToggle(
    selected: UnlockMethod,
    onSelect: (UnlockMethod) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val items = listOf(
                Triple(UnlockMethod.PIN, "PIN numérico", Icons.Default.Pin),
                Triple(UnlockMethod.PATTERN, "Patrón 4+", Icons.Default.GridOn)
            )
            items.forEach { (method, label, icon) ->
                val isSelected = selected == method
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(method) }
                        .testTag(if (method == UnlockMethod.PIN) "setup_choose_pin" else "setup_choose_pattern")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SegmentedPinLengthToggle(
    selectedLength: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(4, 5, 6).forEach { len ->
            val isSelected = selectedLength == len
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(len) }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "$len dígitos",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

@Composable
private fun VaultUnlockContent(
    securityState: SecuritySettingsState,
    biometricCaps: BiometricCapabilities,
    lockoutRemainingSec: Long,
    isUnlocking: Boolean,
    onAttemptPinUnlock: (String, (Boolean) -> Unit) -> Unit,
    onAttemptPatternUnlock: (List<Int>, (Boolean) -> Unit) -> Unit,
    onAttemptBackupPasswordUnlock: (String, (Boolean) -> Unit) -> Unit,
    onRequestBiometricPrompt: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var useBackupPassword by remember { mutableStateOf(false) }
    var showBackupPassword by remember { mutableStateOf(false) }
    var activeMethod by remember(securityState.unlockMethod) { mutableStateOf(securityState.unlockMethod) }
    var backupPassword by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val canBio = securityState.biometricEnabled && biometricCaps.isAvailable && lockoutRemainingSec == 0L && !isUnlocking

    LaunchedEffect(Unit) {
        if (securityState.biometricEnabled && biometricCaps.isAvailable && lockoutRemainingSec == 0L) {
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
            VaultShieldEmblem(size = 78.dp)
            Text(
                text = "PRIVATE VAULT",
                style = MaterialTheme.typography.headlineLarge
            )
            Text(
                text = when {
                    isUnlocking -> "Verificando clave de acceso…"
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
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.widthIn(max = 260.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(UnlockMethod.PIN to "PIN", UnlockMethod.PATTERN to "Patrón").forEach { (m, label) ->
                            val isSelected = activeMethod == m
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isUnlocking) {
                                        activeMethod = m
                                        pin = ""
                                        errorMsg = null
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isUnlocking) {
            Box(
                modifier = Modifier.padding(vertical = 48.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (useBackupPassword) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = backupPassword,
                    onValueChange = { backupPassword = it; errorMsg = null },
                    label = { Text("Contraseña de respaldo") },
                    singleLine = true,
                    enabled = lockoutRemainingSec == 0L,
                    visualTransformation = if (showBackupPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showBackupPassword = !showBackupPassword }) {
                            Icon(
                                if (showBackupPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showBackupPassword) "Ocultar contraseña" else "Mostrar contraseña"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onAttemptBackupPasswordUnlock(backupPassword) { ok ->
                            if (!ok) {
                                errorMsg = "Contraseña incorrecta"
                                backupPassword = ""
                            }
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
                    } else {
                        onAttemptPatternUnlock(nodes) { ok ->
                            errorMsg = if (ok) null else "Patrón incorrecto. Inténtalo nuevamente."
                        }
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
                        onAttemptPinUnlock(next) { ok ->
                            if (!ok) {
                                errorMsg = "PIN incorrecto. Verifica e inténtalo nuevamente."
                                pin = ""
                            }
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
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
            if (securityState.hasBackupPassword && !useBackupPassword) {
                TextButton(
                    onClick = { useBackupPassword = true; errorMsg = null },
                    enabled = !isUnlocking,
                    modifier = Modifier.testTag("use_backup_password_button")
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Usar contraseña de respaldo")
                }
            }
            if (canBio && !useBackupPassword) {
                TextButton(
                    onClick = onRequestBiometricPrompt,
                    modifier = Modifier.testTag("unlock_fingerprint_button")
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Desbloquear con huella digital / rostro")
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                Text(
                    "Protección AES-256-GCM · Sin conexión a servidores",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
