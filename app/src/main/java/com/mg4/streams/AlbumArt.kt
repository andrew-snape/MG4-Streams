package com.mg4.streams

import android.net.Uri
import android.util.LruCache
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONObject

/**
 * Looks up cover art for a stream title ("Artist - Song") with Apple's public iTunes Search API
 * (no key, no account). Sends only the title text. Blocking: call off the main thread.
 */
object AlbumArt {

    /** Song line -> artwork URL, or "" for no match, so repeats don't hit the network. */
    private val cache by lazy { LruCache<String, String>(100) }

    /** The cover for [title], or null if there's no match. Throws if Apple couldn't be reached. */
    fun lookup(title: String): Uri? {
        val term = searchTerm(title) ?: return null
        val song = SongInfo.parse(title) ?: return null
        // The whole line, so a live version and the studio one are looked up apart.
        val key = song.line.lowercase()
        synchronized(cache) { cache.get(key) }?.let { return it.ifEmpty { null }?.let(Uri::parse) }
        // Waits while a station is starting (see NetGate).
        val found = NetGate.background("Album art") { find(song, term) }
        synchronized(cache) { cache.put(key, found.orEmpty()) }
        return found?.let(Uri::parse)
    }

    private fun find(song: Song, term: String): String? = findTrack(song, term)?.let { coverUrl(it.artwork) }

    /** Apple's songs for [term], then the release dates of the albums they're on (see [CoverMatch]). */
    internal fun findTrack(song: Song, term: String): CoverTrack? {
        val tracks = CoverMatch.matching(
            song, tracksFrom(get("search?media=music&entity=song&limit=50&country=AU&term=" + URLEncoder.encode(term, "UTF-8"))),
        )
        val albums = tracks.map { it.albumId }.distinct()
        // Without the dates there is still a fair pick, so a failure here isn't one.
        val dates = if (albums.size < 2) emptyMap() else {
            runCatching { albumDatesFrom(get("lookup?country=AU&id=" + albums.joinToString(","))) }.getOrDefault(emptyMap())
        }
        return CoverMatch.best(song, tracks, dates)
    }

    private fun get(path: String): String {
        val connection = URL("https://itunes.apple.com/$path").openConnection() as HttpURLConnection
        connection.connectTimeout = 6_000
        connection.readTimeout = 8_000
        try {
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            return String(connection.inputStream.use { it.readBytes() }, Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }

    /**
     * A search term for [title], or null if it doesn't look like a song: songs come as
     * "Artist - Song"; station promos, ads and talk usually don't.
     */
    fun searchTerm(title: String): String? {
        val parsed = SongInfo.parse(title) ?: return null
        val song = CoverMatch.core(parsed.title) // no (Radio Edit), [Live]...
        return "${parsed.artist} $song".take(100)
    }

    /** The songs in a search answer. */
    fun tracksFrom(json: String): List<CoverTrack> = results(json).mapNotNull {
        val artwork = it.optString("artworkUrl100")
        if (!artwork.startsWith("https://")) return@mapNotNull null
        CoverTrack(
            it.optString("artistName"), it.optString("trackName"), it.optString("collectionName"),
            it.optString("collectionArtistName").ifEmpty { null }, it.optLong("collectionId"), artwork,
        )
    }

    /** Album id -> release date in a lookup answer. */
    fun albumDatesFrom(json: String): Map<Long, String> = results(json)
        .filter { it.optString("releaseDate").isNotEmpty() }
        .associate { it.optLong("collectionId") to it.optString("releaseDate") }

    private fun results(json: String): List<JSONObject> {
        val list = JSONObject(json).optJSONArray("results") ?: return emptyList()
        return (0 until list.length()).mapNotNull { list.optJSONObject(it) }
    }

    /** Apple's 100 px artwork address, at 600 px. */
    fun coverUrl(url: String): String = url.replace(Regex("/\\d+x\\d+bb\\."), "/600x600bb.")
}
