package com.example.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

data class BiometricCapabilities(
    val canAuthenticateStrong: Boolean,
    val canAuthenticateWeak: Boolean,
    val hasFingerprintHardware: Boolean,
    val hasFaceHardware: Boolean,
    val statusMessageEs: String
) {
    val isAvailable: Boolean get() = canAuthenticateStrong || canAuthenticateWeak
}

/**
 * Wrapper around official AndroidX BiometricPrompt API.
 * Never reads or stores any biometric templates inside the app.
 */
object BiometricAuthHelper {

    fun checkCapabilities(context: Context): BiometricCapabilities {
        val pm = context.packageManager
        val hasFingerprint = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        val hasFace = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            pm.hasSystemFeature(PackageManager.FEATURE_FACE)
        } else {
            false
        }

        val manager = BiometricManager.from(context)
        val strongStatus = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        val weakStatus = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)

        val message = when {
            strongStatus == BiometricManager.BIOMETRIC_SUCCESS && hasFingerprint ->
                "Huella digital lista y configurada"
            strongStatus == BiometricManager.BIOMETRIC_SUCCESS ->
                "Biometría segura disponible y configurada"
            weakStatus == BiometricManager.BIOMETRIC_SUCCESS ->
                "Reconocimiento biométrico disponible"
            strongStatus == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
                "Registra tu huella o rostro en Ajustes del teléfono"
            strongStatus == BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
                "Este dispositivo no cuenta con sensor biométrico"
            else ->
                "Biometría no disponible actualmente. Usa tu PIN o patrón."
        }

        return BiometricCapabilities(
            canAuthenticateStrong = strongStatus == BiometricManager.BIOMETRIC_SUCCESS,
            canAuthenticateWeak = weakStatus == BiometricManager.BIOMETRIC_SUCCESS,
            hasFingerprintHardware = hasFingerprint,
            hasFaceHardware = hasFace,
            statusMessageEs = message
        )
    }

    fun promptAuthenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        negativeButtonText: String,
        preferFaceWeak: Boolean = true,
        onSuccess: () -> Unit,
        onError: (message: String, cancelledByUser: Boolean) -> Unit
    ) {
        try {
            val executor = ContextCompat.getMainExecutor(activity)
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    val cancelled = errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                    onError(errString.toString(), cancelled)
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    // User can retry inside the system dialog
                }
            }

            val manager = BiometricManager.from(activity)
            val authenticators = when {
                preferFaceWeak && manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS ->
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
                manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS ->
                    BiometricManager.Authenticators.BIOMETRIC_STRONG
                else -> BiometricManager.Authenticators.BIOMETRIC_WEAK
            }

            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButtonText(negativeButtonText)
                .setAllowedAuthenticators(authenticators)
                .build()

            BiometricPrompt(activity, executor, callback).authenticate(promptInfo)
        } catch (e: Exception) {
            onError(e.message ?: "No se pudo iniciar la autenticación biométrica", false)
        }
    }
}
