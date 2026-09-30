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
}
