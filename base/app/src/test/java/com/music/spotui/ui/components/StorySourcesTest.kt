package com.music.spotui.ui.components

import app.myspoti.extensions.DownloadFile
import app.myspoti.extensions.FileTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Qué ofertas de la extensión sirven pa sonar un fragmento de Stories. */
class StorySourcesTest {
    private fun f(
        format: String,
        url: String? = "https://example.com/x.$format",
        manifest: String? = null,
        transform: FileTransform? = null,
    ) = DownloadFile(
        url = url, manifest = manifest, headers = emptyMap(), format = format,
        bitDepth = null, sampleRate = null, sizeHint = null, provider = null,
        isrcMatched = false, transform = transform,
    )

    @Test fun everyDownloadableKindIsUsable() {
        assertTrue(StorySources.usable(f("m4a")))
        assertTrue(StorySources.usable(f("mp3")))
        assertTrue(StorySources.usable(f("flac")))
        // Antes se filtraban y la historia quedaba muda aunque la fuente
        // sí tuviera la canción: DASH y transform también suenan.
        assertTrue(StorySources.usable(f("dash-flac", url = null, manifest = "b64")))
        assertTrue(StorySources.usable(f("m4a", transform = FileTransform("aabbccdd", "0011223344556677"))))
        assertFalse(StorySources.usable(f("m4a", url = null)))
        assertFalse(StorySources.usable(f("dash-flac", url = null, manifest = null)))
        assertFalse(StorySources.usable(f("m4a", url = "  ")))
    }

    @Test fun lightProgressiveWinsOverHeavy() {
        assertEquals(3, StorySources.fileFit(f("m4a")))
        assertEquals(2, StorySources.fileFit(f("mp3")))
        assertEquals(1, StorySources.fileFit(f("flac")))
        assertEquals(1, StorySources.fileFit(f("dash-flac", url = null, manifest = "b64")))
        assertEquals(0, StorySources.fileFit(f("m4a", url = null)))
    }

    @Test fun dashOfferBecomesDashSource() {
        val source = StorySources.sourceOf(f("dash-flac", url = null, manifest = "b64"), "k")
        assertTrue(source is StorySources.Source.Dash)
        assertEquals("b64", (source as StorySources.Source.Dash).manifest)
    }
}
