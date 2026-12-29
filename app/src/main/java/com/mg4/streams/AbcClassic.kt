package com.mg4.streams

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.OffsetDateTime
import org.json.JSONObject

/**
 * What ABC Classic is playing. Its stream carries no titles, so this reads the ABC's public
 * now-playing feed. Nothing is sent but the request itself. Blocking: call [now] off the main thread.
 */
object AbcClassic {

    /** The piece on air ([line] is null between pieces), its album's cover, and when to ask again. */
    data class Playing(val line: String?, val cover: String?, val nextCheckMs: Long)

    private const val FEED = "https://music.abcradio.net.au/api/v1/plays/classic/now.json"
    private val STREAM = Regex("radio-abc-classic\\.|/hls/classic(fm)?(nsw|vic|qld|sa|wa|tas|nt|act)?\\.m3u8", RegexOption.IGNORE_CASE)

    fun isStation(name: String?, url: String?): Boolean =
        name?.trim().equals("ABC Classic", ignoreCase = true) || url != null && STREAM.containsMatchIn(url)

    fun now(): Playing {
        val connection = URL(FEED).openConnection() as HttpURLConnection
        connection.connectTimeout = 6_000
        connection.readTimeout = 8_000
        try {
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            val body = String(connection.inputStream.use { it.readBytes() }, Charsets.UTF_8)
            // The server's clock: the car's can be wrong.
            return parse(body, connection.date.takeIf { it > 0 } ?: System.currentTimeMillis())
        } finally {
            connection.disconnect()
        }
    }

    fun parse(json: String, nowMs: Long): Playing {
        val feed = JSONObject(json)
        val next = time(feed, "next_updated")?.let { it - nowMs } ?: MIN_CHECK_MS
        val wait = next.coerceIn(MIN_CHECK_MS, MAX_CHECK_MS)
        val play = feed.optJSONObject("now") ?: return Playing(null, null, wait)
        val recording = play.optJSONObject("recording")
        // The feed keeps the last piece while a presenter talks: drop it once it must be over.
        val start = time(play, "played_time")
        val seconds = recording?.optLong("duration")?.takeIf { it > 0 } ?: UNKNOWN_LENGTH_S
        if (start == null || nowMs > start + seconds * 1000 + STREAM_DELAY_MS) return Playing(null, null, wait)
        val summary = play.optJSONObject("summary")
        val title = text(summary, "title") ?: return Playing(null, null, wait)
        val line = text(summary, "artist")?.let { Song(composer(it), title).line } ?: title
        return Playing(line, cover(recording), wait)
    }

    /** "Strauss, Johann II" -> "Johann Strauss II"; several are separated by "|". */
    fun composer(text: String): String = text.split("|").joinToString(" & ") { one ->
        val parts = one.split(",").map { it.trim() }
        if (parts.size != 2 || parts.any { it.isEmpty() }) return@joinToString one.trim()
        val suffix = Regex("\\s+(I{1,3}|IV|Jr\\.?|Sr\\.?)$").find(parts[1])?.value.orEmpty()
        "${parts[1].removeSuffix(suffix)} ${parts[0]}$suffix"
    }

    /** The recording's own album cover; ABC concert recordings have none. */
    private fun cover(recording: JSONObject?): String? {
        val releases = recording?.optJSONArray("releases") ?: return null
        for (i in 0 until releases.length()) {
            val art = releases.optJSONObject(i)?.optJSONArray("artwork")?.optJSONObject(0) ?: continue
            val sizes = art.optJSONArray("sizes")
            val fit = (0 until (sizes?.length() ?: 0)).mapNotNull { sizes?.optJSONObject(it) }
                .filter { it.optInt("width") >= COVER_PX && it.optInt("width") == it.optInt("height") }
                .minByOrNull { it.optInt("width") }
            (text(fit, "url") ?: text(art, "url"))?.takeIf { it.startsWith("https://") }?.let { return it }
        }
        return null
    }

    private fun text(from: JSONObject?, name: String): String? =
        if (from == null || from.isNull(name)) null else from.optString(name).trim().ifEmpty { null }

    private fun time(from: JSONObject, name: String): Long? =
        text(from, name)?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }

    const val MIN_CHECK_MS = 30_000L
    const val MAX_CHECK_MS = 120_000L
    /** The stream runs behind the studio. */
    private const val STREAM_DELAY_MS = 60_000L
    private const val UNKNOWN_LENGTH_S = 900L
    private const val COVER_PX = 340
}
