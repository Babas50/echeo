package app.echeo.budget

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

enum class ThemeMode(val label: String) { AUTO("Automatique"), CLAIR("Clair"), SOMBRE("Sombre") }

/** Préférences et verrouillage. Volontairement absents des sauvegardes. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("reglages", Context.MODE_PRIVATE)

    var theme: ThemeMode
        get() = ThemeMode.entries.getOrElse(prefs.getInt("theme", 0)) { ThemeMode.AUTO }
        set(value) = prefs.edit().putInt("theme", value.ordinal).apply()

    var accent: Int
        get() = prefs.getInt("accent", 0)
        set(value) = prefs.edit().putInt("accent", value).apply()

    var biometric: Boolean
        get() = prefs.getBoolean("biometric", false)
        set(value) = prefs.edit().putBoolean("biometric", value).apply()

    val hasPin get() = prefs.contains("pinHash")

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString("pinSalt", encode(salt))
            .putString("pinHash", encode(hash(pin, salt)))
            .remove("failures").remove("blockedUntil")
            .apply()
    }

    fun removePin() = prefs.edit()
        .remove("pinSalt").remove("pinHash").remove("failures").remove("blockedUntil")
        .putBoolean("biometric", false)
        .apply()

    val blockedForMillis get() = (prefs.getLong("blockedUntil", 0) - System.currentTimeMillis()).coerceAtLeast(0)

    /** Après cinq erreurs, chaque nouvel essai impose une attente de 30 secondes. */
    fun checkPin(pin: String): Boolean {
        if (blockedForMillis > 0) return false
        val salt = decode(prefs.getString("pinSalt", null) ?: return false)
        val expected = decode(prefs.getString("pinHash", null) ?: return false)
        val ok = MessageDigest.isEqual(expected, hash(pin, salt))
        val failures = if (ok) 0 else prefs.getInt("failures", 0) + 1
        prefs.edit()
            .putInt("failures", failures)
            .putLong("blockedUntil", if (failures >= 5) System.currentTimeMillis() + 30_000 else 0)
            .apply()
        return ok
    }

    private fun hash(pin: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)).encoded

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decode(text: String) = Base64.decode(text, Base64.NO_WRAP)
}
