package com.example.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val notes: String,
    val apkName: String,
    val apkApiUrl: String,
    val apkBrowserUrl: String,
    val apkSizeBytes: Long
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult
    data class UpToDate(val latestVersion: String) : UpdateCheckResult
}

class UpdateException(message: String) : IOException(message)

/**
 * Checks GitHub Releases for a newer build of the app, downloads its APK into
 * `cacheDir/updates/` and builds the system package-installer intent.
 */
class AppUpdater(
    private val context: Context,
    private val tokenStore: GitHubTokenStore,
    private val currentVersionName: String
) {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val updatesDir: File get() = File(context.cacheDir, UPDATES_DIR)

    suspend fun checkForUpdate(): Result<UpdateCheckResult> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .applyToken()
                .build()

            client.newCall(request).execute().use { response ->
                when (response.code) {
                    200 -> Unit
                    401 -> throw UpdateException("رمز GitHub غير صالح أو منتهي الصلاحية.")
                    403 -> throw UpdateException("رفض GitHub الطلب (قد يكون حد الطلبات قد تجاوز). حاول لاحقاً.")
                    404 -> throw UpdateException(
                        if (tokenStore.getToken() == null)
                            "لم يتم العثور على إصدارات. إذا كان المستودع خاصاً فأضف رمز GitHub."
                        else
                            "لم يتم العثور على أي إصدار منشور بعد، أو أن الرمز لا يملك صلاحية القراءة."
                    )
                    else -> throw UpdateException("تعذر الاتصال بـ GitHub (رمز ${response.code}).")
                }
                val body = response.body?.string() ?: throw UpdateException("استجابة فارغة من GitHub.")
                val release = parseRelease(JSONObject(body))
                if (isNewer(release.versionName, currentVersionName)) {
                    UpdateCheckResult.UpdateAvailable(release)
                } else {
                    UpdateCheckResult.UpToDate(release.versionName)
                }
            }
        }
    }

    /** Downloads the release APK, reporting progress 0..100. Returns the downloaded file. */
    suspend fun downloadApk(release: ReleaseInfo, onProgress: (Int) -> Unit): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = updatesDir.apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val target = File(dir, "nabdh-${release.versionName}.apk")
                val partial = File(dir, "${target.name}.part")

                val token = tokenStore.getToken()
                val request = if (token != null) {
                    // Private repos: download through the API with auth. GitHub answers with a
                    // redirect to a signed URL; OkHttp drops the Authorization header on the
                    // cross-host redirect, as the storage host requires.
                    Request.Builder()
                        .url(release.apkApiUrl)
                        .header("Accept", "application/octet-stream")
                        .header("Authorization", "Bearer $token")
                        .build()
                } else {
                    Request.Builder().url(release.apkBrowserUrl).build()
                }

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw UpdateException("فشل تنزيل التحديث (رمز ${response.code}).")
                    }
                    val body = response.body ?: throw UpdateException("ملف التحديث فارغ.")
                    val total = body.contentLength().takeIf { it > 0 } ?: release.apkSizeBytes
                    var downloaded = 0L
                    var lastPercent = -1
                    body.byteStream().use { input ->
                        partial.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (total > 0) {
                                    val percent = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                                    if (percent != lastPercent) {
                                        lastPercent = percent
                                        onProgress(percent)
                                    }
                                }
                            }
                        }
                    }
                }
                if (!partial.renameTo(target)) throw UpdateException("تعذر حفظ ملف التحديث.")
                onProgress(100)
                target
            }
        }

    /** Whether the user allowed this app to install packages (always true before Android 8). */
    fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    fun unknownSourcesSettingsIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )

    fun installIntent(apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun Request.Builder.applyToken(): Request.Builder {
        val token = tokenStore.getToken() ?: return this
        return header("Authorization", "Bearer $token")
    }

    private fun parseRelease(json: JSONObject): ReleaseInfo {
        val tag = json.optString("tag_name").ifBlank { throw UpdateException("الإصدار لا يحتوي على وسم.") }
        val assets = json.optJSONArray("assets")
        var apk: JSONObject? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                    apk = asset
                    break
                }
            }
        }
        if (apk == null) throw UpdateException("آخر إصدار ($tag) لا يحتوي على ملف APK.")
        return ReleaseInfo(
            tagName = tag,
            versionName = tag.removePrefix("v").removePrefix("V"),
            title = json.optString("name").ifBlank { tag },
            notes = json.optString("body"),
            apkName = apk.optString("name"),
            apkApiUrl = apk.optString("url"),
            apkBrowserUrl = apk.optString("browser_download_url"),
            apkSizeBytes = apk.optLong("size", -1L)
        )
    }

    companion object {
        const val REPO_OWNER = "Gzesl"
        const val REPO_NAME = "News-app"
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
        private const val UPDATES_DIR = "updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

        /** Compares dotted numeric versions ("1.0.12" > "1.0.9" > "1.0"). */
        fun isNewer(candidate: String, current: String): Boolean {
            val a = parseVersion(candidate)
            val b = parseVersion(current)
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }
                val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }

        private fun parseVersion(raw: String): List<Int> =
            raw.trim().removePrefix("v").removePrefix("V")
                .substringBefore('-')
                .split('.')
                .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
    }
}
