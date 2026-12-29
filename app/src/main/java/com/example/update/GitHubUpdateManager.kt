package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class RemoteReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val apkName: String,
    val downloadUrl: String,
    val releaseNotes: String
)

sealed class UpdateUiState {
    data object Idle : UpdateUiState()
    data object Checking : UpdateUiState()
    data class UpToDate(val currentVersionName: String, val currentVersionCode: Int) : UpdateUiState()
    data class UpdateAvailable(val release: RemoteReleaseInfo) : UpdateUiState()
    data class Downloading(val release: RemoteReleaseInfo, val progressPercent: Int) : UpdateUiState()
    data class NeedsInstallPermission(val release: RemoteReleaseInfo, val apkFile: File) : UpdateUiState()
    data class ReadyToInstall(val release: RemoteReleaseInfo, val apkFile: File) : UpdateUiState()
    data class Error(val message: String) : UpdateUiState()
}

object UpdateVersionLogic {
    fun isUpdateAvailable(localVersionCode: Int, remoteVersionCode: Int): Boolean {
        return remoteVersionCode > localVersionCode
    }

    fun parseVersionJson(jsonText: String): Triple<Int, String, String>? {
        return try {
            val obj = JSONObject(jsonText)
            val code = obj.optInt("versionCode", -1)
            if (code <= 0) return null
            val name = obj.optString("versionName", "1.0.$code")
            val apk = obj.optString("apkName", "CineSilkPlayer.apk")
            Triple(code, name, apk)
        } catch (_: Throwable) {
            null
        }
    }

    fun normalizeRepoSlug(raw: String): String {
        val cleaned = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removeSuffix(".git")
            .trim('/')
        return if (cleaned.matches(Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$"))) cleaned else ""
    }
}

/**
 * Lightweight zero-dependency GitHub Releases updater that checks `latest/version.json`,
 * downloads `CineSilkPlayer.apk` into `cacheDir/updates/` with live progress, handles
 * `REQUEST_INSTALL_PACKAGES`, and invokes Android's package installer via FileProvider.
 */
class GitHubUpdateManager(private val context: Context) {

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var pendingApkFile: File? = null
    private var pendingRelease: RemoteReleaseInfo? = null

    fun resolveEffectiveRepo(customRepoOverride: String): String {
        val override = UpdateVersionLogic.normalizeRepoSlug(customRepoOverride)
        if (override.isNotEmpty()) return override
        return UpdateVersionLogic.normalizeRepoSlug(BuildConfig.GITHUB_REPO)
    }

    suspend fun checkForUpdates(customRepoOverride: String = "", silentIfNoRepo: Boolean = false) {
        try {
            val repo = resolveEffectiveRepo(customRepoOverride)
            if (repo.isEmpty()) {
                if (!silentIfNoRepo) {
                    _state.value = UpdateUiState.Error(
                        "GitHub repository is not configured yet. Enter owner/repo in Settings or build from GitHub Actions."
                    )
                }
                return
            }

            _state.value = UpdateUiState.Checking
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val releaseJson = httpGetString("https://api.github.com/repos/$repo/releases/tags/latest")
                    val releaseObj = JSONObject(releaseJson)
                    val notes = releaseObj.optString("body", "Bug fixes and improvements.").trim()
                    val assets = releaseObj.optJSONArray("assets")

                    var versionJsonUrl: String? = null
                    var apkUrl: String? = null
                    var apkName = "CineSilkPlayer.apk"

                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val a = assets.getJSONObject(i)
                            val name = a.optString("name", "")
                            val url = a.optString("browser_download_url", "")
                            if (name.equals("version.json", ignoreCase = true)) {
                                versionJsonUrl = url
                            } else if (name.endsWith(".apk", ignoreCase = true)) {
                                apkUrl = url
                                apkName = name
                            }
                        }
                    }

                    val versionParsed = if (versionJsonUrl != null) {
                        UpdateVersionLogic.parseVersionJson(httpGetString(versionJsonUrl))
                    } else {
                        val directJson = runCatching {
                            httpGetString("https://github.com/$repo/releases/download/latest/version.json")
                        }.getOrNull()
                        directJson?.let { UpdateVersionLogic.parseVersionJson(it) }
                    }

                    if (versionParsed == null) {
                        error("Could not read version.json from the latest GitHub Release.")
                    }

                    val finalApkUrl = apkUrl
                        ?: "https://github.com/$repo/releases/download/latest/${versionParsed.third}"

                    RemoteReleaseInfo(
                        versionCode = versionParsed.first,
                        versionName = versionParsed.second,
                        apkName = apkName,
                        downloadUrl = finalApkUrl,
                        releaseNotes = notes
                    )
                }
            }

