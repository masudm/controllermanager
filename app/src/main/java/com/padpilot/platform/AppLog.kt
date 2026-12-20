package com.padpilot.platform

import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small in-memory log. Included in "This isn't happening" reports. */
object AppLog {
    private const val MAX = 300
    private val lines = ArrayDeque<String>()
    private val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    @Synchronized
    fun i(tag: String, msg: String) {
        Log.i("PadPilot/$tag", msg)
        lines.addLast("${fmt.format(Date())} $tag: $msg")
        while (lines.size > MAX) lines.removeFirst()
    }

    fun w(tag: String, msg: String, t: Throwable? = null) =
        i(tag, "WARN $msg${t?.let { " (${it.javaClass.simpleName}: ${it.message})" } ?: ""}")

    @Synchronized
    fun recent(n: Int = 80): List<String> = lines.toList().takeLast(n)
}
