package com.music.spotui.data.offline

import com.music.spotui.data.entity.SongsModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnavailableSongsTest {
    private fun song(playable: Boolean = true) =
        SongsModel(1, "T", "A", "S", "", "spotify:track:x", "x", playable = playable)

    @Test fun unplayableCounts() = assertTrue(isUnavailable(song(playable = false), null, downloaded = false))
    @Test fun failedDownloadCounts() = assertTrue(isUnavailable(song(), OfflineStatus.Failed, downloaded = false))
    @Test fun noRecordingCounts() = assertTrue(isUnavailable(song(), OfflineStatus.Unavailable, downloaded = false))
    @Test fun playableCountsNot() = assertFalse(isUnavailable(song(), null, downloaded = false))
    @Test fun queuedCountsNot() = assertFalse(isUnavailable(song(), OfflineStatus.Queued, downloaded = false))
    @Test fun downloadedNeverCounts() {
        assertFalse(isUnavailable(song(playable = false), OfflineStatus.Failed, downloaded = true))
    }
}
