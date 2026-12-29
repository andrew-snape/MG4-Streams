package com.mg4.streams

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AbcClassicTest {
    private fun at(time: String) = Instant.parse(time).toEpochMilli()
    private fun feed(artwork: String = "") = """{"next_updated":"2026-12-29T02:25:44+00:00","now":{
        "summary":{"artist":"Barry, John","title":"Out of Africa: Main Theme"},"played_time":"2026-12-29T02:22:11+00:00",
        "recording":{"duration":223,"releases":[{"artwork":[]},{"artwork":[$artwork]}]}}}"""

    @Test fun pieceAndNextCheck() {
        assertEquals(AbcClassic.Playing("John Barry - Out of Africa: Main Theme", null, 44_000),
            AbcClassic.parse(feed(), at("2026-12-29T02:25:00Z")))
        assertEquals(AbcClassic.MAX_CHECK_MS, AbcClassic.parse(feed(), at("2026-12-29T02:22:30Z")).nextCheckMs)
    }

    @Test fun nothingOnceThePieceIsOver() {
        assertEquals(AbcClassic.Playing(null, null, AbcClassic.MIN_CHECK_MS), AbcClassic.parse(feed(), at("2026-12-29T02:28:00Z")))
        assertEquals(null, AbcClassic.parse("""{"now":{},"next":{}}""", 0).line)
        assertEquals(null, AbcClassic.parse("{}", 0).line)
    }

    @Test fun coverAtAUsefulSize() {
        val art = """{"url":"https://x/full.jpg","sizes":[{"url":"https://x/100","width":100,"height":100},
            {"url":"https://x/700","width":700,"height":700},{"url":"https://x/340","width":340,"height":340}]}"""
        val now = at("2026-12-29T02:23:00Z")
        assertEquals("https://x/340", AbcClassic.parse(feed(art), now).cover)
        assertEquals("https://x/full.jpg", AbcClassic.parse(feed("""{"url":"https://x/full.jpg"}"""), now).cover)
    }

    @Test fun composers() {
        assertEquals("Johann Strauss II", AbcClassic.composer("Strauss, Johann II"))
        assertEquals("Ralph Vaughan Williams", AbcClassic.composer("Vaughan Williams, Ralph"))
        assertEquals("Alex North & Hy Zaret", AbcClassic.composer("North, Alex | Zaret, Hy"))
        assertEquals("Traditional (Korean)", AbcClassic.composer("Traditional (Korean)"))
    }

    @Test fun onlyAbcClassic() {
        assertTrue(AbcClassic.isStation("Anything", "https://i.mjh.nz/.r/radio-abc-classic.m3u8"))
        assertTrue(AbcClassic.isStation("ABC Classic", null))
        assertFalse(AbcClassic.isStation("Classic 2", "https://i.mjh.nz/.r/radio-abc-classic2.m3u8"))
        assertFalse(AbcClassic.isStation(null, null))
    }
}
