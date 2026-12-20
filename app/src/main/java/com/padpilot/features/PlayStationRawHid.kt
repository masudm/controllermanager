package com.padpilot.features

import com.padpilot.privileged.PrivilegedManager
import java.util.zip.CRC32

/**
 * Root-only: talk to PlayStation controllers directly through /dev/hidraw, for features
 * Android doesn't expose over Bluetooth (adaptive triggers, rumble/lights on older Android).
 *
 * Report layouts follow the Linux hid-playstation / hid-sony drivers. Bluetooth output
 * reports end with a CRC32 over a 0xA2 seed byte plus the report.
 */
object PlayStationRawHid {
    const val SONY = 0x054C
    val DUALSENSE_PIDS = setOf(0x0CE6, 0x0DF2)
    val DS4_PIDS = setOf(0x05C4, 0x09CC, 0x0BA0)

    fun isSupported(vendorId: Int, productId: Int) =
        vendorId == SONY && (productId in DUALSENSE_PIDS || productId in DS4_PIDS)

    /** Trigger effects (experimental; based on community documentation). */
    enum class TriggerEffect(val label: String, val bytes: ByteArray) {
        OFF("Off", byteArrayOf(0x05)),
        RIGID("Rigid", byteArrayOf(0x01, 0x00, 0xFF.toByte())),
        CLICK("Trigger click", byteArrayOf(0x02, 0x40, 0xA0.toByte(), 0xFF.toByte())),
        PULSE("Vibrate", byteArrayOf(0x06, 0x1E, 0xFF.toByte(), 0x00)),
    }

    private var seq = 0

    fun dualSenseReport(
        rumbleLeft: Int = 0, rumbleRight: Int = 0, rgb: Int? = null,
        rightTrigger: TriggerEffect? = null, leftTrigger: TriggerEffect? = null,
    ): ByteArray {
        val r = ByteArray(78)
        r[0] = 0x31
        r[1] = ((seq++ and 0x0F) shl 4).toByte()
        r[2] = 0x10
        val c = 3 // common block
        var flag0 = 0x01 or 0x02 // compatible vibration + haptics select
        if (rightTrigger != null) flag0 = flag0 or 0x04
        if (leftTrigger != null) flag0 = flag0 or 0x08
        r[c + 0] = flag0.toByte()
        r[c + 1] = (if (rgb != null) 0x04 else 0x00).toByte()
        r[c + 2] = rumbleRight.toByte()
        r[c + 3] = rumbleLeft.toByte()
        rightTrigger?.bytes?.copyInto(r, c + 10)
        leftTrigger?.bytes?.copyInto(r, c + 21)
        r[c + 38] = 0x04 // compatible vibration v2 (newer firmware)
        if (rgb != null) {
            r[c + 44] = (rgb shr 16 and 0xFF).toByte()
            r[c + 45] = (rgb shr 8 and 0xFF).toByte()
            r[c + 46] = (rgb and 0xFF).toByte()
        }
        return withBtCrc(r)
    }

    fun dualShock4Report(rumbleLeft: Int = 0, rumbleRight: Int = 0, rgb: Int = 0x000040): ByteArray {
        val r = ByteArray(78)
        r[0] = 0x11
        r[1] = 0xC0.toByte()
        r[3] = 0x07
        r[6] = rumbleRight.toByte()
        r[7] = rumbleLeft.toByte()
        r[8] = (rgb shr 16 and 0xFF).toByte()
        r[9] = (rgb shr 8 and 0xFF).toByte()
        r[10] = (rgb and 0xFF).toByte()
        return withBtCrc(r)
    }

    fun withBtCrc(r: ByteArray): ByteArray {
        val crc = CRC32()
        crc.update(0xA2)
        crc.update(r, 0, r.size - 4)
        val v = crc.value
        for (i in 0 until 4) r[r.size - 4 + i] = (v shr (8 * i) and 0xFF).toByte()
        return r
    }

    fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    /** Finds the hidraw node for a controller. Prefers a node whose HID_UNIQ matches its MAC. */
    suspend fun findNode(priv: PrivilegedManager, vendorId: Int, productId: Int, mac: String?): String? {
        val out = priv.helper("hidraw-list").out
        val wanted = "%08X:%08X".format(vendorId, productId)
        val rows = out.lines().filter { it.startsWith("OK ") }.map { it.removePrefix("OK ").split('\t') }
            .filter { it.size >= 2 && it[1].uppercase().endsWith(wanted) }
        return (rows.firstOrNull { mac != null && it.getOrNull(3)?.equals(mac, ignoreCase = true) == true } ?: rows.firstOrNull())
            ?.get(0)
    }

    suspend fun send(priv: PrivilegedManager, node: String, report: ByteArray): Boolean =
        priv.helper("hidraw-write", node, report.hex()).ok
}
