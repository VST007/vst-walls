package com.vst.walls.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.IntentCompat
import com.vst.walls.BuildConfig
import com.vst.walls.data.AppLinks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed interface UpdateState {
    /** Nothing newer, or not checked yet. */
    data object None : UpdateState

    sealed interface Found : UpdateState { val release: AppRelease }
    data class Available(override val release: AppRelease) : Found
    /** @param progress 0..1, or null while the size is unknown. */
    data class Downloading(override val release: AppRelease, val progress: Float?) : Found
    data class Installing(override val release: AppRelease) : Found
    data class Failed(override val release: AppRelease, val message: String) : Found
}

enum class UpdateCheck { FOUND, NEWEST, FAILED }

/** An answer from a server, or from a file inside a test build. [length] is -1 if unknown. */
class Download(val length: Long, val stream: InputStream)

/**
 * Looks for a newer version, downloads it and hands it to Android, which checks that it is signed with the same key
 * and installs it over this one. Nothing is downloaded before the user taps Update.
 */
class Updater(
    private val context: Context,
    private val installed: Int = BuildConfig.VERSION_CODE,
    private val open: (String) -> Download = { openUrl(context, it) },
) {
    companion object {
        @Volatile private var instance: Updater? = null

        fun get(context: Context): Updater = instance ?: synchronized(this) {
            instance ?: Updater(context.applicationContext).also { instance = it }
        }

        private const val ASSET = "asset:"

        private fun openUrl(context: Context, url: String): Download {
            // Test builds carry their own pretend update, see android.yml.
            if (BuildConfig.DEBUG && url.startsWith(ASSET)) return Download(-1, context.assets.open(url.removePrefix(ASSET)))
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("User-Agent", "VST Walls Android")
            if (conn.responseCode != 200) {
                conn.disconnect()
                throw IOException("HTTP ${conn.responseCode}")
            }
            return Download(conn.contentLengthLong, conn.inputStream)
        }
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow<UpdateState>(UpdateState.None)
    val state: StateFlow<UpdateState> = _state

    /**
     * Quiet on purpose: without internet there is simply no notice. Only the button in the About sheet tells how it went.
     *
     * @param again asks the server also when a new version is already known, because there may be an even newer one.
     */
    suspend fun check(again: Boolean = false): UpdateCheck {
        val known = _state.value
        if (known is UpdateState.Downloading || known is UpdateState.Installing) return UpdateCheck.FOUND
        if (known != UpdateState.None && !again) return UpdateCheck.FOUND
        val release = withContext(Dispatchers.IO) {
            runCatching {
                val text = open(BuildConfig.UPDATE_URL).stream.use { it.readBytes().decodeToString() }
                json.decodeFromString(AppRelease.serializer(), text)
            }.getOrNull()
        }
        if (_state.value != known) return UpdateCheck.FOUND // the user tapped Update in the meantime
        if (release == null) return if (known == UpdateState.None) UpdateCheck.FAILED else UpdateCheck.FOUND
        if (release.versionCode > installed && trusted(release.apk)) {
            _state.value = UpdateState.Available(release)
            return UpdateCheck.FOUND
        }
        _state.value = UpdateState.None
        withContext(Dispatchers.IO) { folder.deleteRecursively() } // the update that was just installed
        return UpdateCheck.NEWEST
    }

    /** Only files from the app's own releases, whatever app.json says. */
    private fun trusted(apk: String) =
        apk.startsWith("${AppLinks.REPO}/releases/download/") || (BuildConfig.DEBUG && apk.startsWith(ASSET))

    suspend fun update() {
        val found = _state.value as? UpdateState.Found ?: return
        if (found is UpdateState.Downloading) return
        val release = found.release
        _state.value = UpdateState.Downloading(release, null)
        try {
            val apk = withContext(Dispatchers.IO) { download(release) }
            _state.value = UpdateState.Installing(release)
            runCatching { withContext(Dispatchers.IO) { install(apk) } }.onFailure { onResult(PackageInstaller.STATUS_FAILURE) }
        } catch (e: CancellationException) {
            _state.value = UpdateState.Available(release)
            throw e
        } catch (e: WrongFile) {
            _state.value = UpdateState.Failed(release, "The download was damaged, so nothing was installed. Please try again.")
        } catch (e: Exception) {
            _state.value = UpdateState.Failed(release, "The update couldn\u2019t be downloaded. Check your internet connection and free storage.")
        }
    }

    private class WrongFile : IOException()

    private val folder get() = File(context.cacheDir, "update")

    /** The checked APK. A finished download is used again, for example after Android restarted the app. */
    internal fun download(release: AppRelease): File {
        val apk = File(folder, "${release.versionCode}.apk")
        if (apk.exists() && sha256(apk).equals(release.sha256, ignoreCase = true)) return apk
        folder.deleteRecursively()
        folder.mkdirs()
        val digest = MessageDigest.getInstance("SHA-256")
        val part = File(folder, "part")
        val answer = open(release.apk)
        answer.stream.use { input ->
            part.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                var shown = -1
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    digest.update(buffer, 0, n)
                    done += n
                    val percent = if (answer.length > 0) (done * 100 / answer.length).toInt().coerceAtMost(100) else -1
                    if (percent != shown) {
                        shown = percent
                        _state.value = UpdateState.Downloading(release, if (percent < 0) null else percent / 100f)
                    }
                }
            }
        }
        if (!hex(digest).equals(release.sha256, ignoreCase = true)) {
            part.delete()
            throw WrongFile()
        }
        kotlin.check(part.renameTo(apk))
        return apk
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return hex(digest)
    }

    private fun hex(digest: MessageDigest) = digest.digest().joinToString("") { "%02x".format(it) }

    private fun install(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            // An app may update itself without a second question from Android 12 on. The phone can still decide to ask.
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("app", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                // Mutable, because Android adds the result to it.
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val result = PendingIntent.getBroadcast(context, id, Intent(context, InstallResultReceiver::class.java), flags)
                session.commit(result.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    /** How the install went. After a success Android closes the app, so there is nothing to show. */
    fun onResult(status: Int) {
        val release = (_state.value as? UpdateState.Found)?.release ?: return
        _state.value = when (status) {
            PackageInstaller.STATUS_SUCCESS -> UpdateState.None
            PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateState.Available(release) // the user said no
            PackageInstaller.STATUS_FAILURE_BLOCKED ->
                UpdateState.Failed(release, "Your phone blocked the update. On a Samsung phone, Auto Blocker may be on.")
            PackageInstaller.STATUS_FAILURE_STORAGE -> UpdateState.Failed(release, "There isn\u2019t enough free storage for the update.")
            else -> UpdateState.Failed(release, "Android couldn\u2019t install the update. You can get it from the download page instead.")
        }
    }
}

/** Android reports here: either it wants the user to confirm, or the install is over. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val question = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
            val asked = question != null &&
                runCatching { context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
            if (!asked) Updater.get(context).onResult(PackageInstaller.STATUS_FAILURE)
        } else {
            Updater.get(context).onResult(status)
        }
    }
}
