/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

import android.content.Context
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import com.music.spotui.di.Graph
import com.music.spotui.di.SongPlayer
import com.music.spotui.video.MusicVideoController
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Solo paquetes comprimidos en disco. El render no toca la red ni rebobina el extractor. */
internal class StoryCoverTrack(
    val file: File, val format: MediaFormat, val packets: List<Packet>,
    val ticks: List<StoryFramePlan.Tick>,
) {
    data class Packet(val pts: Long, val size: Int, val offset: Long, val sync: Boolean)
    val origin = packets.minOf { it.pts }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal object StoryCoverReader {
    private const val MAX_BYTES = 256L * 1024 * 1024

    suspend fun prepare(
        context: Context, req: StoryVideoExport.Request, dir: File,
        checkActive: () -> Unit, progress: (Float) -> Unit,
    ): StoryCoverTrack? {
        val video = req.video ?: return null
        val local = File(dir, "canvas")
        val packets = File(dir, "cover")
        val attempts = if (video is StoryCoverVideo.Canvas) 3 else 2
        var url = (video as? StoryCoverVideo.Canvas)?.url.orEmpty()
        for (attempt in 0 until attempts) {
            checkActive()
            val ex = MediaExtractor()
            var remote: ClipSource? = null
            var stage = "resolve"
            try {
                val targets = when (video) {
                    is StoryCoverVideo.Canvas -> {
                        if (attempt > 0 || req.freshSources) {
                            try {
                                Graph.api.lookupCanvas(video.trackId, fresh = true).url
                                    ?.takeIf { it.isNotBlank() }?.let { url = it }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                logStoryFailure("canvas-refresh", e)
                            }
                        }
                        stage = "canvas-copy"
                        copyCanvas(context, url, local, attempt < 2, checkActive) { progress(it * .7f) }
                        stage = "canvas-open"
                        ex.setDataSource(local.absolutePath)
                        null
                    }
                    is StoryCoverVideo.Clip -> {
                        val (address, headers) = MusicVideoController.storyStreamFile(
                            video.ready.videoUrl, fresh = attempt > 0 || req.freshSources,
                        ) ?: throw IOException("clip stream unavailable")
                        stage = "clip-open"
                        val source = ClipSource(address, headers, checkActive)
                        remote = source
                        ex.setDataSource(source)
                        LongArray(StoryFramePlan.count(req.snippetLenMs * 1000L)) { i ->
                            val us = StoryFramePlan.timeUs(i)
                            val mapped = video.ready.map.toVideo(req.snippetStartMs + us / 1000L)
                            (mapped * 1000L + us % 1000L).coerceAtLeast(0L)
                        }
                    }
                }
                stage = "cover-packets"
                val track = readTrack(ex, packets, targets, req.snippetLenMs * 1000L, checkActive) {
                    progress(if (targets == null) .7f + it * .3f else it)
                }
                remote?.failure?.let { throw it }
                progress(1f)
                return track
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                val cause = remote?.failure ?: e
                logStoryFailure("$stage attempt=${attempt + 1}", cause)
                if (attempt + 1 == attempts) throw cause
            } finally {
                runCatching { ex.release() }
                remote?.close()
                local.delete()
            }
        }
        error("cover attempts exhausted")
    }

    private fun copyCanvas(
        context: Context, url: String, dest: File, cached: Boolean,
        checkActive: () -> Unit, progress: (Float) -> Unit,
    ) {
        val http = DefaultHttpDataSource.Factory().setConnectTimeoutMs(8_000).setReadTimeoutMs(10_000)
        val ds: androidx.media3.datasource.DataSource = if (cached)
            CacheDataSource.Factory().setCache(SongPlayer.mediaCache(context.applicationContext))
                .setUpstreamDataSourceFactory(http).createDataSource() else http.createDataSource()
        try {
            val length = ds.open(DataSpec.Builder().setUri(Uri.parse(url)).build())
            if (length > MAX_BYTES) throw IOException("oversized canvas")
            dest.outputStream().use { out ->
                val buffer = ByteArray(256 * 1024)
                var total = 0L
                while (true) {
                    checkActive()
                    val n = ds.read(buffer, 0, buffer.size)
                    if (n < 0) break
                    total += n
                    if (n == 0 || total > MAX_BYTES) throw IOException("invalid canvas read")
                    out.write(buffer, 0, n)
                    if (length > 0) progress(total.toFloat() / length)
                }
                if (total == 0L || (length >= 0 && total != length))
                    throw IOException("incomplete canvas $total of $length")
            }
        } finally {
            runCatching { ds.close() }
        }
    }

    // Para WebM y MP4 progresivos: rangos acotados con las mismas cabeceras del visor.
    // MediaExtractor puede pedir primero el índice del final y luego el GOP del fragmento.
    private class ClipSource(
        url: String, headers: Map<String, String>, val checkActive: () -> Unit,
    ) : MediaDataSource() {
        private val uri = Uri.parse(url)
        private val factory = DefaultHttpDataSource.Factory()
            .setDefaultRequestProperties(headers - "User-Agent")
            .apply { headers["User-Agent"]?.let { setUserAgent(it) } }
            .setConnectTimeoutMs(8_000).setReadTimeoutMs(10_000)
        private val window = ByteArray(1024 * 1024)
        private var start = -1L
        private var valid = 0
        private var length = -1L
        @Volatile var failure: Exception? = null
            private set

        private fun fill(at: Long) {
            checkActive()
            val ds = factory.createDataSource()
            try {
                val requested = if (length < 0) window.size.toLong()
                    else minOf(window.size.toLong(), length - at)
                ds.open(DataSpec.Builder().setUri(uri).setPosition(at).setLength(requested).build())
                fun header(name: String) = ds.responseHeaders.entries
                    .firstOrNull { it.key.equals(name, true) }?.value?.firstOrNull()
                val contentRange = header("Content-Range")
                if (contentRange != null) {
                    if (!contentRange.startsWith("bytes $at-", ignoreCase = true))
                        throw IOException("unexpected clip range")
                    contentRange.substringAfterLast('/').toLongOrNull()?.let { length = it }
                } else if (ds.responseCode == 200) {
                    header("Content-Length")?.toLongOrNull()?.let { length = it }
                }
                val need = if (length < 0) requested else minOf(requested, length - at)
                start = at
                valid = 0
                while (valid < need) {
                    checkActive()
                    val n = ds.read(window, valid, need.toInt() - valid)
                    if (n < 0 && length < 0) { length = at + valid; break }
                    if (n <= 0) throw IOException("incomplete clip range")
                    valid += n
                }
            } catch (e: Exception) {
                failure = e
                throw IOException("clip range read failed", e)
            } finally {
                runCatching { ds.close() }
            }
        }

        @Synchronized override fun getSize(): Long {
            if (start < 0) fill(0)
            return length
        }

        @Synchronized override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (size == 0) return 0
            if (length >= 0 && position >= length) return -1
            if (position < start || position >= start + valid) fill(position)
            val from = (position - start).toInt()
            val n = minOf(size, valid - from)
            if (n <= 0) return -1
            System.arraycopy(window, from, buffer, offset, n)
            return n
        }
        override fun close() = Unit
    }

    private fun readTrack(
        ex: MediaExtractor, file: File, targets: LongArray?, durationUs: Long,
        checkActive: () -> Unit, progress: (Float) -> Unit,
    ): StoryCoverTrack {
        val track = (0 until ex.trackCount).firstOrNull {
            ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
        } ?: throw IOException("no video track")
        ex.selectTrack(track)
        val format = ex.getTrackFormat(track)
        val declared = if (format.containsKey(MediaFormat.KEY_DURATION))
            format.getLong(MediaFormat.KEY_DURATION) else 0L
        val first = ex.sampleTime
        val mapped = targets?.let { times -> LongArray(times.size) { times[it] + first } }
        val begin = mapped?.minOrNull() ?: first
        val last = mapped?.maxOrNull()
        if (mapped != null && begin > first) ex.seekTo(begin, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val packets = ArrayList<StoryCoverTrack.Packet>()
        var buffer = ByteBuffer.allocateDirect(512 * 1024)
        file.outputStream().channel.use { output ->
            while (ex.sampleTrackIndex >= 0) {
                checkActive()
                val pts = ex.sampleTime
                val sync = ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                // Leer hasta el siguiente punto de acceso para no cortar B-frames por PTS.
                if (last != null && sync && pts > last + 1_000L && packets.isNotEmpty()) break
                val size = ex.sampleSize
                if (size !in 1L..16_777_216L || output.position() + size > MAX_BYTES ||
                    packets.size >= 32_768) throw IOException("invalid cover packet or track too large")
                if (size > buffer.capacity()) buffer = ByteBuffer.allocateDirect(size.toInt())
                buffer.clear()
                if (ex.readSampleData(buffer, 0) != size.toInt()) throw IOException("short cover packet")
                packets.add(StoryCoverTrack.Packet(pts, size.toInt(), output.position(), sync))
                buffer.position(0)
                buffer.limit(size.toInt())
                while (buffer.hasRemaining()) output.write(buffer)
                val extent = if (last == null) declared else last - begin
                if (extent > 0) progress(((pts - begin).toFloat() / extent).coerceIn(0f, .99f))
                if (!ex.advance()) break
            }
        }
        if (packets.firstOrNull()?.sync != true) throw IOException("no initial video keyframe")
        val ticks = StoryFramePlan.build(packets.map { it.pts }, durationUs, declared, mapped)
        Log.i(EXPORT_TAG, "export stage=cover-ready packets=${packets.size} firstUs=$first " +
            "durationUs=$declared ticks=${ticks.size} passes=${ticks.last().pass + 1}")
        return StoryCoverTrack(file, format, packets, ticks)
    }
}
