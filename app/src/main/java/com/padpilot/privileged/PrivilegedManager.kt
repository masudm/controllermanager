package com.padpilot.privileged

import android.content.Context
import android.content.pm.PackageManager
import com.padpilot.platform.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.io.File
import java.util.concurrent.TimeUnit

enum class PrivBackend(val label: String) { ROOT("Root (su)"), SHIZUKU("Shizuku") }

data class PrivState(
    val suPresent: Boolean = false,
    val rootGranted: Boolean = false,
    val rootEnabledByUser: Boolean = false,
    val shizukuInstalled: Boolean = false,
    val shizukuRunning: Boolean = false,
    val shizukuGranted: Boolean = false,
    val shizukuUid: Int? = null,
    val lastError: String? = null,
) {
    val best: PrivBackend?
        get() = when {
            rootGranted -> PrivBackend.ROOT
            shizukuGranted -> PrivBackend.SHIZUKU
            else -> null
        }
}

data class ExecResult(val code: Int, val out: String, val err: String) {
    val ok get() = code == 0
    override fun toString() = "exit=$code out=${out.take(300)} err=${err.take(300)}"
}

/**
 * Optional power-user backends. Nothing here runs unless the user turns it on in Power tools,
 * so normal users never see a root prompt.
 *
 * Both backends run the same helper ([PrivilegedMain]) from our own APK with `app_process`,
 * as root (uid 0) or as the shell user (uid 2000) via Shizuku.
 */
class PrivilegedManager(private val context: Context) {
    private val prefs = context.getSharedPreferences("privileged", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(PrivState())
    val state: StateFlow<PrivState> = _state.asStateFlow()

    private val shizukuListener = Shizuku.OnRequestPermissionResultListener { _, result ->
        AppLog.i("Priv", "Shizuku permission result $result")
        refresh()
    }

    fun start() {
        try {
            Shizuku.addRequestPermissionResultListener(shizukuListener)
            Shizuku.addBinderReceivedListenerSticky { refresh() }
            Shizuku.addBinderDeadListener { refresh() }
        } catch (t: Throwable) {
            AppLog.w("Priv", "Shizuku listeners", t)
        }
        refresh()
    }

    fun refresh() {
        val running = try { Shizuku.pingBinder() } catch (_: Throwable) { false }
        val granted = running && try {
            !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) { false }
        _state.update {
            it.copy(
                suPresent = suPresent(),
                rootEnabledByUser = prefs.getBoolean(KEY_ROOT, false),
                shizukuInstalled = isInstalled(SHIZUKU_PACKAGE),
                shizukuRunning = running,
                shizukuGranted = granted,
                shizukuUid = if (running) try { Shizuku.getUid() } catch (_: Throwable) { null } else null,
            )
        }
    }

    /** Called at startup: re-acquire root only if the user enabled it before. */
    suspend fun restore() {
        if (prefs.getBoolean(KEY_ROOT, false) && suPresent()) requestRoot()
    }

    suspend fun requestRoot(): Boolean {
        val r = execRoot("id")
        val ok = r.ok && r.out.contains("uid=0")
        prefs.edit().putBoolean(KEY_ROOT, ok).apply()
        _state.update { it.copy(rootGranted = ok, rootEnabledByUser = ok, lastError = if (ok) null else "su: $r") }
        AppLog.i("Priv", "root request -> $ok")
        return ok
    }

    fun disableRoot() {
        prefs.edit().putBoolean(KEY_ROOT, false).apply()
        _state.update { it.copy(rootGranted = false, rootEnabledByUser = false) }
    }

    fun requestShizuku() {
        try {
            if (Shizuku.pingBinder()) Shizuku.requestPermission(REQUEST_CODE)
        } catch (t: Throwable) {
            _state.update { it.copy(lastError = "Shizuku: ${t.message}") }
        }
    }

    /** Runs a shell command with the best available backend. */
    suspend fun exec(command: String, backend: PrivBackend? = _state.value.best): ExecResult = when (backend) {
        PrivBackend.ROOT -> execRoot(command)
        PrivBackend.SHIZUKU -> execShizuku(command)
        null -> ExecResult(-1, "", "no privileged backend enabled")
    }

    /** Runs [PrivilegedMain] with [args] as root/shell. */
    suspend fun helper(vararg args: String, backend: PrivBackend? = _state.value.best): ExecResult {
        val apk = context.applicationInfo.sourceDir
        val quoted = args.joinToString(" ") { "'" + it.replace("'", "'\\''") + "'" }
        val cmd = "CLASSPATH='$apk' app_process /system/bin ${PrivilegedMain::class.java.name} $quoted"
        return exec(cmd, backend).also { AppLog.i("Priv", "helper ${args.firstOrNull()} via $backend -> $it") }
    }

    // ---------- backends ----------

    private suspend fun execRoot(command: String): ExecResult = runProcess(listOf("su", "-c", command))

    private suspend fun execShizuku(command: String): ExecResult = withContext(Dispatchers.IO) {
        try {
            // Shizuku.newProcess is private in API 13 but still the simplest way to run a
            // command; reflection is the documented workaround for small tools.
            val m = Shizuku::class.java.getDeclaredMethod(
                "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java
            )
            m.isAccessible = true
            val p = m.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
            collect(p)
        } catch (t: Throwable) {
            ExecResult(-1, "", "shizuku: ${t.cause?.message ?: t.message}")
        }
    }

    private suspend fun runProcess(cmd: List<String>): ExecResult = withContext(Dispatchers.IO) {
        try {
            collect(ProcessBuilder(cmd).start())
        } catch (t: Throwable) {
            ExecResult(-1, "", t.message ?: t.javaClass.simpleName)
        }
    }

    private suspend fun collect(p: Process): ExecResult = withContext(Dispatchers.IO) {
        val result = withTimeoutOrNull(20_000) {
            val out = p.inputStream.bufferedReader().readText()
            val err = p.errorStream.bufferedReader().readText()
            p.waitFor(5, TimeUnit.SECONDS)
            ExecResult(p.exitValue(), out.trim(), err.trim())
        }
        result ?: run { p.destroy(); ExecResult(-1, "", "timeout") }
    }

    private fun suPresent(): Boolean =
        listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/debug_ramdisk/su", "/data/adb/ksu/bin/su", "/su/bin/su")
            .any { File(it).exists() } ||
            (System.getenv("PATH") ?: "").split(':').any { File(it, "su").exists() }

    private fun isInstalled(pkg: String) = try {
        context.packageManager.getPackageInfo(pkg, 0); true
    } catch (_: Exception) { false }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val KEY_ROOT = "root_enabled"
        private const val REQUEST_CODE = 4711
    }
}
