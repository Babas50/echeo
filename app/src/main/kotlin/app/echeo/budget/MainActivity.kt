package app.echeo.budget

import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import app.echeo.budget.ui.App

class MainActivity : FragmentActivity() {
    private val model: AppModel by viewModels()
    private var leftAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyPrivacy()
        setContent {
            App(model, onBiometric = ::askFingerprint, onLockChanged = ::applyPrivacy)
        }
    }

    override fun onStart() {
        super.onStart()
        // Reverrouille après 30 secondes passées hors de l'application.
        if (leftAt != 0L && model.settings.hasPin && SystemClock.elapsedRealtime() - leftAt > grace()) {
            model.locked = true
        }
        model.pickingFile = false
        model.refresh()
    }

    private fun grace() = if (model.pickingFile) 300_000L else 30_000L

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) leftAt = SystemClock.elapsedRealtime()
    }

    /** Avec le verrouillage, le contenu n'apparaît ni en capture ni dans les applications récentes. */
    private fun applyPrivacy() {
        if (model.settings.hasPin) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    fun fingerprintAvailable(): Boolean = BiometricManager.from(this)
        .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    private fun askFingerprint() {
        if (!fingerprintAvailable()) return
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                model.locked = false
            }
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Déverrouiller Échéo")
            .setNegativeButtonText("Utiliser le code")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .build()
        BiometricPrompt(this, ContextCompat.getMainExecutor(this), callback).authenticate(info)
    }
}
