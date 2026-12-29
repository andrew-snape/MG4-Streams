package com.mg4.streams

/** A song as artist and title. */
data class Song(val artist: String, val title: String) {
    /** The usual one-line form, as shown in the app and used for the cover lookup. */
    val line: String get() = "$artist - $title"
}

/**
 * Reads the song out of what stations send, and decides what the media session says about it
 * (SnapeOS's media card and driver's display, the notification). Pure, for the tests.
 */
object SongInfo {

    /** What the session shows. */
    data class Text(val title: String?, val artist: String?, val album: String?)

    private val DASH = Regex("\\s[-–—]\\s")
    /** iHeart stations: `Artist - text="Song" song_spot="M" MediaBaseId="123"`. */
    private val IHEART = Regex("^(.*?)\\s*-\\s*text=\"([^\"]*)\"")

    private val MARKER = Regex(
        "^(asset (start|stop)\\b|advertisement$|\\(link\\)|vt rec\\b|(sfx|toh)-)|\\d{4}-\\d\\d-\\d\\d[T ]\\d\\d:\\d\\d",
        RegexOption.IGNORE_CASE,
    )

    /** "Artist - Song", or null when [text] doesn't look like a song (a slogan, a show, an ad). */
    fun parse(text: String): Song? {
        val t = text.trim()
        IHEART.find(t)?.let { return song(it.groupValues[1], it.groupValues[2]) }
        val dash = DASH.find(t) ?: return null
        return song(t.substring(0, dash.range.first), t.substring(dash.range.last + 1))
    }

    /**
     * The line to show for a station's title text, or null for nothing: blank, only dashes, or just
     * the station's own name.
     */
    fun line(text: String?, station: String?): String? {
        val t = text?.trim().orEmpty()
        if (isMarker(t)) return null
        if (t.none { it.isLetterOrDigit() } || t.equals(station?.trim(), ignoreCase = true)) return null
        parse(t)?.let { return it.line }
        return if (t.contains("text=\"")) null else t
    }

    /** The station's own labels, not songs: "Asset Stop 00:00 2026-12-29T00:38:22Z", "(Link) - NEWS", "SFX-WOOSH". */
    private fun isMarker(text: String): Boolean = MARKER.containsMatchIn(text)

    /** Title and artist sent separately (ID3 tags in HLS). */
    fun join(title: String?, artist: String?): String? {
        val t = title?.trim()?.ifEmpty { null } ?: return null
        return artist?.trim()?.ifEmpty { null }?.let { Song(it, t).line } ?: t
    }

    /**
     * The song named in an HLS playlist's segment (`#EXTINF:10,title="Song",artist="Artist"`), or
     * null. Other segment titles are file names or "no desc", so only this form counts.
     */
    fun fromSegment(title: String?): String? {
        fun value(name: String) = Regex("(?:^|[,\\s])$name=\"([^\"]*)\"").find(title.orEmpty())?.groupValues?.get(1)
        return song(value("artist").orEmpty(), value("title").orEmpty())?.line
    }

    /**
     * With a song: its title, its artist, and the station as the album. With other text (a show or a
     * slogan): the text, and the station below. Otherwise the station and its [group].
     */
    fun sessionText(station: String?, group: String?, line: String?): Text {
        if (line == null) return Text(station, group, null)
        val song = parse(line) ?: return Text(line, station, null)
        return Text(song.title, song.artist, station)
    }

    private fun song(artist: String, title: String): Song? {
        val a = artist.trim()
        val t = title.trim()
        return if (a.isEmpty() || t.isEmpty()) null else Song(a, t)
    }
}
