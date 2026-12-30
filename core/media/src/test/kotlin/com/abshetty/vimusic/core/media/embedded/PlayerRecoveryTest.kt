package com.abshetty.vimusic.core.media.embedded

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerRecoveryTest {

    @Test
    fun `a first failure reloads rather than giving up`() {
        val outcome = recoveryFor(0)

        assertTrue(outcome is Recovery.Reload)
        assertEquals(1, (outcome as Recovery.Reload).attempt)
    }

    @Test
    fun `attempts count up to the cap`() {
        assertEquals(1, (recoveryFor(0) as Recovery.Reload).attempt)
        assertEquals(2, (recoveryFor(1) as Recovery.Reload).attempt)
        assertEquals(3, (recoveryFor(2) as Recovery.Reload).attempt)
    }

    @Test
    fun `past the cap it stops reloading`() {
        assertTrue(recoveryFor(MAX_RELOAD_ATTEMPTS) is Recovery.GiveUp)
    }

    @Test
    fun `giving up says something a person can act on`() {
        val outcome = recoveryFor(MAX_RELOAD_ATTEMPTS) as Recovery.GiveUp

        assertTrue(outcome.message.contains("connection"))
    }

    @Test
    fun `it never loops forever`() {
        var attempts = 0
        var guard = 0
        while (recoveryFor(attempts) is Recovery.Reload && guard++ < 100) attempts++

        assertEquals(MAX_RELOAD_ATTEMPTS, attempts)
    }

    // The failure being recovered from is nearly always a DNS lookup that
    // drops for a moment. Retrying instantly meant three attempts failed for
    // the same reason inside two seconds and the budget was gone before the
    // network could come back -- observed on device as four reloads in 1.5s.

    @Test
    fun `every retry waits before trying again`() {
        for (attempt in 0 until MAX_RELOAD_ATTEMPTS) {
            val reload = recoveryFor(attempt) as Recovery.Reload
            assertTrue(
                "attempt " + reload.attempt + " had no delay",
                reload.delayMs > 0,
            )
        }
    }

    @Test
    fun `each retry waits longer than the one before`() {
        val delays = (0 until MAX_RELOAD_ATTEMPTS).map {
            (recoveryFor(it) as Recovery.Reload).delayMs
        }

        assertEquals(delays.sorted(), delays)
        assertEquals(delays.distinct(), delays)
    }

    @Test
    fun `the whole budget spans long enough to outlast a blip`() {
        val total = (0 until MAX_RELOAD_ATTEMPTS).sumOf {
            (recoveryFor(it) as Recovery.Reload).delayMs
        }

        assertTrue("gave up after only " + total + "ms", total >= 10_000)
    }

    // Error 5 is what YouTube's player raises when its stream server stops
    // serving a track partway (errorCode ump.spsrejectfailure). A new player
    // is a fresh attempt at the check that failed, so it is worth a retry.

    @Test
    fun `a stream that YouTube stops is rebuilt rather than abandoned`() {
        assertEquals(PlayerErrorAction.Rebuild, playerErrorAction(code = 5, rebuildsSoFar = 0))
    }

    @Test
    fun `rebuilding stops after a few tries`() {
        var rebuilds = 0
        var guard = 0
        while (playerErrorAction(5, rebuilds) == PlayerErrorAction.Rebuild && guard++ < 100) {
            rebuilds++
        }

        assertEquals(MAX_PLAYER_REBUILDS, rebuilds)
        assertTrue(playerErrorAction(5, rebuilds) is PlayerErrorAction.Fail)
    }

    @Test
    fun `a stopped stream that cannot be rescued says so plainly`() {
        val outcome = playerErrorAction(5, MAX_PLAYER_REBUILDS) as PlayerErrorAction.Fail

        assertTrue(outcome.message.contains("YouTube"))
        assertTrue(!outcome.message.contains("embedded"))
    }

    @Test
    fun `errors no retry can fix fail at once`() {
        for (code in listOf(2, 100, 101, 150, 153)) {
            assertTrue(
                "code " + code + " was retried",
                playerErrorAction(code, rebuildsSoFar = 0) is PlayerErrorAction.Fail,
            )
        }
    }

    @Test
    fun `an unknown error still names its code`() {
        val outcome = playerErrorAction(999, 0) as PlayerErrorAction.Fail

        assertTrue(outcome.message.contains("999"))
    }

    // The WebView's own user agent, with the two markers that only a WebView
    // carries taken out. The Chrome version is the phone's real one, so it
    // agrees with what the WebView reports through its client hints.

    @Test
    fun `the webview user agent becomes a chrome one with the same version`() {
        val webView = "Mozilla/5.0 (Linux; Android 15; SM-S921B Build/AP3A.240905.015; wv) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/143.0.7499.34 " +
            "Mobile Safari/537.36"

        assertEquals(
            "Mozilla/5.0 (Linux; Android 15; SM-S921B Build/AP3A.240905.015) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.7499.34 " +
                "Mobile Safari/537.36",
            chromeUserAgentFrom(webView, fallback = "fallback"),
        )
    }

    @Test
    fun `a user agent without a chrome version falls back`() {
        assertEquals("fallback", chromeUserAgentFrom("", fallback = "fallback"))
        assertEquals("fallback", chromeUserAgentFrom("Dalvik/2.1.0", fallback = "fallback"))
    }
}
