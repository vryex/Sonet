package com.music.spotui.data.offline

import android.content.ContentValues
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import app.myspoti.engine.R
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.di.Graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * JNI bridge to the bundled LAME 3.100 MP3 encoder (libmp3lame.so, LGPL-2.1,
 * see app/src/main/cpp/CMakeLists.txt and THIRD_PARTY_NOTICES.md). Android
 * ships no MP3 encoder in the framework, so the encoder ships inside the app.
 */
object Mp3LameEncoder {
    val isAvailable: Boolean by lazy { runCatching { System.loadLibrary("sonet-lame") }.isSuccess }

    @JvmStatic private external fun nativeInit(sampleRate: Int, channels: Int, bitrateKbps: Int): Long
    @JvmStatic private external fun nativeEncode(handle: Long, pcm: ShortArray, numSamples: Int, mp3buf: ByteArray): Int
    @JvmStatic private external fun nativeFlush(handle: Long, mp3buf: ByteArray): Int
    @JvmStatic private external fun nativeClose(handle: Long)

    fun init(sampleRate: Int, channels: Int, bitrateKbps: Int): Long {
        val handle = nativeInit(sampleRate, channels, bitrateKbps)
        if (handle == 0L) throw IOException("Could not open the LAME MP3 encoder")
        return handle
    }

    fun encode(handle: Long, pcm: ShortArray, numSamples: Int, mp3buf: ByteArray): Int {
        val written = nativeEncode(handle, pcm, numSamples, mp3buf)
        if (written < 0) throw IOException("LAME MP3 encoding failed")
        return written
    }

    fun flush(handle: Long, mp3buf: ByteArray): Int {
        val written = nativeFlush(handle, mp3buf)
        if (written < 0) throw IOException("LAME MP3 flush failed")
        return written
    }

    fun close(handle: Long) {
        if (handle != 0L) nativeClose(handle)
    }
}

/**
 * "Guardar como MP3": one tap from the song menu. If the song is not downloaded
 * yet it is downloaded first with the usual download flow (best source quality)
 * and exported right after, in the same tap. The MP3 is made on the phone from
 * the downloaded file (decrypted, decoded, encoded with LAME) — never from the
 * Spotify stream. It lands in Descargas/Music/Sonet with full ID3 tags
 * (title, artists, album, year, track number, label, cover) so any other app
 * can play it. Progress shows in a pill at the top (Mp3ExportPill).
 */
object Mp3Export {
    enum class Phase { DOWNLOADING, EXPORTING, DONE, FAILED }

    data class Job(
        val title: String,
        val coverUrl: String,
        val phase: Phase,
        /** 0..1, or -1 while unknown. */
        val progress: Float,
    )

    /** Exports in flight (and just finished), by track id; the pill reads this. */
    val jobs: SnapshotStateMap<String, Job> = mutableStateMapOf()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start(song: SongsModel) {
        val id = song.spotifyTrackId
        if (id.isBlank() || jobs[id]?.phase == Phase.DOWNLOADING || jobs[id]?.phase == Phase.EXPORTING) return
        jobs[id] = Job(song.title, song.coverUri, Phase.DOWNLOADING, -1f)
        scope.launch {
            try {
                val track = ensureDownloaded(song)
                setJob(id, Phase.EXPORTING, 0f)
                val name = export(track, song) { p -> setJob(id, Phase.EXPORTING, p) }
                setJob(id, Phase.DONE, 1f)
                toast(R.string.mp3_saved_toast, name)
            } catch (e: Exception) {
                android.util.Log.w("Mp3Export", "${song.title}: ${e.message}")
                setJob(id, Phase.FAILED, -1f)
                toast(R.string.mp3_failed_toast)
            }
            delay(4_500)
            withContext(Dispatchers.Main) { jobs.remove(id) }
        }
    }

    private suspend fun setJob(id: String, phase: Phase, progress: Float) = withContext(Dispatchers.Main) {
        jobs[id]?.let { jobs[id] = it.copy(phase = phase, progress = progress) }
    }

    private suspend fun toast(res: Int, arg: String? = null) = withContext(Dispatchers.Main) {
        val ctx = Graph.app
        Toast.makeText(ctx, if (arg == null) ctx.getString(res) else ctx.getString(res, arg), Toast.LENGTH_LONG).show()
    }

