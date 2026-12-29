package com.mg4.streams

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoverMatchTest {
    private var id = 0L
    private fun track(artist: String, title: String, album: String, albumArtist: String? = null) =
        CoverTrack(artist, title, album, albumArtist, ++id, "https://x/$id/100x100bb.jpg")

    private fun pick(artist: String, title: String, vararg tracks: Pair<CoverTrack, String>) =
        CoverMatch.best(Song(artist, title), tracks.map { it.first }, tracks.associate { it.first.albumId to it.second })?.album

    @Test fun originalAlbumBeforeSoundtrackAndHits() {
        assertEquals("The Razors Edge", pick("AC/DC", "Thunderstruck",
            track("AC/DC", "Thunderstruck", "Iron Man 2") to "2010-04-19",
            track("AC/DC", "Thunderstruck (Live)", "Live") to "1992-10-27",
            track("AC/DC", "Thunderstruck", "The Razors Edge") to "1990-09-21"))
        assertEquals("Rumours", pick("Fleetwood Mac", "Dreams",
            track("Fleetwood Mac", "Dreams", "Greatest Hits") to "1970-01-01",
            track("Fleetwood Mac", "Dreams", "Rumours") to "1977-02-04"))
    }

    @Test fun firstEditionBeforeReissue() {
        assertEquals("Fever", pick("Kylie Minogue", "Can't Get You Out of My Head",
            track("Kylie Minogue", "Can't Get You Out of My Head", "Fever (XXV Edition)") to "2001-01-01",
            track("Kylie Minogue", "Can't Get You Out of My Head", "Fever") to "2001-10-01"))
    }

    @Test fun albumBeforeSingleAndVariousArtists() {
        assertEquals("21", pick("Adele", "Someone Like You",
            track("Adele", "Someone Like You", "Pop Party", "Various Artists") to "2010-01-01",
            track("Adele", "Someone Like You", "Someone Like You - Single") to "2011-01-01",
            track("Adele", "Someone Like You", "21") to "2011-01-24"))
    }

    @Test fun albumBeforeAnEpNamedWithoutADash() {
        assertEquals("Music Box", pick("Mariah Carey", "Dreamlover",
            track("Mariah Carey", "Dreamlover", "Dreamlover EP") to "1993-07-27",
            track("Mariah Carey", "Dreamlover", "Music Box") to "1993-08-31"))
    }

    @Test fun neverSomebodyElsesSong() {
        assertNull(pick("Foo Fighters", "Everlong",
            track("Twinkle Twinkle Little Rock Star", "Everlong", "Lullaby Versions of Foo Fighters") to "2009",
            track("Foo Fighters", "Learn to Fly", "There Is Nothing Left to Lose") to "1999",
            track("Foo Fighters Tribute Band", "Everlong", "Hits") to "2001"))
        assertNull(pick("Queen", "Dreams", track("Queen Latifah", "Dreams", "X") to "1999"))
    }

    @Test fun spellingAndGuests() {
        fun same(a: String, t: String, fa: String, ft: String) = assertEquals("A", pick(a, t, track(fa, ft, "A") to "2000"))
        same("MICHAEL BUBLE", "HAVENT MET YOU YET", "Michael Bublé", "Haven’t Met You Yet")
        same("Hall & Oates", "Maneater", "Daryl Hall & John Oates", "Maneater")
        same("Eagles", "Hotel California", "The Eagles", "Hotel California (2013 Remaster)")
        same("Pink", "So What", "P!nk", "So What")
        same("Mark Ronson ft Bruno Mars", "Uptown Funk", "Mark Ronson", "Uptown Funk (feat. Bruno Mars)")
        same("Simple Minds", "Don't You Forget About Me", "Simple Minds", "Don't You (Forget About Me)")
        same("Rolling Stones", "Satisfaction", "The Rolling Stones", "(I Can't Get No) Satisfaction")
    }

    @Test fun versionTheStationNamed() {
        val studio = track("Ruel", "Painkiller", "Free Time") to "2019"
        val live = track("Ruel", "Painkiller (Live)", "Live in Sydney") to "2018"
        assertEquals("Free Time", pick("Ruel", "Painkiller", live, studio))
        assertEquals("Live in Sydney", pick("Ruel", "Painkiller - Live", live, studio))
        // A title with the word in it isn't a live version, nor is an album.
        assertEquals("Definitely Maybe", pick("Oasis", "Live Forever", track("Oasis", "Live Forever", "Definitely Maybe") to "1994"))
    }

    @Test fun withoutAlbumDatesKeepsApplesOrder() {
        val a = track("X", "Y", "First")
        val b = track("X", "Y", "Second")
        assertEquals("First", CoverMatch.best(Song("X", "Y"), listOf(a, b))?.album)
    }
}
