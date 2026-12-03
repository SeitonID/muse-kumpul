package id.seiton.musehub.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val available: Boolean = false,
    val latestVersion: String = "",
    val currentVersion: String = "",
    val changelog: String = "",
    val apkUrl: String = "",
    val apkName: String = "",
    val apkSizeBytes: Long = 0L,
    val releaseUrl: String = "",
    val error: String = "",
)

object SemVerComparator {
    private fun parseParts(ver: String): List<Int> {
        val clean = ver.trim().removePrefix("v").removePrefix("V").substringBefore('-')
        if (clean.isEmpty()) return listOf(0, 0, 0)
        return clean.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    }

    fun isNewer(remoteVersion: String, currentVersion: String): Boolean {
        val r = parseParts(remoteVersion)
        val c = parseParts(currentVersion)
        val maxLen = maxOf(r.size, c.size)
        for (i in 0 until maxLen) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }
}

/**
 * In-App Auto-Updater backed by GitHub Releases (`GET /repos/<owner>/<repo>/releases/latest`).
 * Zero Cloudflare / external server required.
 */
class AppUpdater {
    suspend fun checkForUpdate(
        repoSlug: String,
        currentVersion: String,
        githubToken: String = "",
    ): UpdateInfo = withContext(Dispatchers.IO) {
        val slug = repoSlug.trim().trim('/')
        if (slug.isEmpty() || !slug.contains('/')) {
            return@withContext UpdateInfo(currentVersion = currentVersion, error = "Repo GitHub tidak valid.")
        }
        var conn: HttpURLConnection? = null
        try {
            val url = URL("https://api.github.com/repos/$slug/releases/latest")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "MuseHub-Android/$currentVersion")
                if (githubToken.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${githubToken.trim()}")
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code == 404) {
                return@withContext UpdateInfo(
                    available = false,
                    currentVersion = currentVersion,
                    latestVersion = currentVersion,
                    error = "Belum ada release di $slug.",
                )
            }
            if (code !in 200..299) {
                return@withContext UpdateInfo(
                    currentVersion = currentVersion,
                    error = "GitHub HTTP $code: ${body.take(120)}",
                )
            }

            val obj = JSONObject(body)
            val tag = obj.optString("tag_name", "").trim()
            val notes = obj.optString("body", "").trim()
            val htmlUrl = obj.optString("html_url", "")
            val assets = obj.optJSONArray("assets")
            var apkUrl = ""
            var apkName = ""
            var apkSize = 0L
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.optJSONObject(i) ?: continue
                    val name = a.optString("name", "")
                    if (name.lowercase().endsWith(".apk")) {
                        apkUrl = a.optString("browser_download_url", "")
                        apkName = name
                        apkSize = a.optLong("size", 0L)
                        break
                    }
                }
            }
            val newer = tag.isNotEmpty() && apkUrl.isNotEmpty() && SemVerComparator.isNewer(tag, currentVersion)
            UpdateInfo(
                available = newer,
                latestVersion = tag.ifEmpty { currentVersion },
                currentVersion = currentVersion,
                changelog = notes,
                apkUrl = apkUrl,
                apkName = apkName,
                apkSizeBytes = apkSize,
                releaseUrl = htmlUrl,
            )
        } catch (e: Exception) {
            UpdateInfo(currentVersion = currentVersion, error = "${e.javaClass.simpleName}: ${e.message}")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        onProgress: (Int) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(updatesDir, "MuseHub-update.apk")
            if (outFile.exists()) outFile.delete()

            conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "MuseHub-Android-Updater")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("Download APK gagal (HTTP $code)."))
            }
            val total = conn.contentLengthLong
            var downloaded = 0L
            var lastPct = -1
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        downloaded += read
                        if (total > 0) {
                            val pct = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                    output.flush()
                }
            }
            onProgress(100)
            Result.success(outFile)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Launches Android's native package installer via FileProvider.
     * Returns false if Android requires the user to enable "Install unknown apps" permission first.
     */
    fun launchInstaller(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return true
    }
}
