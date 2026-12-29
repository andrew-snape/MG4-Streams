package com.mg4.streams

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastStationTest {

    private fun station(n: Int, tab: Tab = Tab.RADIO) =
        Channel("Station $n", "http://example.com/$n", null, null, source = tab)

    @Test
    fun comesBackAsKept() {
        val full = Channel("ABC \"Classic\"", "https://example.com/a?b=c", "ABC", "https://example.com/l.png", "abc.id", "UA/1", "https://ref", Tab.MY_LIST)
        val kept = LastStation.of(listOf(station(1), full, station(2)), 1)!!
        assertEquals(kept, LastStation.decode(kept.encode()))
        assertEquals(full, kept.stations[kept.index])
    }

    @Test
    fun tvAndUsbAreNeverKept() {
        assertNull(LastStation.of(listOf(station(1, Tab.TV)), 0))
        assertNull(LastStation.of(listOf(Channel("Film", "file:///usb/film.mkv", null, null, source = Tab.USB)), 0))
        // A TV channel beside it is left out, and the station stays the one chosen
        val kept = LastStation.of(listOf(station(1, Tab.TV), station(2), station(3)), 1)!!
        assertEquals(listOf(station(2), station(3)), kept.stations)
        assertEquals(0, kept.index)
    }

    @Test
    fun aLongListKeepsTheStationsAround() {
        val list = (0 until 500).map { station(it) }
        val kept = LastStation.of(list, 250)!!
        assertEquals(2 * LastStation.AROUND + 1, kept.stations.size)
        assertEquals(station(250), kept.stations[kept.index])
        assertEquals(station(499), LastStation.of(list, 499)!!.let { it.stations[it.index] })
        assertEquals(station(0), LastStation.of(list, 0)!!.let { it.stations[it.index] })
    }

    @Test
    fun nothingUsableGivesNothing() {
        assertNull(LastStation.of(emptyList(), 0))
        for (text in listOf(null, "", "{}", "{\"v\":1,\"i\":3,\"s\":[]}", "garbage")) assertNull(LastStation.decode(text))
        assertNull(LastStation.decode(LastStation(listOf(station(1, Tab.TV)), 0).encode()))
    }
}
