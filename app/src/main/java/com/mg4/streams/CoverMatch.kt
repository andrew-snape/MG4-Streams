package com.mg4.streams

import java.text.Normalizer

/** One song from Apple's search. [albumArtist] is only set when it isn't the song's own artist. */
data class CoverTrack(
    val artist: String,
    val title: String,
    val album: String,
    val albumArtist: String?,
    val albumId: Long,
    val artwork: String,
)

/**
 * Picks the album a song most likely belongs to. Apple's first result is often a compilation, a
 * soundtrack, a live recording or somebody else's version. Pure, for the tests.
 *
 * The artist and the title must both match. Of those: the version the station named, then the
 * artist's own albums ahead of singles, hits collections and various-artists albums, then the
 * album that came out first, as first sold rather than a later edition. (A track's own date is no help: compilations carry the original's.)
 */
object CoverMatch {

    /** The tracks that are this song by this artist, in Apple's order. */
    fun matching(song: Song, tracks: List<CoverTrack>): List<CoverTrack> =
        tracks.filter { artistRank(song.artist, it.artist) != null && sameTitle(song.title, it.title) && !isImitation(song, it) }

    /** The best of [tracks], or null if none is the song. [albumDates]: album id -> ISO release date. */
    fun best(song: Song, tracks: List<CoverTrack>, albumDates: Map<Long, String> = emptyMap()): CoverTrack? =
        matching(song, tracks).minWithOrNull(
            compareBy(
                { artistRank(song.artist, it.artist) },
                { versionRank(song.title, it.title) },
                { albumRank(it) },
                { albumDates[it.albumId]?.take(4) ?: "9999" },
                // Reissues often carry the original's year, with another cover.
                { REISSUE.containsMatchIn(it.album) },
                { albumDates[it.albumId] ?: "9999" },
            ),
        )

    /** 0 the same artist, 1 the same with a guest or a longer name, null somebody else. */
    private fun artistRank(wanted: String, found: String): Int? {
        if (squash(wanted) == squash(found)) return 0
        val w = credits(wanted)
        val f = credits(found)
        if (squash(wanted) in f || squash(found) in w || w.first() == f.first()) return 1
        // "Hall & Oates" is "Daryl Hall & John Oates". One word is too little to go on.
        val words = words(wanted) - "and"
        return if (words.size >= 2 && words(found).containsAll(words)) 1 else null
    }

    private fun credits(artist: String): List<String> =
        artist.split(CREDIT).map(::squash).filter { it.isNotEmpty() }.ifEmpty { listOf(squash(artist)) }

    private fun sameTitle(wanted: String, found: String): Boolean {
        val w = setOf(squash(core(wanted)), squash(wanted)) - ""
        return squash(core(found)) in w || squash(found) in w
    }

    /** The title without brackets, a guest, or a version after a dash. */
    fun core(title: String): String {
        var t = title.replace(BRACKETS, " ").replace(GUEST, "").trim()
        val dash = t.lastIndexOf(" - ")
        if (dash > 0 && VERSION_NOTE.containsMatchIn(t.substring(dash))) t = t.substring(0, dash).trim()
        return t.ifEmpty { title.trim() }
    }

    private fun versionRank(wanted: String, found: String): Int = when {
        squash(wanted) == squash(found) -> 0
        !isOtherVersion(wanted) && !isOtherVersion(found) -> 0
        isOtherVersion(wanted) && isOtherVersion(found) -> 1
        else -> 2
    }

    /** Live, demo, remix...: only as said in brackets or after a dash ("Live Forever" is a title). */
    private fun isOtherVersion(title: String): Boolean {
        val notes = BRACKETS.findAll(title).map { it.value }.toList() + title.substringAfterLast(" - ", "")
        return notes.any { OTHER_VERSION.containsMatchIn(it.replace(USUAL_VERSION, "")) }
    }

    private fun albumRank(track: CoverTrack): Int = when {
        track.albumArtist != null && artistRank(track.artist, track.albumArtist) == null -> 3
        COLLECTION.containsMatchIn(track.album) -> 2
        SINGLE.containsMatchIn(track.album) -> 1
        else -> 0
    }

    private fun isImitation(song: Song, track: CoverTrack): Boolean =
        IMITATION.containsMatchIn("${track.artist} ${track.title} ${track.album}") &&
            !IMITATION.containsMatchIn(song.line)

    private fun words(text: String): List<String> =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
            .replace("&", " and ").replace("$", "s").replace(Regex("!(?=\\p{L})"), "i") // Ke$ha, P!nk
            .replace(Regex("['’‘`´]"), "")
            .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
            .let { if (it.size > 1 && it.first() == "the") it.drop(1) else it }

    private fun squash(text: String): String = words(text).joinToString("")

    private val I = RegexOption.IGNORE_CASE
    private val BRACKETS = Regex("[(\\[][^)\\]]*[)\\]]")
    private val GUEST = Regex("\\s(feat\\.?|ft\\.?|featuring)\\s.*$", I)
    private val CREDIT = Regex("\\s*(?:,|&|\\+|/|\\s(?:and|feat\\.?|ft\\.?|featuring|with|vs\\.?|x)\\s)\\s*", I)
    private val OTHER_VERSION = Regex(
        "\\b(live|demos?|acoustic|unplugged|remix(ed)?|mix|dub|instrumental|sessions?|rehearsal|outtakes?|" +
            "version|reprise|orchestral|re-?recorded|a cappella|interlude|section|excerpt|take \\d+)\\b", I,
    )
    private val USUAL_VERSION = Regex("\\b(album|single|radio|original|lp|full length|remastered)\\s+(version|mix)\\b", I)
    private val VERSION_NOTE = Regex("\\b(live|demo|acoustic|unplugged|remix|mix|instrumental|version|edit|remaster(ed)?|mono|stereo)\\b", I)
    private val COLLECTION = Regex(
        "\\b(hits|best of|very best|essentials?|collections?|anthology|ultimate|platinum|gold|singles|" +
            "retrospective|box ?set|album edition|complete|soundtrack|motion picture|playlist|decades?)\\b", I,
    )
    private val REISSUE = Regex("\\b(edition|deluxe|expanded|anniversary|remaster(ed)?|bonus|reissue)\\b", I)
    private val SINGLE = Regex("(\\s-\\ssingle|\\sep)$|\\b(maxi[- ]single|remixes)\\b", I) // "X - Single", "X - EP", "X EP"
    private val IMITATION = Regex(
        "\\b(karaoke|tribute|lullaby|lullabies|made famous|made popular|originally performed|in the style of|cover version)\\b", I,
    )
}
