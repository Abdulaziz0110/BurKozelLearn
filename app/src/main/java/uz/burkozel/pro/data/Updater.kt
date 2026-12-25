package uz.burkozel.pro.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import uz.burkozel.pro.BurkozelApp
import uz.burkozel.pro.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Description of the newest release (version.json next to the APK). */
data class Release(val code: Int, val name: String, val sha256: String, val size: Long, val notes: List<String>) {
    companion object {
        /** Null when the file is not a proper description. */
        fun parse(s: String): Release? = try {
            val j = JSONObject(s)
            val n = j.optJSONArray("notes")
            Release(j.getInt("versionCode"), j.getString("versionName"), j.getString("sha256").lowercase(), j.optLong("size"), List(n?.length() ?: 0) { n?.optString(it) ?: "" })
                .takeIf { it.code > 0 && it.sha256.length == 64 }
        } catch (e: JSONException) {
            null
        }
    }
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data class Ready(val release: Release, val file: File) : UpdateState
    data class Installing(val release: Release) : UpdateState
    data class Failed(val reason: Reason) : UpdateState

    enum class Reason { NETWORK, DAMAGED, INSTALL }
}

/**
 * Updates the application from GitHub Releases. The check is made when the application is opened, at most once in six hours.
 * A downloaded version is installed when the application goes to the background, or when the user asks for it.
 */
