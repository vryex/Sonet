package com.music.spotui.di

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class PlaybackRecoveryTest {
    @Test fun startedOnlyWhenWantedSongPlays() {
        assertTrue(PlaybackRecovery.started("spotify:track:a", false, "spotify:track:a"))
        assertFalse(PlaybackRecovery.started("spotify:track:a", true, "spotify:track:a"))
        assertFalse(PlaybackRecovery.started("spotify:track:b", false, "spotify:track:a"))
        assertFalse(PlaybackRecovery.started(null, null, "spotify:track:a"))
    }

    @Test fun startedWithoutKnownUriNeedsSomethingPlaying() {
        assertTrue(PlaybackRecovery.started("spotify:track:a", false, ""))
        assertFalse(PlaybackRecovery.started(null, false, ""))
        assertFalse(PlaybackRecovery.started("spotify:track:a", true, ""))
    }

    @Test fun bufferingWantedSongIsSlowNotStuck() {
        assertTrue(PlaybackRecovery.bufferingWanted("spotify:track:a", true, "spotify:track:a"))
        assertFalse(PlaybackRecovery.bufferingWanted("spotify:track:b", true, "spotify:track:a"))
        assertFalse(PlaybackRecovery.bufferingWanted("spotify:track:a", false, "spotify:track:a"))
    }

    @Test fun updateDetectedOnlyAfterARealPreviousVersion() {
        assertTrue(PlaybackRecovery.updated(30008, 30009))
        assertFalse(PlaybackRecovery.updated(30009, 30009))
        assertFalse(PlaybackRecovery.updated(0, 30009))
        assertFalse(PlaybackRecovery.updated(30008, 0))
    }

    @Test fun newerTapReleasesSilentWebPlayerWait() = runBlocking {
        withTimeout(5_000) {
            val page = MutableStateFlow(false)
            val generation = MutableStateFlow(1)
            val wait = async {
                PlaybackRecovery.awaitOrSuperseded(page, generation, { generation.value == 1 }) { it }
            }
            generation.subscriptionCount.first { it > 0 }
            assertFalse(wait.isCompleted)
            generation.value = 2
            wait.await()
            assertFalse(page.value)
        }
    }

    @Test fun matchingPageEndsWaitWithoutNewCommand() = runBlocking {
        withTimeout(5_000) {
            PlaybackRecovery.awaitOrSuperseded(MutableStateFlow(true), MutableStateFlow(1), { true }) { it }
        }
    }
}
