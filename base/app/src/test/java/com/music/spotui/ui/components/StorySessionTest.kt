package com.music.spotui.ui.components

import org.junit.Assert.*
import org.junit.Test

class StorySessionTest {
    @Test fun localStates() {
        for (force in listOf(false, true)) for (mine in listOf(false, true))
            for (device in listOf(false, true)) for (linked in listOf(null, false, true)) {
                val localCandidate = !force && mine && device && linked != false
                assertEquals(!localCandidate, StorySession.needsProof(force, mine, device, linked))
            }
    }

    @Test fun onlyServerBoundDevicesCanSurviveTransientSyncFailures() {
        for (status in listOf(0, 429, 500, 502, 503)) {
            assertTrue(StorySession.fallback(true, false, status))
            assertFalse(StorySession.fallback(true, true, status))
            assertFalse(StorySession.fallback(false, false, status))
        }
        for (status in listOf(400, 401, 403)) assertFalse(StorySession.fallback(true, false, status))
    }

    @Test fun avatarBeforeRegistrationAndAfterSwitch() {
        assertEquals("a.jpg", StorySession.avatar("A", "a.jpg", null, null))
        assertEquals("b.jpg", StorySession.avatar("B", "b.jpg", "A", "a.jpg"))
        assertNull(StorySession.avatar("B", null, "A", "a.jpg"))
        assertNull(StorySession.avatar(null, "old.jpg", "A", "a.jpg"))
        assertEquals("saved.jpg", StorySession.avatar("B", "", "B", "saved.jpg"))
    }

    @Test fun oldJobsCannotSurviveSwitchEvenBackToSameUser() {
        assertTrue(StorySession.usable("A", "A", 1, 1))
        assertFalse(StorySession.usable("A", "A", 1, 3))
        assertFalse(StorySession.usable("A", "B", 1, 1))
        assertFalse(StorySession.usable(null, null, 1, 1))
        assertNotEquals(StorySession.hash("A"), StorySession.hash("B"))
    }

    @Test fun diagnosticsNeverEchoUnknownStrings() {
        val secret = "SENSITIVE_UNEXPECTED_VALUE"
        val text = StorySession.diagnostic(502, secret, secret) { secret }
        assertEquals("HTTP 502 http_error srv=?", text)
        val result = StorySession.diagnostic(502, "spotify_unavailable_429", "stories-35") {
            when (it) { "mint" -> "200"; "me" -> "429"; "retry" -> "40"; else -> secret }
        }
        assertEquals("HTTP 502 spotify_unavailable_429 srv=35 mint=200 me=429 retry=40s", result)
        assertEquals("spotify_unavailable_red", StorySession.code("spotify_unavailable_red"))
    }
}
