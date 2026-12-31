package com.music.spotui.data.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Mp3ExportTest {
    @Test
    fun fileNameIsArtistDashTitle() {
        assertEquals("Artista - Canción.mp3", Mp3Export.fileName("Artista, Otro", "Canción"))
        assertEquals("A B - C D.mp3", Mp3Export.fileName("A/B", "C:D"))
    }

    @Test
    fun id3TagCarriesMetadataAndCover() {
        val cover = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(200)
        val tag = Mp3Export.id3Tag(
            Mp3Export.Tags("Título", "Artista", "Álbum", "2024", "3/10", "Sello", cover),
        )
        assertEquals("ID3", String(tag, 0, 3, Charsets.ISO_8859_1))
        val text = String(tag, Charsets.ISO_8859_1)
        for (id in listOf("TIT2", "TPE1", "TALB", "TYER", "TRCK", "TPUB", "APIC")) {
            assertTrue(id, text.contains(id))
        }
        // Syncsafe size matches the body.
        val size = (tag[6].toInt() shl 21) or (tag[7].toInt() shl 14) or (tag[8].toInt() shl 7) or tag[9].toInt()
        assertEquals(tag.size - 10, size)
    }
}
