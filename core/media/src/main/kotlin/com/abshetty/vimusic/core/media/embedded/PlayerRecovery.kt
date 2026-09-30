package com.abshetty.vimusic.core.media.embedded

sealed interface Recovery {
    data class Reload(val attempt: Int, val delayMs: Long) : Recovery
    data class GiveUp(val message: String) : Recovery
}

val BACKOFF_MS = longArrayOf(1_000, 3_000, 6_000)

val MAX_RELOAD_ATTEMPTS = BACKOFF_MS.size

fun recoveryFor(attemptsSoFar: Int): Recovery =
    if (attemptsSoFar >= MAX_RELOAD_ATTEMPTS) {
        Recovery.GiveUp("Could not reach YouTube. Check your connection and try again.")
    } else {
        Recovery.Reload(attemptsSoFar + 1, BACKOFF_MS[attemptsSoFar])
    }
