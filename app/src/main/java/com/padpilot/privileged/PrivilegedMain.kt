package com.padpilot.privileged

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.os.Looper
import java.io.File
import java.io.FileOutputStream

/**
 * Entry point run OUTSIDE the app, by `app_process` as root or as the shell user:
 *
 *   CLASSPATH=<apk> app_process /system/bin com.padpilot.privileged.PrivilegedMain <command> [args]
 *
 * Processes started this way aren't subject to app hidden-API restrictions, and root/shell
 * pass most Bluetooth permission checks. Output is line based: "OK ..." or "ERR ...".
 *
 * Commands:
 *   unbond <MAC>              remove a pairing
 *   bt-off | bt-on            toggle the adapter
 *   hidraw-list               list /dev/hidraw* with their HID ids and names
 *   hidraw-write <node> <hex> write an output report to a hidraw node
 */
@SuppressLint("MissingPermission", "PrivateApi")
object PrivilegedMain {
    @JvmStatic
    fun main(args: Array<String>) {
        try {
            if (Looper.myLooper() == null) Looper.prepare()
            val code = when (args.getOrNull(0)) {
                "unbond" -> unbond(args[1])
                "bt-off" -> toggle(false)
                "bt-on" -> toggle(true)
                "hidraw-list" -> hidrawList()
                "hidraw-write" -> hidrawWrite(args[1], args[2])
                else -> { println("ERR unknown command ${args.toList()}"); 2 }
            }
            System.out.flush()
            System.exit(code)
        } catch (t: Throwable) {
            println("ERR ${t.javaClass.simpleName}: ${t.message}")
            System.exit(1)
        }
    }

    /**
     * Without a Context, BluetoothAdapter needs an attribution source on Android 12+.
     * Try the default first, then one that names the shell package.
     * (Lint's BlockedPrivateApi check assumes app code; this runs under app_process, where the
     * app hidden-API policy doesn't apply.)
     */
    @SuppressLint("BlockedPrivateApi", "SoonBlockedPrivateApi")
    private fun adapter(): BluetoothAdapter {
        try {
            @Suppress("DEPRECATION")
            BluetoothAdapter.getDefaultAdapter()?.let { return it }
        } catch (_: Throwable) {}
        val attrCls = Class.forName("android.content.AttributionSource\$Builder")
        val builder = attrCls.getConstructor(Int::class.javaPrimitiveType).newInstance(android.os.Process.myUid())
        attrCls.getMethod("setPackageName", String::class.java).invoke(builder, "com.android.shell")
        val source = attrCls.getMethod("build").invoke(builder)
        val m = BluetoothAdapter::class.java.getDeclaredMethod("createAdapter", Class.forName("android.content.AttributionSource"))
        m.isAccessible = true
        return m.invoke(null, source) as BluetoothAdapter
    }

    private fun unbond(mac: String): Int {
        val device: BluetoothDevice = adapter().getRemoteDevice(mac.uppercase())
        val ok = BluetoothDevice::class.java.getMethod("removeBond").invoke(device) as Boolean
        println(if (ok) "OK removeBond accepted" else "ERR removeBond returned false")
        return if (ok) 0 else 1
    }

    @Suppress("DEPRECATION")
    private fun toggle(on: Boolean): Int {
        val a = adapter()
        val ok = if (on) a.enable() else a.disable()
        println(if (ok) "OK" else "ERR adapter refused")
        return if (ok) 0 else 1
    }

    private fun hidrawList(): Int {
        File("/sys/class/hidraw").listFiles()?.sortedBy { it.name }?.forEach { dir ->
            val uevent = File(dir, "device/uevent").takeIf { it.canRead() }?.readText().orEmpty()
            val props = uevent.lines().mapNotNull { l -> l.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
            println("OK /dev/${dir.name}\t${props["HID_ID"] ?: ""}\t${props["HID_NAME"] ?: ""}\t${props["HID_UNIQ"] ?: ""}")
        }
        return 0
    }

    private fun hidrawWrite(node: String, hex: String): Int {
        require(node.matches(Regex("/dev/hidraw\\d+"))) { "bad node" }
        val bytes = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        FileOutputStream(node).use { it.write(bytes) }
        println("OK wrote ${bytes.size}")
        return 0
    }
}
