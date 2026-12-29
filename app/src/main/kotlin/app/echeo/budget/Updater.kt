package app.echeo.budget

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Seul accès réseau de l'application : lecture de la dernière version publiée et téléchargement
 * de l'APK. Aucune donnée n'est transmise et aucun jeton n'est utilisé.
 */
object Updater {
    data class Release(val version: String, val notes: String, val apkUrl: String)

    val enabled get() = BuildConfig.UPDATE_REPO.isNotEmpty()

    fun isNewer(candidate: String, installed: String): Boolean {
        fun parts(v: String) = v.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(installed)
        for (i in 0 until maxOf(a.size, b.size)) {
            val diff = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (diff != 0) return diff > 0
        }
        return false
    }

    /** null : l'application est à jour. */
    fun check(): Release? {
        val json = JSONObject(
            open("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest")
                .inputStream.bufferedReader().use { it.readText() },
        )
        val version = json.getString("tag_name").removePrefix("v")
        if (!isNewer(version, BuildConfig.VERSION_NAME)) return null
        val assets = json.getJSONArray("assets")
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.getString("name").endsWith(".apk") }
            ?: error("La version $version ne contient pas d'APK.")
        return Release(version, json.optString("body"), apk.getString("browser_download_url"))
    }

    fun download(context: Context, release: Release): File {
        require(release.apkUrl.startsWith("https://github.com/")) { "Adresse de téléchargement refusée." }
        val target = File(context.cacheDir, "mise-a-jour.apk")
        open(release.apkUrl).inputStream.use { input -> target.outputStream().use { input.copyTo(it) } }
        verify(context, target)
        return target
    }

    private fun open(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "Echeo")
        val code = connection.responseCode
        check(code == 200) { "Le serveur a répondu $code." }
        return connection
    }

    /** L'APK doit porter le même identifiant et la même signature que l'application installée. */
    private fun verify(context: Context, apk: File) {
        val pm = context.packageManager
        val flag = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
        else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val downloaded = pm.getPackageArchiveInfo(apk.path, flag) ?: error("Fichier téléchargé illisible.")
        val installed = pm.getPackageInfo(context.packageName, flag)
        check(downloaded.packageName == context.packageName) { "Ce n'est pas la bonne application." }
        val expected = signers(installed)
        check(expected.isNotEmpty() && signers(downloaded) == expected) { "Signature différente : mise à jour refusée." }
    }

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        return signatures.orEmpty().map { it.toCharsString() }.toSet()
    }

    /** Android demande confirmation ; les données sont conservées. */
    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val status = PendingIntent.getBroadcast(context, id, Intent(context, InstallReceiver::class.java), flags)
            session.commit(status.intentSender)
        }
    }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(context::startActivity)
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> Toast.makeText(context, "La mise à jour n'a pas été installée.", Toast.LENGTH_LONG).show()
        }
    }
}
