package com.semaforocorridas.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.FileProvider
import com.semaforocorridas.app.BuildConfig
import com.semaforocorridas.app.data.ConfigRepository
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

data class AvailableRelease(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?
)

/**
 * Verifica silenciosamente se há nova Release no GitHub (para exibir a notificação no app),
 * salva as notas da versão (para mostrar as novidades após instalar) e baixa/instala o APK.
 */
object GithubAutoUpdater {

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun checkSilently(
        context: Context,
        onUpdateAvailable: (AvailableRelease) -> Unit
    ) {
        val repo = BuildConfig.GITHUB_REPO.ifBlank { "leoguerramaia/SemaforoCorridas" }
        val appContext = context.applicationContext

        executor.execute {
            try {
                val release = fetchLatestRelease(repo) ?: return@execute
                val currentVersion = BuildConfig.VERSION_NAME.removePrefix("v").removePrefix("V")
                if (release.versionName.isNotEmpty() && isNewerVersion(release.versionName, currentVersion)) {
                    ConfigRepository(appContext).savePendingReleaseNotes(
                        release.versionName,
                        release.releaseNotes
                    )
                    mainHandler.post { onUpdateAvailable(release) }
                }
            } catch (_: Exception) {
                // Falha silenciosa quando offline
            }
        }
    }

    fun checkAndUpdate(
        context: Context,
        onStatus: (String) -> Unit,
        onFinished: (String) -> Unit
    ) {
        val repo = BuildConfig.GITHUB_REPO.ifBlank { "leoguerramaia/SemaforoCorridas" }
        val appContext = context.applicationContext

        mainHandler.post { onStatus("Verificando atualizações...") }

        executor.execute {
            try {
                val release = fetchLatestRelease(repo)
                if (release == null) {
                    mainHandler.post { onFinished("Nenhuma release publicada ainda no GitHub.") }
                    return@execute
                }

                val currentVersion = BuildConfig.VERSION_NAME.removePrefix("v").removePrefix("V")
                if (release.versionName.isNotEmpty() && !isNewerVersion(release.versionName, currentVersion)) {
                    mainHandler.post {
                        onFinished("Você já está na versão mais recente (v$currentVersion).")
                    }
                    return@execute
                }

                // Salva as novidades da versão para exibir automaticamente na primeira abertura pós-update
                ConfigRepository(appContext).savePendingReleaseNotes(
                    release.versionName,
                    release.releaseNotes
                )

                val apkUrl = release.apkDownloadUrl
                if (apkUrl.isNullOrBlank()) {
                    mainHandler.post {
                        onFinished("Nova versão ${release.tagName} encontrada, mas o APK ainda está sendo gerado no GitHub.")
                    }
                    return@execute
                }

                mainHandler.post { onStatus("Baixando atualização ${release.tagName}...") }
                val apkFile = downloadApk(appContext, apkUrl) { percent ->
                    mainHandler.post { onStatus("Baixando ${release.tagName} ($percent%)...") }
                }

                mainHandler.post {
                    if (!appContext.packageManager.canRequestPackageInstalls()) {
                        val settingsIntent = Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${appContext.packageName}")
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        appContext.startActivity(settingsIntent)
                        onFinished("Autorize 'Instalar apps desconhecidos' para o Semáforo e toque em Verificar atualizações novamente.")
                    } else {
                        installApk(appContext, apkFile)
                        onFinished("Download concluído! Toque em Atualizar na tela do Android.")
                    }
                }
            } catch (e: Exception) {
                mainHandler.post {
                    onFinished("Falha ao verificar atualizações: ${e.localizedMessage ?: "sem conexão"}")
                }
            }
        }
    }

    private fun fetchLatestRelease(repo: String): AvailableRelease? {
        val apiUrl = URL("https://api.github.com/repos/$repo/releases/latest")
        val conn = (apiUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "SemaforoCorridas-Android")
        }

        val code = conn.responseCode
        if (code == 404) {
            conn.disconnect()
            return null
        }
        if (code !in 200..299) {
            conn.disconnect()
            throw IllegalStateException("HTTP $code")
        }

        val body = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()

        val json = JSONObject(body)
        val tagName = json.optString("tag_name", "").trim()
        val versionName = tagName.removePrefix("v").removePrefix("V")
        val notes = json.optString("body", "").trim()

        val assets = json.optJSONArray("assets")
        var apkUrl: String? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val name = asset.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url", "")
                    break
                }
            }
        }

        return AvailableRelease(
            tagName = tagName,
            versionName = versionName,
            releaseNotes = notes,
            apkDownloadUrl = apkUrl
        )
    }

    private fun downloadApk(context: Context, downloadUrl: String, onProgress: (Int) -> Unit): File {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val targetFile = File(updatesDir, "semaforo-update.apk")
        if (targetFile.exists()) targetFile.delete()

        val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "SemaforoCorridas-Android")
        }

        val totalBytes = conn.contentLengthLong
        var downloadedBytes = 0L
        var lastReportedPercent = -1

        conn.inputStream.use { input ->
            FileOutputStream(targetFile).use { output ->
                val buffer = ByteArray(8 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    downloadedBytes += read
                    if (totalBytes > 0) {
                        val percent = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                        if (percent != lastReportedPercent && percent % 5 == 0) {
                            lastReportedPercent = percent
                            onProgress(percent)
                        }
                    }
                }
            }
        }
        conn.disconnect()
        return targetFile
    }

    private fun installApk(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }

    internal fun isNewerVersion(latest: String, current: String): Boolean {
        val latestParts = latest.split(".").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
        val currentParts = current.split(".").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
        val maxLen = maxOf(latestParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val l = latestParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }
}