class Updater(
    private val context: Context,
    private val scope: CoroutineScope,
    private val base: String = "https://github.com/${BuildConfig.REPO}/releases/latest/download/",
    private val current: Int = BuildConfig.VERSION_CODE,
    /** Called before an installation: saves a copy of the data. */
    private val beforeInstall: suspend () -> Unit = {},
) {
    private val prefs = context.getSharedPreferences("update", Context.MODE_PRIVATE)
    private val dir = File(context.cacheDir, "update")
    private val flow = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = flow

    /** A game is going on: the installation would close it. */
    var playing: () -> Boolean = { false }

    private var job: Job? = null
    private val busy get() = flow.value.let { it is UpdateState.Checking || it is UpdateState.Downloading || it is UpdateState.Installing }

    /** The application has come to the foreground. */
    fun opened(now: Long = System.currentTimeMillis()) {
        if (busy || flow.value is UpdateState.Ready) return
        val last = prefs.getLong(LAST, 0)
        if (now - last in 0 until PERIOD && flow.value !is UpdateState.Available && prefs.getInt(PENDING, 0) <= current) return
        check(false)
    }

    fun check(manual: Boolean) {
        if (busy) return
        flow.value = UpdateState.Checking
        job = scope.launch {
            val r = try {
                withContext(Dispatchers.IO) { fetch() }
            } catch (e: IOException) {
                flow.value = if (manual) UpdateState.Failed(UpdateState.Reason.NETWORK) else UpdateState.Idle
                return@launch
            }
            prefs.edit().putLong(LAST, System.currentTimeMillis()).apply()
            if (r == null || r.code <= current) {
                flow.value = if (manual) UpdateState.UpToDate else UpdateState.Idle
                withContext(Dispatchers.IO) { dir.deleteRecursively() }
                return@launch
            }
            flow.value = UpdateState.Available(r)
            // the file is small, but mobile data belongs to the user
            if (!manual && !metered()) load(r)
        }
    }

    /** The user has pressed "update". */
    fun update() {
        when (val s = flow.value) {
            is UpdateState.Available -> job = scope.launch { if (load(s.release)) install() }
            is UpdateState.Ready -> scope.launch { install() }
            else -> Unit
        }
    }

    /** The application has gone to the background: a good moment for a silent installation. */
    fun closed() {
        if (playing() || Build.VERSION.SDK_INT < 31 || flow.value !is UpdateState.Ready || !canInstall()) return
        if (prefs.getInt(ASKED, 0) == (flow.value as? UpdateState.Ready)?.release?.code) return
        scope.launch { install() }
    }

    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun permissionSettings(): Intent = Intent(ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))

    private fun metered(): Boolean = context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: true

    private fun open(name: String): HttpURLConnection {
        val c = URL(base + name).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.useCaches = false
        c.setRequestProperty("User-Agent", "Burkozel")
        return c
    }

    /** Null when nothing has been released yet. */
    private fun fetch(): Release? {
        val c = open("version.json")
        try {
            val code = c.responseCode
            if (code == 404) return null
            if (code != 200) throw IOException("HTTP $code")
            return Release.parse(c.inputStream.bufferedReader().use { it.readText() })
        } finally {
            c.disconnect()
        }
    }

    private suspend fun load(r: Release): Boolean {
        flow.value = UpdateState.Downloading(r, 0f)
        val f = File(dir, "Burkozel-${r.code}.apk")
        val end = withContext(Dispatchers.IO) {
            try {
                dir.mkdirs()
                dir.listFiles()?.forEach { if (it != f) it.delete() }
                if (!(f.isFile && hash(f) == r.sha256)) download(r, f)
                if (hash(f) == r.sha256) UpdateState.Ready(r, f) else {
                    f.delete()
                    UpdateState.Failed(UpdateState.Reason.DAMAGED)
                }
            } catch (e: IOException) {
                f.delete()
                UpdateState.Failed(UpdateState.Reason.NETWORK)
            }
        }
        if (end is UpdateState.Ready) prefs.edit().putInt(PENDING, r.code).apply()
        flow.value = end
        return end is UpdateState.Ready
    }

    private fun download(r: Release, f: File) {
        val c = open("Burkozel.apk")
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: r.size
            var done = 0L
            var shown = 0f
            c.inputStream.use { i ->
                f.outputStream().use { o ->
                    val b = ByteArray(64 * 1024)
                    while (true) {
                        val n = i.read(b)
                        if (n < 0) break
                        o.write(b, 0, n)
                        done += n
                        val p = if (total > 0) (done.toFloat() / total).coerceAtMost(1f) else 0f
                        if (p - shown > 0.02f) {
                            shown = p
                            flow.value = UpdateState.Downloading(r, p)
                        }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
    }

    private suspend fun install() {
        val s = flow.value as? UpdateState.Ready ?: return
        flow.value = UpdateState.Installing(s.release)
        try {
            beforeInstall()
            withContext(Dispatchers.IO) { commit(s.file) }
        } catch (e: IOException) {
            flow.value = UpdateState.Failed(UpdateState.Reason.INSTALL)
        } catch (e: SecurityException) {
            flow.value = UpdateState.Failed(UpdateState.Reason.INSTALL)
        }
    }

    private fun commit(f: File) {
        val installer = context.packageManager.packageInstaller
        val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        p.setAppPackageName(context.packageName)
        p.setSize(f.length())
        if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = installer.createSession(p)
        installer.openSession(id).use { s ->
            s.openWrite("base.apk", 0, f.length()).use { o ->
                f.inputStream().use { it.copyTo(o) }
                s.fsync(o)
            }
            val i = Intent(context, InstallReceiver::class.java).setPackage(context.packageName)
            // the system writes the result into the intent
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            s.commit(PendingIntent.getBroadcast(context, id, i, flags).intentSender)
        }
    }

    /** Answer of the system about the installation. */
    fun answered(status: Int, confirm: Intent?) {
        val s = flow.value
        val r = (s as? UpdateState.Installing)?.release ?: (s as? UpdateState.Ready)?.release ?: return
        val f = File(dir, "Burkozel-${r.code}.apk")
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // the system wants to ask: next time only on request, not in the background
                prefs.edit().putInt(ASKED, r.code).apply()
                flow.value = UpdateState.Ready(r, f)
                if (confirm != null && !hidden) context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> flow.value = UpdateState.Idle
            PackageInstaller.STATUS_FAILURE_ABORTED -> flow.value = UpdateState.Ready(r, f)
            else -> flow.value = UpdateState.Failed(UpdateState.Reason.INSTALL)
        }
    }

    /** The application is not on the screen. */
    @Volatile
    var hidden = true

    companion object {
        const val PERIOD = 6 * 60 * 60 * 1000L
        private const val LAST = "last"
        private const val ASKED = "asked"

        /** Version that has been downloaded but not installed yet. */
        private const val PENDING = "pending"

        fun hash(f: File): String {
            val d = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { i ->
                val b = ByteArray(64 * 1024)
                while (true) {
                    val n = i.read(b)
                    if (n < 0) break
                    d.update(b, 0, n)
                }
            }
            return d.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

/** Receives the result of an installation from the system. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? BurkozelApp ?: return
        val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }
        app.container.updater.answered(intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE), confirm)
    }
}
