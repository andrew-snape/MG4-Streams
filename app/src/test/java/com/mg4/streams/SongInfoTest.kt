package com.mg4.streams

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongInfoTest {

    @Test fun parse() {
        assertEquals(Song("Tame Impala", "Borderline"), SongInfo.parse(" Tame Impala - Borderline "))
        assertEquals(Song("Ruel", "Painkiller - Live"), SongInfo.parse("Ruel – Painkiller - Live"))
        assertEquals(Song("INXS", "Need You Tonight"),
            SongInfo.parse("INXS - text=\"Need You Tonight\" song_spot=\"M\" MediaBaseId=\"123\""))
        assertNull(SongInfo.parse("The Hack-a-thon"))
        assertNull(SongInfo.parse(" - Song"))
    }

    @Test fun line() {
        assertEquals("Ruel - Painkiller", SongInfo.line("Ruel – Painkiller", "Example FM"))
        assertEquals("Breakfast with Sam", SongInfo.line("Breakfast with Sam", "Example FM"))
        assertNull(SongInfo.line("EXAMPLE FM ", "Example FM"))
        assertNull(SongInfo.line(" - ", "Example FM"))
        assertNull(SongInfo.line("", "Example FM"))
        assertNull(SongInfo.line(null, null))
        assertNull(SongInfo.line(" - text=\"\" song_spot=\"T\"", "Example FM"))
    }

    @Test fun joinId3() {
        assertEquals("Ruel - Painkiller", SongInfo.join("Painkiller", "Ruel"))
        assertEquals("Painkiller", SongInfo.join("Painkiller", " "))
        assertNull(SongInfo.join(null, "Ruel"))
    }

    @Test fun fromSegment() {
        assertEquals("Ruel - Painkiller", SongInfo.fromSegment("title=\"Painkiller\",artist=\"Ruel\",url=\"x\""))
        assertNull(SongInfo.fromSegment("title=\"\",artist=\"\""))
        assertNull(SongInfo.fromSegment("no desc"))
        assertNull(SongInfo.fromSegment("subtitle=\"A\",artist=\"B\""))
        assertNull(SongInfo.fromSegment(null))
    }

    @Test fun sessionText() {
        assertEquals(SongInfo.Text("Painkiller", "Ruel", "Example FM"),
            SongInfo.sessionText("Example FM", "Pop", "Ruel - Painkiller"))
        assertEquals(SongInfo.Text("Breakfast with Sam", "Example FM", null),
            SongInfo.sessionText("Example FM", "Pop", "Breakfast with Sam"))
        assertEquals(SongInfo.Text("Example FM", "Pop", null), SongInfo.sessionText("Example FM", "Pop", null))
    }
}
