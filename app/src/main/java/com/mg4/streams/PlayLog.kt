package com.mg4.streams

import android.content.Context
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * What playback did: stations started, stalls, errors, reconnects, network and relay changes. Kept
 * on the head unit across restarts and saved with Settings > Save report to USB, because there is
 * no other way to see why a station failed in the car. Station names and server names only, never
 * full addresses (a private playlist's address can contain a password).
 */
object PlayLog {

    private const val MAX_BYTES = 256 * 1024
    private val time = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "playlog").apply { isDaemon = true } }
    @Volatile private var file: File? = null

    fun install(context: Context) {
        if (file == null) file = File(context.applicationContext.filesDir, "playlog.txt")
    }

    fun add(text: String) {
        val f = file ?: return
        val line = "${time.format(LocalDateTime.now())}  ${text.replace('\n', ' ')}\n"
        writer.execute {
            runCatching {
                if (f.length() > MAX_BYTES) f.writeText(newestHalf(f.readText()))
                f.appendText(line)
            }
        }
    }

    /** Everything kept, oldest first. Blocks briefly: call off the UI thread. */
    fun text(): String {
        val f = file ?: return ""
        return runCatching {
            writer.submit<String> { if (f.exists()) f.readText() else "" }.get(5, TimeUnit.SECONDS)
        }.getOrDefault("")
    }

    /** The second half of [text], from the start of a line. */
    internal fun newestHalf(text: String): String = text.substring(text.length / 2).substringAfter('\n')
}
