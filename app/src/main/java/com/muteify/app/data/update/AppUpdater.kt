package com.muteify.app.data.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import com.muteify.app.BuildConfig
import com.muteify.app.R
import com.muteify.app.core.AppInfo
import com.muteify.app.core.common.UiText
import com.muteify.app.core.network.getText
import com.muteify.app.data.local.UserPreferencesRepository
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/** Where the updater is; the UI shows it in Settings and as a dialog. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    /** The APK is downloaded and verified, waiting to be installed. */
    data class Ready(val release: Release) : UpdateState
    data class Installing(val release: Release) : UpdateState
    data class Failed(val message: UiText, val release: Release? = null) : UpdateState
}

/**
 * Keeps the app up to date from GitHub releases. When the app comes to the foreground (at
 * most every [CHECK_INTERVAL_MS]) it reads the latest release, downloads a newer APK to the cache and
 * checks it against the published SHA-256. Android then refuses any APK not signed with the
 * same key as the installed app.
 *
 * Installing restarts the app, so it is never done in the middle of a song: when Android
 * allows it without asking (Android 12+, once Muteify installed the current version
 * itself), it also happens by itself when the app goes to the background with nothing
 * playing. Either way a dialog offers it as soon as it is downloaded.
 */
class AppUpdater(
    private val context: Context,
    private val http: OkHttpClient,
    private val preferences: UserPreferencesRepository,
    private val scope: CoroutineScope,
    private val isPlaying: () -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val dir = File(context.cacheDir, "updates")
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** Whether this build looks for updates at all (debug builds only with a test source). */
    val enabled: Boolean get() = BuildConfig.UPDATES_ENABLED

    /**
     * Whether Android will install the update without a confirmation: Android 12+, and
     * Muteify installed the version that is running now.
     */
    val installsSilently: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && runCatching {
            context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName == context.packageName
        }.getOrDefault(false)

    /**
     * Called each time the app comes to the foreground, not only on a cold start: a music
     * app stays alive in the background for days. Checks when automatic updates are on and
     * the last check is older than [CHECK_INTERVAL_MS].
     */
    fun checkIfDue() {
        if (!enabled) return
        scope.launch {
            val prefs = preferences.preferences.first()
            if (!prefs.autoUpdate) return@launch
            if (clock() - preferences.lastUpdateCheck.first() < CHECK_INTERVAL_MS) return@launch
            check(manual = false)
        }
    }

    /** Checks now and downloads a newer version (the "Check for updates" button). */
    fun checkNow() {
        if (!enabled) return
        scope.launch { check(manual = true) }
    }

    private suspend fun check(manual: Boolean) {
        when (_state.value) {
            // Ready is checked again: a newer release may have come out since that download.
            UpdateState.Checking, is UpdateState.Downloading, is UpdateState.Installing -> return
            else -> Unit
        }
        val previous = _state.value
        _state.value = UpdateState.Checking
        val release = try {
            fetchLatest()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "update check failed", e)
            // A failed background check changes nothing, so a downloaded update stays offered.
            _state.value = if (manual) UpdateState.Failed(UiText.of(R.string.update_error_check)) else previous
            return
        }
        preferences.setLastUpdateCheck(clock())
        if (release == null || release.versionCode <= BuildConfig.VERSION_CODE) {
            clearDownloads(keep = null)
            _state.value = if (manual) UpdateState.UpToDate else UpdateState.Idle
            return
        }
        download(release)
    }

    private suspend fun fetchLatest(): Release? {
        val result = http.getText(
            BuildConfig.UPDATE_API,
            mapOf("Accept" to "application/vnd.github+json", "User-Agent" to AppInfo.USER_AGENT),
        )
        if (result.code == 404) return null // no release yet
        if (result.code != 200) throw IOException("GitHub answered ${result.code}")
        return json.decodeFromString<GitHubRelease>(result.body).toRelease()
    }

    private suspend fun download(release: Release) {
        val file = File(dir, AppInfo.apkFileName(release.version))
        clearDownloads(keep = file)
        try {
            val expected = release.checksumUrl?.let { url ->
                parseChecksum(http.getText(url, mapOf("User-Agent" to AppInfo.USER_AGENT)).body)
                    ?: throw IOException("unreadable checksum")
            }
            if (!(file.isFile && expected != null && sha256(file) == expected)) {
                fetchFile(release, file)
                if (expected != null && sha256(file) != expected) {
                    file.delete()
                    throw IOException("checksum mismatch")
                }
            }
            verifyPackage(file, release)
            _state.value = UpdateState.Ready(release)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "update download failed", e)
            file.delete()
            _state.value = UpdateState.Failed(UiText.of(R.string.update_error_download, release.version), release)
        }
    }

    private suspend fun fetchFile(release: Release, target: File) = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val partial = File(dir, target.name + ".part")
        val request = Request.Builder().url(release.apkUrl).header("User-Agent", AppInfo.USER_AGENT).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("download answered ${response.code}")
            val body = response.body
            val total = body.contentLength().takeIf { it > 0 } ?: release.apkSize
            var read = 0L
            var shown = -1
            body.byteStream().use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        read += n
                        val percent = if (total > 0) (read * 100 / total).toInt() else 0
                        if (percent != shown) {
                            shown = percent
                            _state.value = UpdateState.Downloading(release, percent / 100f)
                        }
                    }
                }
            }
        }
        if (!partial.renameTo(target)) throw IOException("could not save the update")
    }

    /** The APK must be Muteify, and newer than what is installed. */
    private fun verifyPackage(file: File, release: Release) {
        val info = context.packageManager.getPackageArchiveInfo(file.path, 0)
            ?: throw IOException("not an APK")
        if (info.packageName != context.packageName) throw IOException("APK of ${info.packageName}")
        val code = PackageInfoCompat.getLongVersionCode(info)
        if (code <= BuildConfig.VERSION_CODE || code != release.versionCode.toLong()) {
            throw IOException("APK version $code does not match ${release.version}")
        }
    }

    /**
     * Called when the app goes to the background. Installs a downloaded update if that
     * needs no confirmation and no music would be cut.
     */
    fun onAppBackgrounded() {
        val ready = _state.value as? UpdateState.Ready ?: return
        scope.launch {
            if (preferences.preferences.first().autoUpdate && installsSilently && !isPlaying()) install(ready.release)
        }
    }

    /** Whether Android lets Muteify install APKs; if not, [openInstallPermission] first. */
    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Opens the system page where the user allows Muteify to install updates. */
    fun openInstallPermission() {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** Installs the downloaded update (the dialog's "Update" button). */
    fun installNow() {
        val ready = _state.value as? UpdateState.Ready ?: return
        scope.launch { install(ready.release) }
    }

    private suspend fun install(release: Release) {
        val file = File(dir, AppInfo.apkFileName(release.version))
        if (!file.isFile) {
            _state.value = UpdateState.Idle
            return
        }
        _state.value = UpdateState.Installing(release)
        try {
            withContext(Dispatchers.IO) { commitSession(file) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "install failed", e)
            onInstallFailed(null)
        }
    }

    private fun commitSession(file: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("muteify.apk", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val callback = PendingIntent.getBroadcast(
                context,
                sessionId,
                Intent(context, UpdateInstallReceiver::class.java).setPackage(context.packageName),
                flags,
            )
            session.commit(callback.intentSender)
        }
    }

    /** The install did not go through: the APK stays ready for another try. */
    internal fun onInstallFailed(message: String?) {
        val release = (_state.value as? UpdateState.Installing)?.release ?: (_state.value as? UpdateState.Ready)?.release
        Log.w(TAG, "install failed: $message")
        _state.value = release?.let { UpdateState.Ready(it) } ?: UpdateState.Idle
    }

    /** The user closed Android's confirmation: wait for the next tap or launch. */
    internal fun onInstallCancelled() = onInstallFailed("cancelled")

    private fun clearDownloads(keep: File?) {
        dir.listFiles()?.filter { it != keep }?.forEach { it.delete() }
    }

    private suspend fun sha256(file: File): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val TAG = "MuteifyUpdate"
        /** Well under GitHub's 60 unauthenticated requests an hour. */
        private const val CHECK_INTERVAL_MS = 30 * 60 * 1000L
    }
}
