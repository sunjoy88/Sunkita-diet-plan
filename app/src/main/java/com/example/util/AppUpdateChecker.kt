package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class ReleaseUpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val builtAtUtc: String,
    val apkSizeLabel: String,
    val apkSha256: String,
    val apkDownloadUrl: String,
    val summary: String,
    val features: List<String>,
    val fixes: List<String>,
    val improvements: List<String>,
)

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data class UpdateAvailable(val info: ReleaseUpdateInfo) : UpdateCheckResult
    data class Unavailable(val reason: String) : UpdateCheckResult
    data object NotConfigured : UpdateCheckResult
}

object AppUpdateChecker {
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 8_000
    private const val MAX_RESPONSE_BYTES = 512 * 1024 // 512 KB cap

    suspend fun checkForUpdates(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val baseUrl = BuildConfig.PAGES_BASE_URL.trim().trimEnd('/')
        if (baseUrl.isEmpty() || !baseUrl.startsWith("https://")) {
            return@withContext UpdateCheckResult.NotConfigured
        }
        val manifestUrl = "$baseUrl/build-info.json"
        var conn: HttpsURLConnection? = null
        try {
            val url = URL(manifestUrl)
            if (!url.protocol.equals("https", ignoreCase = true)) {
                return@withContext UpdateCheckResult.Unavailable("Update endpoint must use HTTPS.")
            }
            conn = (url.openConnection() as HttpsURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                useCaches = false
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Unavailable("Unable to reach update feed (HTTP $code).")
            }
            val body = conn.inputStream.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_RESPONSE_BYTES) {
                        error("Update response exceeds expected size.")
                    }
                    out.write(buf, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            }
            val json = JSONObject(body)
            val remoteVersion = json.optString("versionName", "").trim()
            if (remoteVersion.isEmpty()) {
                return@withContext UpdateCheckResult.Unavailable("Invalid update manifest.")
            }
            val remoteCode = json.optInt("versionCode", 0)
            val installedVersion = BuildConfig.VERSION_NAME
            val installedCode = BuildConfig.VERSION_CODE

            val isNewer = compareVersions(remoteVersion, installedVersion) > 0 ||
                (compareVersions(remoteVersion, installedVersion) == 0 && remoteCode > installedCode)

            if (!isNewer) {
                return@withContext UpdateCheckResult.UpToDate
            }

            val rawApkUrl = json.optString("apkUrl", "./downloads/Sunkita-latest.apk")
            val resolvedApkUrl = resolveDownloadUrl(baseUrl, rawApkUrl)
            val latestNotes = json.optJSONObject("latestNotes")
            val changelogArr = json.optJSONArray("changelog")
            val firstEntry = if (latestNotes == null && changelogArr != null && changelogArr.length() > 0) {
                changelogArr.optJSONObject(0)
            } else {
                latestNotes
            }
            val categories = firstEntry?.optJSONObject("categories")

            UpdateCheckResult.UpdateAvailable(
                ReleaseUpdateInfo(
                    versionName = remoteVersion,
                    versionCode = remoteCode,
                    builtAtUtc = json.optString("builtAtUtc", ""),
                    apkSizeLabel = json.optString("apkSizeLabel", ""),
                    apkSha256 = json.optString("apkSha256", ""),
                    apkDownloadUrl = resolvedApkUrl,
                    summary = firstEntry?.optString("summary")
                        ?.ifBlank { firstEntry.optString("message", "") }
                        .orEmpty(),
                    features = categories?.optJSONArray("features").toStringList(),
                    fixes = categories?.optJSONArray("fixes").toStringList(),
                    improvements = categories?.optJSONArray("improvements").toStringList(),
                ),
            )
        } catch (_: Exception) {
            UpdateCheckResult.Unavailable("Could not check for updates. Verify your internet connection and try again.")
        } finally {
            conn?.disconnect()
        }
    }

    internal fun compareVersions(remote: String, local: String): Int {
        val rParts = extractNumericParts(remote)
        val lParts = extractNumericParts(local)
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }

    private fun extractNumericParts(version: String): List<Int> {
        val core = version.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return core.split(".").map { it.toIntOrNull() ?: 0 }
    }

    private fun resolveDownloadUrl(baseUrl: String, rawUrl: String): String {
        val trimmed = rawUrl.trim()
        return when {
            trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("./") -> "$baseUrl/${trimmed.removePrefix("./")}"
            trimmed.startsWith("/") -> "$baseUrl$trimmed"
            else -> "$baseUrl/$trimmed"
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { idx ->
            optString(idx).trim().takeIf { it.isNotEmpty() }
        }
    }

    fun openHttpsUrl(context: Context, url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://")) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
    }

    fun launchSupportEmail(
        context: Context,
        isBugReport: Boolean,
    ): Boolean {
        val email = BuildConfig.SUPPORT_EMAIL.trim()
        if (email.isEmpty()) return false
        val versionLabel = "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})"
        val subject = if (isBugReport) {
            "Sunkita $versionLabel — Bug Report"
        } else {
            "Sunkita $versionLabel — Feedback"
        }
        val body = if (isBugReport) {
            buildString {
                appendLine("Describe what happened and steps to reproduce:")
                appendLine()
                appendLine("---")
                appendLine("App Version: $versionLabel")
                appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                appendLine("(No patient records are attached automatically.)")
            }
        } else {
            buildString {
                appendLine("Share your suggestion or clinical workflow feedback:")
                appendLine()
                appendLine("---")
                appendLine("App Version: $versionLabel")
            }
        }
        val uri = Uri.parse(
            "mailto:${Uri.encode(email)}?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}",
        )
        return runCatching {
            val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
    }

    fun shareApp(context: Context): Boolean {
        val pagesUrl = BuildConfig.PAGES_BASE_URL.trim().trimEnd('/')
        val shareText = buildString {
            appendLine("Sunkita — Offline-First Clinical Nutrition Planner for Android")
            appendLine()
            append("Build multi-day therapeutic diet plans offline with full IFCT 2017, Anuvaad INDB, UK CoFID, and USDA food data, Asian Indian BMI cutoffs, electrolyte guardrails, visual macro PDFs, and encrypted on-device backups.")
            if (pagesUrl.startsWith("https://")) {
                appendLine()
                appendLine()
                append("Learn more & download: $pagesUrl")
            }
        }
        return runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Sunkita — Clinical Nutrition App")
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            val chooser = Intent.createChooser(sendIntent, "Share Sunkita").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.isSuccess
    }
}
