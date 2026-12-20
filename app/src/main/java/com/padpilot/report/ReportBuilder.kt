package com.padpilot.report

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.padpilot.BuildConfig
import com.padpilot.bluetooth.BluetoothRepository
import com.padpilot.input.ConnectedController
import com.padpilot.platform.AppLog
import com.padpilot.platform.SystemCapabilities
import com.padpilot.privileged.PrivState
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ScenarioReport(
    val profileId: String?,
    val variantId: String?,
    val stepId: String?,
    val whatHappened: String,
    val notes: String,
)

/**
 * Builds "This isn't happening" reports: a full text file saved on the device, plus a short
 * version encoded as a QR code that opens a pre-filled issue page on a phone.
 */
object ReportBuilder {

    fun buildText(
        r: ScenarioReport,
        caps: SystemCapabilities,
        priv: PrivState,
        controllers: List<ConnectedController>,
        bonded: List<com.padpilot.bluetooth.BondedDevice>,
    ): String = buildString {
        appendLine("PadPilot scenario report")
        appendLine("App: ${BuildConfig.VERSION_NAME}")
        appendLine("Device: ${caps.summary}")
        appendLine("Controller guide: ${r.profileId ?: "-"} ${r.variantId?.let { "($it)" } ?: ""}")
        appendLine("Step: ${r.stepId ?: "-"}")
        appendLine("What happened: ${r.whatHappened}")
        if (r.notes.isNotBlank()) appendLine("Notes: ${r.notes}")
        appendLine()
        appendLine("Power tools: root=${priv.rootGranted} shizuku=${priv.shizukuGranted}")
        appendLine("Connected controllers:")
        controllers.forEach { appendLine("  #${it.number} ${it.name} [${it.idLabel}] -> ${it.profile?.id ?: "unknown"}") }
        appendLine("Paired devices:")
        bonded.forEach { appendLine("  ${it.label} ${BluetoothRepository.mask(it.address)} gamepad=${it.isGamepadClass} connected=${it.connected}") }
        appendLine()
        appendLine("Recent log:")
        AppLog.recent().forEach { appendLine("  $it") }
    }

    fun save(context: Context, text: String): File {
        val dir = File(context.filesDir, "reports").apply { mkdirs() }
        val name = "report-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".txt"
        return File(dir, name).apply { writeText(text) }
    }

    /** Short URL that fits comfortably in a scannable QR code. */
    fun issueUrl(r: ScenarioReport, caps: SystemCapabilities, controllers: List<ConnectedController>): String {
        val title = "Scenario: ${r.profileId ?: "general"} / ${r.stepId ?: "-"}: ${r.whatHappened}".take(120)
        val body = buildString {
            appendLine("**What happened:** ${r.whatHappened}")
            if (r.notes.isNotBlank()) appendLine("**Notes:** ${r.notes.take(300)}")
            appendLine("**Guide:** ${r.profileId} ${r.variantId ?: ""} step `${r.stepId}`")
            appendLine("**Device:** ${caps.summary}")
            controllers.take(4).forEach { appendLine("- #${it.number} ${it.name} [${it.idLabel}]") }
            appendLine()
            appendLine("_Full report saved on the device in PadPilot's reports folder._")
        }.take(900)
        return Uri.parse(BuildConfig.REPORT_URL).buildUpon()
            .appendQueryParameter("title", title)
            .appendQueryParameter("body", body)
            .build().toString()
    }

    fun qr(content: String, size: Int = 512): Bitmap {
        val hints = mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to 1)
        val m = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
        val pixels = IntArray(m.width * m.height) { i ->
            if (m.get(i % m.width, i / m.width)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        return Bitmap.createBitmap(pixels, m.width, m.height, Bitmap.Config.ARGB_8888)
    }
}
