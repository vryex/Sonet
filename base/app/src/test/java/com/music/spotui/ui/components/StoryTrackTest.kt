/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StoryTrackTest {
    private val id = "0123456789ABCDEFGHIJKL"
    private val uri = "spotify:track:$id"

    @Test fun pickerAndLegacyKeysMatchPlayback() {
        for (input in listOf(id, uri, "$uri|", "$uri|x : / # ? y", " $uri?si=0 ",
            "https://open.spotify.com/intl-es/track/$id/?si=0", "$uri#0")) {
            assertEquals(id, StorySources.trackIdOf(input))
            assertEquals(uri, StorySources.trackUri(input))
        }
        assertEquals(uri, StorySources.trackUri("spotify:track:000|x", id))
        assertEquals("", StorySources.trackIdOf("spotify:episode:$id"))
        assertEquals("", StorySources.trackIdOf(""))
    }

    @Test fun canvasUsesOneKeyAndOnlySignalsChanges() {
        val url = "https://example.invalid/0.mp4"
        CanvasPlayer.noteCanvas(id, url)
        val version = CanvasPlayer.canvasChanges.value
        assertEquals(url, CanvasPlayer.knownCanvasUrl("$uri|x"))
        CanvasPlayer.noteCanvas(uri, url)
        assertEquals(version, CanvasPlayer.canvasChanges.value)
        assertNull(CanvasPlayer.knownCanvasUrl("spotify:track:000"))
        CanvasPlayer.noteCanvas(uri, "$url?1")
        assertTrue(version < CanvasPlayer.canvasChanges.value)
    }

    private fun slot(mine: Boolean, video: Boolean, style: String, lyric: Boolean) =
        StorySlot(StoryItem("0", StoryUser("", "", ""), "public", uri, "", "", "",
            "https://example.invalid/0", 120_000L, style, "", 0L, mine, true,
            snippetStartMs = 41_000L, snippetDurationMs = 15_000L,
            showLyric = lyric, showVideo = video)).also { it.setActive(true) }

    @Test fun usesPublishedWindowAndStyle() = runBlocking {
        for ((style, flag, expected) in listOf(Triple("cristal", true, false),
            Triple("minimal", true, false), Triple("letra", false, true),
            Triple("portada", true, true), Triple("portada", false, false))) {
            val req = slot(true, false, style, flag).exportRequest(123)
            assertEquals(style, req.styleKey)
            assertEquals(expected, req.showLyric)
            assertEquals(41_000L, req.snippetStartMs)
            assertEquals(15_000L, req.snippetLenMs)
            assertEquals(120_000L, req.totalMs)
            assertEquals(123, req.accentArgb)
            assertNull(req.video)
        }
    }

    @Test fun refusesOtherOwnersAndMissingEnabledVideo() = runBlocking {
        for (item in listOf(slot(false, false, "minimal", false), slot(true, true, "portada", true))) {
            val error = runCatching { item.exportRequest(0) }.exceptionOrNull()
            assertTrue(error is IllegalStateException)
        }
    }
}
