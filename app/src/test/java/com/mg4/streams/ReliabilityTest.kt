package com.mg4.streams

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReliabilityTest {

    @Test fun loginPageOrEmptyListIsRefused() {
        assertThrows(IllegalStateException::class.java) { M3uParser.requireStations("<!DOCTYPE html>\nhttp://login.example/") }
        assertThrows(IllegalStateException::class.java) { M3uParser.requireStations("") }
        assertThrows(IllegalStateException::class.java) { M3uParser.requireStations("#EXTM3U\n") }
        val good = "\uFEFF#EXTM3U\n#EXTINF:-1,One\nhttp://example.com/one\n"
        assertEquals(good, M3uParser.requireStations(good))
    }

    @Test fun relayChangesWhichStationsAreDead() {
        assertEquals("car", DeadStations.connectionKey("car", false))
        assertNotEquals(DeadStations.connectionKey("car", false), DeadStations.connectionKey("car", true))
    }

    private fun wait(
        mode: Tailnet.Mode = Tailnet.Mode.CAR,
        kind: NetKind = NetKind.CAR,
        status: Tailnet.Status = Tailnet.Status(state = "Starting"),
        exit: String = "home",
        online: Long = 1_000,
    ) = Tailnet.shouldWait(mode, kind, status, exit, online)

    @Test fun waitsOnlyWhileTheRelayCanStillStart() {
        assertTrue(wait())
        assertTrue(wait(status = Tailnet.Status(state = "Running", exitNode = "home", exitOnline = false, proxyPort = 1)))
        assertFalse(wait(status = Tailnet.Status(state = "Running", exitNode = "home", exitOnline = true, proxyPort = 1)))
        assertFalse(wait(status = Tailnet.Status(state = "NeedsLogin")))
        assertFalse(wait(exit = ""))
        assertFalse(wait(mode = Tailnet.Mode.OFF))
        assertFalse(wait(kind = NetKind.WIFI))
        assertTrue(wait(mode = Tailnet.Mode.ALWAYS, kind = NetKind.WIFI))
        assertFalse(wait(kind = NetKind.NONE))
        assertFalse(wait(online = -1))
        assertFalse(wait(online = Tailnet.START_WAIT_MS))
    }

    @Test fun logKeepsTheNewestWholeLines() {
        assertEquals("ccc\nddd\n", PlayLog.newestHalf("aaa\nbbb\nccc\nddd\n".let { "x$it" }))
    }
}