    /** The downloaded track, downloading it first (best quality) when it is not on the phone yet. */
    private suspend fun ensureDownloaded(song: SongsModel): OfflineTrack {
        val id = song.spotifyTrackId
        OfflineStore.tracks[id]?.let { return it }
        if (!OfflineDownloader.ready()) throw IOException("downloads not ready")
        // Best source quality for the export: hi-res FLAC when it exists, else the
        // best file the source gives (kept as served, never re-encoded smaller).
        OfflineDownloader.enqueue(listOf(song), com.music.spotui.data.preferences.DownloadQuality.HI_RES)
        val deadline = System.currentTimeMillis() + 15 * 60_000L
        var seen = false
        while (System.currentTimeMillis() < deadline) {
            OfflineStore.tracks[id]?.let { return it }
            when (val s = OfflineStore.status[id]) {
                is OfflineStatus.Downloading -> { seen = true; setJob(id, Phase.DOWNLOADING, s.progress) }
                OfflineStatus.Queued, OfflineStatus.Waiting -> seen = true
                OfflineStatus.Unavailable -> throw IOException("no matching recording")
                OfflineStatus.Failed -> throw IOException("download failed")
                else -> if (!seen && s == null) delay(300) // the queue registers a moment later
            }
            delay(500)
        }
        throw IOException("download timed out")
    }

    internal data class Tags(
        val title: String, val artist: String, val album: String,
        val year: String?, val trackNumber: String?, val label: String?,
        val cover: ByteArray?,
    )

    /** Spotify's own metadata for the tags; whatever cannot be fetched stays out. */
    private suspend fun tags(track: OfflineTrack, song: SongsModel): Tags {
        var year: String? = null
        var number: String? = null
        var label: String? = null
        var coverUrl = track.coverUrl.ifBlank { song.coverUri }
        runCatching {
            val api = app.myspoti.host.android.MyspotiRuntime.api
            val t = api.catalog.track("spotify:track:${track.trackId}")
            val albumUri = t.album?.uri ?: track.albumId.takeIf { it.isNotBlank() }?.let { "spotify:album:$it" }
            if (albumUri != null) {
                val album = api.catalog.album(albumUri)
                year = album.releaseDate?.take(4)?.takeIf { it.all(Char::isDigit) }
                label = album.label
                coverUrl = album.images.maxByOrNull { it.width ?: 0 }?.url ?: coverUrl
                val tracks = api.catalog.albumTracks(albumUri, 0, 100).items
                val at = tracks.indexOfFirst { it.uri == "spotify:track:${track.trackId}" }
                if (at >= 0) number = if (album.trackCount > 0) "${at + 1}/${album.trackCount}" else "${at + 1}"
            }
        }
        val cover = OfflineStore.coverFile(track)?.readBytes()
            ?: runCatching {
                URL(app.myspoti.host.android.Covers.large(coverUrl)).openStream().use { it.readBytes() }
            }.getOrNull()
        return Tags(track.title, track.artist, track.album, year, number, label, cover)
    }

    /** Decrypts, decodes and encodes [track]; returns the saved file name. */
    private suspend fun export(track: OfflineTrack, song: SongsModel, onProgress: suspend (Float) -> Unit): String {
        if (!Mp3LameEncoder.isAvailable) throw IOException("MP3 encoder unavailable")
        val ctx = Graph.app
        val plain = File(OfflineStore.tmpDir, "${track.trackId}.mp3src")
        val mp3Tmp = File(OfflineStore.tmpDir, "${track.trackId}.mp3part")
        try {
            OfflineCrypto.decryptTo(ctx, OfflineStore.audioFile(track), plain)
            val tags = tags(track, song)
            val info = probe(plain)
            val bitrate = outputBitrate(plain, track, info)
            android.util.Log.i("Mp3Export", "${track.title}: source ${info.mime} ${info.sampleRate}Hz " +
                "${info.channels}ch ${info.bitrateKbps}kbps -> MP3 $bitrate kbps")
            mp3Tmp.outputStream().buffered(256 * 1024).use { out ->
                out.write(id3Tag(tags))
                encode(plain, info, bitrate, out, onProgress)
            }
            if (mp3Tmp.length() < 10_000) throw IOException("encoded file too small")
            val name = fileName(tags.artist, tags.title)
            saveToDownloads(mp3Tmp, name)
            return name
        } finally {
            plain.delete(); mp3Tmp.delete()
        }
    }

    private class AudioInfo(val mime: String, val sampleRate: Int, val channels: Int, val bitrateKbps: Int, val durationUs: Long)