            result.fold(
                onSuccess = { release ->
                    if (UpdateVersionLogic.isUpdateAvailable(BuildConfig.VERSION_CODE, release.versionCode)) {
                        _state.value = UpdateUiState.UpdateAvailable(release)
                    } else {
                        if (silentIfNoRepo) {
                            _state.value = UpdateUiState.Idle
                        } else {
                            _state.value = UpdateUiState.UpToDate(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
                        }
                    }
                },
                onFailure = { err ->
                    if (silentIfNoRepo) {
                        _state.value = UpdateUiState.Idle
                    } else {
                        _state.value = UpdateUiState.Error(err.localizedMessage ?: "Failed to check for updates.")
                    }
                }
            )
        } catch (t: Throwable) {
            if (silentIfNoRepo) {
                _state.value = UpdateUiState.Idle
            } else {
                _state.value = UpdateUiState.Error(t.localizedMessage ?: "Failed to check for updates.")
            }
        }
    }

    suspend fun downloadAndInstall(release: RemoteReleaseInfo) {
        _state.value = UpdateUiState.Downloading(release, 0)
        val downloadResult = withContext(Dispatchers.IO) {
            runCatching {
                val updatesDir = File(context.cacheDir, "updates").apply { if (!exists()) mkdirs() }
                val targetFile = File(updatesDir, release.apkName.ifBlank { "CineSilkPlayer.apk" })
                if (targetFile.exists()) targetFile.delete()

                val conn = (URL(release.downloadUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15_000
                    readTimeout = 60_000
                    setRequestProperty("Accept", "application/octet-stream")
                    setRequestProperty("User-Agent", "CineSilkPlayer/${BuildConfig.VERSION_NAME}")
                }
                conn.connect()
                if (conn.responseCode !in 200..299) {
                    error("Download failed (HTTP ${conn.responseCode}).")
                }

                val totalBytes = conn.contentLengthLong
                var downloaded = 0L
                var lastPct = -1

                conn.inputStream.use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    _state.value = UpdateUiState.Downloading(release, pct)
                                }
                            }
                        }
                    }
                }
                conn.disconnect()
                targetFile
            }
        }

        downloadResult.fold(
            onSuccess = { apkFile ->
                pendingApkFile = apkFile
                pendingRelease = release
                if (canInstallPackages()) {
                    _state.value = UpdateUiState.ReadyToInstall(release, apkFile)
                    launchInstaller(apkFile)
                } else {
                    _state.value = UpdateUiState.NeedsInstallPermission(release, apkFile)
                }
            },
            onFailure = { err ->
                _state.value = UpdateUiState.Error(err.localizedMessage ?: "Update download failed.")
            }
        )
    }

    fun canInstallPackages(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
            } catch (_: Throwable) {
            }
        }
    }

    fun retryPendingInstallIfAllowed() {
        val apk = pendingApkFile ?: return
        val rel = pendingRelease ?: return
        if (apk.exists() && canInstallPackages()) {
            _state.value = UpdateUiState.ReadyToInstall(rel, apk)
            launchInstaller(apk)
        }
    }

    fun launchInstaller(apkFile: File) {
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (t: Throwable) {
            _state.value = UpdateUiState.Error("Unable to open installer: ${t.localizedMessage}")
        }
    }

    fun dismiss() {
        _state.value = UpdateUiState.Idle
    }

    private fun httpGetString(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json, application/json")
            setRequestProperty("User-Agent", "CineSilkPlayer/${BuildConfig.VERSION_NAME}")
        }
        return try {
            conn.connect()
            if (conn.responseCode !in 200..299) {
                error("Server returned HTTP ${conn.responseCode}")
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
        } finally {
            conn.disconnect()
        }
    }
}
