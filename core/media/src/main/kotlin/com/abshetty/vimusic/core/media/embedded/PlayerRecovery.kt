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

sealed interface PlayerErrorAction {
    /** Throw the YouTube player away and start a new one where the track was. */
    data object Rebuild : PlayerErrorAction
    data class Fail(val message: String) : PlayerErrorAction
}

/** New players tried for one track before the error is shown. */
const val MAX_PLAYER_REBUILDS = 2

/**
 * What to do with an error from YouTube's player for the current track.
 *
 * Error 5 is the one YouTube raises when its stream server stops serving a
 * track partway -- the player's errorCode then reads ump.spsrejectfailure.
 * That is a failed anti-abuse check, and a new player is a new attempt at it,
 * so it is retried. Every other code describes the video itself, which no
 * retry changes.
 */
fun playerErrorAction(code: Int, rebuildsSoFar: Int): PlayerErrorAction = when (code) {
    5 -> if (rebuildsSoFar < MAX_PLAYER_REBUILDS) {
        PlayerErrorAction.Rebuild
    } else {
        PlayerErrorAction.Fail("YouTube stopped playing this song. Try again in a moment.")
    }
    2 -> PlayerErrorAction.Fail("YouTube rejected this video id")
    100 -> PlayerErrorAction.Fail("This video has been removed or made private")
    101, 150 -> PlayerErrorAction.Fail("The uploader does not allow this video to be embedded")
    153 -> PlayerErrorAction.Fail("YouTube did not accept the app's player (code 153)")
    else -> PlayerErrorAction.Fail("Playback failed (code " + code + ")")
}

/**
 * The WebView's own user agent with the WebView markers ("; wv" and
 * "Version/4.0") taken out, so the page sees Chrome at the phone's real
 * version. A fixed string went stale: it claimed Chrome 131 while the same
 * WebView reported its true version through client hints, and a mismatch like
 * that is what bot checks look for.
 */
fun chromeUserAgentFrom(webViewUserAgent: String, fallback: String): String {
    if (!CHROME_VERSION.containsMatchIn(webViewUserAgent)) return fallback
    return webViewUserAgent
        .replace("; wv)", ")")
        .replace("Version/4.0 ", "")
}

private val CHROME_VERSION = Regex("""Chrome/\d+""")