    private fun probe(file: File): AudioInfo {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(file.absolutePath)
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (!mime.startsWith("audio/")) continue
                val bitrate = if (f.containsKey(MediaFormat.KEY_BIT_RATE)) f.getInteger(MediaFormat.KEY_BIT_RATE) / 1000 else 0
                return AudioInfo(
                    mime,
                    f.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                    f.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
                    bitrate,
                    if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) else 0L,
                )
            }
            throw IOException("no audio track")
        } finally {
            ex.release()
        }
    }

    /**
     * MP3 bitrate from the source: lossless (FLAC) gets 320; a lossy source is
     * not inflated past what it carries (256+ -> 320 to survive the transcode,
     * 160-255 -> 256, smaller -> 192).
     */
    private fun outputBitrate(file: File, track: OfflineTrack, info: AudioInfo): Int {
        if (info.mime.contains("flac") || track.file.endsWith(".flac")) return 320
        val source = info.bitrateKbps.takeIf { it > 0 }
            ?: if (track.durationMs > 0) (file.length() * 8 / track.durationMs).toInt() else 0
        return when {
            source >= 256 -> 320
            source >= 160 -> 256
            else -> 192
        }
    }

    /** Decodes [file] to PCM and feeds LAME, writing MP3 frames to [out]. */
    private suspend fun encode(
        file: File, info: AudioInfo, bitrateKbps: Int,
        out: java.io.OutputStream, onProgress: suspend (Float) -> Unit,
    ) {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        var handle = 0L
        try {
            ex.setDataSource(file.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) { trackIndex = i; format = f; break }
            }
            if (trackIndex < 0 || format == null) throw IOException("no audio track")
            ex.selectTrack(trackIndex)
            val channels = info.channels.coerceIn(1, 2)
            // LAME takes up to 48 kHz; hi-res sources are downsampled to 48 kHz.
            val outRate = if (info.sampleRate > 48_000) 48_000 else info.sampleRate
            handle = Mp3LameEncoder.init(outRate, channels, bitrateKbps)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()
            val mp3buf = ByteArray(256 * 1024)
            val info2 = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var lastProgress = -1f
            while (!outputDone) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buf = codec.getInputBuffer(inIndex)!!
                        val size = ex.readSampleData(buf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, ex.sampleTime, 0)
                            ex.advance()
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info2, 10_000)
                when {
                    outIndex >= 0 -> {
                        val buf = codec.getOutputBuffer(outIndex)!!
                        if (info2.size > 0) {
                            buf.position(info2.offset); buf.limit(info2.offset + info2.size)
                            val pcm = toShorts(buf, codec.outputFormat)
                            val frames = feed(handle, pcm, info.channels, channels, info.sampleRate, outRate, mp3buf, out)
                            if (frames < 0) throw IOException("encode failed")
                        }
                        if (info.durationUs > 0 && info2.presentationTimeUs > 0) {
                            val p = (info2.presentationTimeUs.toFloat() / info.durationUs).coerceIn(0f, 1f)
                            if (p - lastProgress > 0.02f) { lastProgress = p; onProgress(p) }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (info2.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                }
            }
            val flushed = Mp3LameEncoder.flush(handle, mp3buf)
            if (flushed > 0) out.write(mp3buf, 0, flushed)
            onProgress(1f)
        } finally {
            if (handle != 0L) Mp3LameEncoder.close(handle)
            runCatching { codec?.stop() }; codec?.release()
            ex.release()
        }
    }

    /** Decoder output (16-bit or float PCM) as interleaved shorts. */
    private fun toShorts(buf: ByteBuffer, format: MediaFormat): ShortArray {
        val encoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING))
            format.getInteger(MediaFormat.KEY_PCM_ENCODING) else android.media.AudioFormat.ENCODING_PCM_16BIT
        val bytes = ByteArray(buf.remaining()).also { buf.get(it) }
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return if (encoding == android.media.AudioFormat.ENCODING_PCM_FLOAT) {
            val floats = bb.asFloatBuffer()
            ShortArray(floats.remaining()) { (floats.get(it).coerceIn(-1f, 1f) * 32767f).toInt().toShort() }
        } else {
            val shorts = bb.asShortBuffer()
            ShortArray(shorts.remaining()).also { shorts.get(it) }
        }
    }

    /**
     * Hands interleaved PCM to LAME, dropping extra channels and downsampling
     * hi-res rates by linear interpolation. Returns samples per channel fed.
     */
    private fun feed(
        handle: Long, pcm: ShortArray, inChannels: Int, outChannels: Int,
        inRate: Int, outRate: Int, mp3buf: ByteArray, out: java.io.OutputStream,
    ): Int {
        val frames = pcm.size / inChannels
        if (frames == 0) return 0
        val picked = if (inChannels == outChannels) pcm else ShortArray(frames * outChannels) { i ->
            pcm[(i / outChannels) * inChannels + (i % outChannels)]
        }
        val ready: ShortArray
        val readyFrames: Int
        if (inRate == outRate) {
            ready = picked; readyFrames = frames
        } else {
            readyFrames = (frames.toLong() * outRate / inRate).toInt()
            ready = ShortArray(readyFrames * outChannels)
            for (f in 0 until readyFrames) {
                val pos = f.toDouble() * inRate / outRate
                val i0 = pos.toInt().coerceAtMost(frames - 1)
                val i1 = (i0 + 1).coerceAtMost(frames - 1)
                val frac = pos - i0
                for (c in 0 until outChannels) {
                    val a = picked[i0 * outChannels + c].toDouble()
                    val b = picked[i1 * outChannels + c].toDouble()
                    ready[f * outChannels + c] = (a + (b - a) * frac).toInt().toShort()
                }
            }
        }
        var offset = 0
        while (offset < readyFrames) {
            val chunk = minOf(readyFrames - offset, 8192)
            val slice = if (offset == 0 && chunk == readyFrames) ready
                else ready.copyOfRange(offset * outChannels, (offset + chunk) * outChannels)
            val written = Mp3LameEncoder.encode(handle, slice, chunk, mp3buf)
            if (written > 0) out.write(mp3buf, 0, written)
            offset += chunk
        }
        return readyFrames
    }

    /** "Artista - Título.mp3", safe for any file system. */
    internal fun fileName(artist: String, title: String): String {
        val clean = { s: String -> s.replace(Regex("[\\\\/:*?\"<>|]"), " ").replace(Regex("\\s+"), " ").trim() }
        val a = clean(artist.substringBefore(","))
        val t = clean(title)
        return (if (a.isBlank()) t else "$a - $t").ifBlank { "Sonet" } + ".mp3"
    }

    /** ID3v2.3 tag with the song's metadata and cover. */
    internal fun id3Tag(tags: Tags): ByteArray {
        val frames = ByteArrayOutputStream()
        fun text(id: String, value: String?) {
            if (value.isNullOrBlank()) return
            val body = ByteArrayOutputStream()
            body.write(1) // UTF-16 with BOM
            body.write(0xFF); body.write(0xFE)
            body.write(value.toByteArray(Charsets.UTF_16LE))
            frame(frames, id, body.toByteArray())
        }
        text("TIT2", tags.title)
        text("TPE1", tags.artist)
        text("TALB", tags.album)
        text("TYER", tags.year)
        text("TRCK", tags.trackNumber)
        text("TPUB", tags.label)
        tags.cover?.takeIf { it.size > 100 }?.let { cover ->
            val mime = when {
                cover.size > 3 && cover[0] == 0xFF.toByte() && cover[1] == 0xD8.toByte() -> "image/jpeg"
                cover.size > 4 && cover[1] == 'P'.code.toByte() -> "image/png"
                else -> null
            }
            if (mime != null) {
                val body = ByteArrayOutputStream()
                body.write(0) // Latin-1 for mime + description
                body.write(mime.toByteArray(Charsets.ISO_8859_1)); body.write(0)
                body.write(3) // front cover
                body.write(0) // empty description
                body.write(cover)
                frame(frames, "APIC", body.toByteArray())
            }
        }
        val body = frames.toByteArray()
        val head = ByteArrayOutputStream()
        head.write("ID3".toByteArray(Charsets.ISO_8859_1))
        head.write(3); head.write(0); head.write(0) // v2.3.0, no flags
        // Syncsafe size.
        head.write(body.size shr 21 and 0x7F); head.write(body.size shr 14 and 0x7F)
        head.write(body.size shr 7 and 0x7F); head.write(body.size and 0x7F)
        head.write(body)
        return head.toByteArray()
    }

    private fun frame(out: ByteArrayOutputStream, id: String, body: ByteArray) {
        out.write(id.toByteArray(Charsets.ISO_8859_1))
        out.write(body.size shr 24 and 0xFF); out.write(body.size shr 16 and 0xFF)
        out.write(body.size shr 8 and 0xFF); out.write(body.size and 0xFF)
        out.write(0); out.write(0)
        out.write(body)
    }

    /** Into Descargas/Music/Sonet, visible in Files and playable anywhere. */
    private fun saveToDownloads(file: File, name: String) {
        val ctx = Graph.app
        val resolver = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "audio/mpeg")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Music/Sonet")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("could not create the file in Downloads")
        try {
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                ?: throw IOException("could not write the file")
            if (Build.VERSION.SDK_INT >= 29) {
                resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            }
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }
}
