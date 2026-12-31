/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.Surface
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import com.music.spotui.data.entity.LyricLine
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** MP4 vertical para galería. Si se pide video, cada tick debe proceder de la portada en movimiento. */
object StoryVideoExport {
    private const val W = 720
    private const val H = 1280
    private const val AUDIO_RATE = 44_100

    /** Bitrate del fragmento que se sube con la historia (beta.83): el mismo
     *  de la exportación a galería, pa poder reutilizarlo al guardar sin
     *  perder calidad ni recodificar. */
    const val FRAGMENT_BITRATE = 160_000

    data class Request(
        val target: ShareTarget,
        val styleKey: String,
        val card: Bitmap?,
        val showLyric: Boolean,
        val lyricLines: List<LyricLine>,
        val staticLyric: String,
        val translations: List<String?> = emptyList(),
        val staticTranslation: String? = null,
        val snippetStartMs: Long,
        val snippetLenMs: Long,
        val totalMs: Long,
        val video: StoryCoverVideo?,
        val accentArgb: Int,
        val audioSource: StorySources.Source? = null,
        /** Fragmento ya recortado y codificado a [FRAGMENT_BITRATE] (beta.83):
         *  si viene, la exportación lo usa tal cual y se salta resolver,
         *  decodificar y codificar el audio. */
        val fragmentFile: File? = null,
        val freshSources: Boolean = false,
        val lyricFace: Typeface? = null,
        val translationFace: Typeface? = null,
    )

    suspend fun export(context: Context, req: Request, onProgress: (Float) -> Unit) {
        require(req.snippetLenMs in 1L..60_000L && req.snippetStartMs >= 0L)
        val started = android.os.SystemClock.elapsedRealtime()
        val progress = ExportProgress(onProgress)
        val app = context.applicationContext
        var published: Uri? = null
        try {
            withContext(Dispatchers.IO) {
                val dir = exportStage("workspace") {
                    java.nio.file.Files.createTempDirectory(app.cacheDir.toPath(), "story-").toFile()
                }
                val audioFile = File(dir, "audio.m4a")
                val videoFile = File(dir, "video.mp4")
                val finalFile = File(dir, "final.mp4")
                try {
                    val card = exportStage("card") {
                        req.card ?: ShareCard.render(
                            context,
                            req.target.copy(
                                lyric = "", positionMs = req.snippetStartMs,
                                durationMs = if (req.totalMs > 0) req.totalMs else req.target.durationMs,
                            ),
                            ShareCardStyle.fromKey(req.styleKey),
                            reserveLyricZone = req.showLyric, liveProgress = true,
                            hideCoverTitle = req.styleKey == "portada",
                        ) ?: throw IOException("card render failed")
                    }
                    progress.update(0, 1f)
                    coroutineScope {
                        val audio = async {
                            val job = currentCoroutineContext()[Job]!!
                            val fragment = req.fragmentFile?.takeIf { it.isFile && it.length() > 0L }
                            if (fragment != null) {
                                // Ya viene recortado y a la calidad de guardado:
                                // copiar y listo, sin resolver ni recodificar.
                                exportStage("fragment-copy") {
                                    fragment.inputStream().use { input ->
                                        audioFile.outputStream().use { input.copyTo(it) }
                                    }
                                }
                                progress.update(1, 1f)
                            } else {
                                val pcm = exportStage("audio-decode") {
                                    decodeAudioWithRetry(app, req, { job.isCancelled }) { progress.update(1, it) }
                                }
                                exportStage("aac-encode") {
                                    encodeAudio(pcm, audioFile, { job.isCancelled },
                                        progress = { progress.update(2, it) })
                                }
                            }
                            progress.update(2, 1f)
                        }
                        val job = currentCoroutineContext()[Job]!!
                        val cover = StoryCoverReader.prepare(app, req, dir, { job.ensureActive() }) {
                            progress.update(3, it)
                        }
                        check((cover != null) == (req.video != null))
                        progress.update(3, 1f)
                        job.ensureActive()
                        exportStage("video-encode") {
                            encodeVideo(req, card, cover, videoFile, { job.isCancelled }) {
                                progress.update(4, it)
                            }
                        }
                        audio.await()
                    }
                    val job = currentCoroutineContext()[Job]!!
                    job.ensureActive()
                    exportStage("mux") {
                        muxCopy(videoFile, audioFile, finalFile, req.snippetLenMs * 1000L,
                            { job.isCancelled }) { progress.update(5, it) }
                    }
                    job.ensureActive()
                    published = exportStage("gallery") {
                        saveToGallery(app, finalFile, req.target.title, { job.isCancelled }) {
                            progress.update(6, it)
                        }
                    }
                } finally {
                    runCatching { dir.deleteRecursively() }
                }
            }
            currentCoroutineContext().ensureActive()
            onProgress(1f)
            android.util.Log.i(EXPORT_TAG, "export stage=done ms=${android.os.SystemClock.elapsedRealtime() - started}")
        } catch (t: Throwable) {
            // También cubre cancelación durante update() o al volver de IO a la UI.
            published?.let { uri ->
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { removePending(app, uri) }
            }
            if (t is CancellationException) {
                if (currentCoroutineContext()[Job]?.isActive == true) {
                    val failure = IOException("source operation cancelled inside export", t)
                    logStoryFailure("source-cancel", failure)
                    throw failure
                }
                android.util.Log.i(EXPORT_TAG, "export stage=cancelled")
            }
            throw t
        }
    }

    /**
     * Solo el fragmento de audio recortado (AAC-LC 44.1 kHz estéreo en m4a),
     * pa subirlo con la historia publicada (beta.81): quien la ve lo
     * reproduce directo desde 0 sin resolver la canción. Misma decodificación
     * con reintento y mismo bitrate que la descarga WYSIWYG (160 kbps,
     * beta.83): 60 s quedan ~1.2 MB, bajo el tope de 1.5 MB del servidor, y
     * al guardar la historia se reutiliza tal cual sin recodificar.
     * Sin [audioSource] (la preview aún no resolvía) resuelve aquí, con el
     * reintento fresco de siempre. Cancela si la corrutina muere o la cuenta
     * cambia a mitad: nunca se genera el fragmento de otra sesión.
     */
    suspend fun exportFragmentAudio(
        context: Context, target: ShareTarget,
        snippetStartMs: Long, snippetLenMs: Long, totalMs: Long,
        audioSource: StorySources.Source?, outFile: File,
        bitrate: Int = FRAGMENT_BITRATE,
    ) {
        require(snippetLenMs in 1L..60_000L && snippetStartMs >= 0L)
        val app = context.applicationContext
        val epoch = com.music.spotui.data.api.ProfileCache.epoch
        withContext(Dispatchers.IO) {
            val job = currentCoroutineContext()[Job]!!
            val cancelled = {
                job.isCancelled ||
                    com.music.spotui.data.api.ProfileCache.epoch != epoch
            }
            val req = Request(
                target = target, styleKey = "cristal", card = null,
                showLyric = false, lyricLines = emptyList(), staticLyric = "",
                snippetStartMs = snippetStartMs, snippetLenMs = snippetLenMs,
                totalMs = totalMs, video = null, accentArgb = 0,
                audioSource = audioSource,
            )
            val pcm = decodeAudioWithRetry(app, req, cancelled) {}
            encodeAudio(pcm, outFile, cancelled, progress = {}, bitrate = bitrate)
        }
    }

    /** Las ramas progresan en paralelo. Reintentar una fuente nunca hace retroceder la barra. */
    private class ExportProgress(private val report: (Float) -> Unit) {
        private val weights = floatArrayOf(.02f, .10f, .05f, .12f, .62f, .05f, .035f)
        private val fractions = FloatArray(weights.size)
        private var last = 0f
        @Synchronized fun update(stage: Int, value: Float) {
            fractions[stage] = maxOf(fractions[stage], value.coerceIn(0f, 1f))
            var sum = 0f
            for (i in weights.indices) sum += fractions[i] * weights[i]
            if (sum - last >= .001f) {
                last = sum
                report(sum)
            }
        }
    }

    private suspend fun decodeAudioWithRetry(
        context: Context, req: Request, cancelled: () -> Boolean,
        onProgress: (Float) -> Unit,
    ): ShortArray {
        val pcm = try {
            decodeAudioFragment(context, req, cancelled, onProgress, fresh = req.freshSources)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            checkCancelled(cancelled)
            logStoryFailure("audio-retry", e)
            decodeAudioFragment(context, req.copy(audioSource = null), cancelled, onProgress, fresh = true)
        }
        onProgress(1f)
        return pcm
    }

    private fun checkCancelled(cancelled: () -> Boolean) {
        if (cancelled()) throw CancellationException("export cancelled")
    }

    // ── Audio: misma fuente que la preview, recortada al fragmento ──

    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun decodeAudioFragment(
        context: Context, req: Request, cancelled: () -> Boolean,
        onProgress: (Float) -> Unit, fresh: Boolean = false,
    ): ShortArray {
        val profileKey = com.music.spotui.data.api.ProfileCache.id ?: ""
        var source = req.audioSource ?: StorySources.resolve(
            context, profileKey, req.target.uri, req.target.title, req.target.subtitle,
            req.target.album, req.totalMs, req.target.coverUri,
            forceRemote = fresh, fresh = fresh,
        )
        if (source is StorySources.Source.None) {
            source = StorySources.resolve(
                context, profileKey, req.target.uri, req.target.title, req.target.subtitle,
                req.target.album, req.totalMs, req.target.coverUri,
                forceRemote = true, fresh = true,
            )
        }
        if (source is StorySources.Source.None) throw IOException("no audio source")
        val uri = StorySources.uriOf(source) ?: throw IOException("no audio source")
        val adapter = SourceDataSource(StorySources.dataSourceFactory(context, source), uri, cancelled)
        val extractor = MediaExtractor()
        try {
            exportStage("audio-open") { extractor.setDataSource(adapter) }
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)
                    ?.startsWith("audio/") == true
            } ?: throw IOException("no audio track")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: throw IOException("no audio codec")
            val startUs = req.snippetStartMs * 1000
            val endUs = startUs + req.snippetLenMs * 1000
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val decoded = exportStage("audio-pcm") {
                decodePcm(extractor, format, mime, endUs, cancelled) { ptsUs ->
                    val p = ((ptsUs - startUs).toFloat() / max(1L, endUs - startUs)).coerceIn(0f, 1f)
                    onProgress(p)
                }
            }
            checkCancelled(cancelled)
            val decodedEnd = decoded.firstPtsUs + decoded.samples.size / decoded.channels * 1_000_000L / decoded.rate
            if (decoded.firstPtsUs > startUs + 150_000L || decodedEnd < endUs - 150_000L)
                throw IOException("audio does not cover fragment $startUs..$endUs, decoded ${decoded.firstPtsUs}..$decodedEnd")
            return resampleFragment(decoded, startUs, req.snippetLenMs, cancelled)
        } finally {
            runCatching { extractor.release() }
            adapter.close()
        }
    }

    private class DecodedPcm(
        val samples: ShortArray, val channels: Int, val rate: Int, val firstPtsUs: Long,
    )

    private fun decodePcm(
        extractor: MediaExtractor, format: MediaFormat, mime: String,
        endUs: Long, cancelled: () -> Boolean, onPts: (Long) -> Unit,
    ): DecodedPcm {
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
        var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var encoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING))
            format.getInteger(MediaFormat.KEY_PCM_ENCODING)
        else android.media.AudioFormat.ENCODING_PCM_16BIT
        var out = ShortArray(1 shl 20)
        var outSize = 0
        var firstPtsUs = Long.MIN_VALUE
        fun append(buffer: ByteBuffer, ptsUs: Long) {
            if (firstPtsUs == Long.MIN_VALUE) firstPtsUs = ptsUs
            val float = encoding == android.media.AudioFormat.ENCODING_PCM_FLOAT
            val values = buffer.remaining() / (if (float) 4 else 2)
            if (values > 16_777_216 - outSize) throw IOException("PCM exceeds memory limit")
            if (outSize + values > out.size) {
                var cap = out.size
                while (cap < outSize + values) cap *= 2
                out = out.copyOf(cap)
            }
            if (float) {
                val fb = buffer.asFloatBuffer()
                for (i in 0 until values) {
                    out[outSize + i] = (fb.get(i).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                }
            } else {
                buffer.asShortBuffer().get(out, outSize, values)
            }
            outSize += values
        }
        if (mime == "audio/raw") {
            val packet = ByteBuffer.allocateDirect(1 shl 20).order(ByteOrder.LITTLE_ENDIAN)
            while (true) {
                checkCancelled(cancelled)
                packet.clear()
                val size = extractor.readSampleData(packet, 0)
                if (size < 0) break
                val pts = extractor.sampleTime
                if (pts > endUs) break
                packet.position(0); packet.limit(size)
                append(packet, pts)
                onPts(pts)
                extractor.advance()
            }
            if (outSize == 0) throw IOException("empty audio")
            return DecodedPcm(out.copyOf(outSize), channels, rate, firstPtsUs)
        }
        val codec = MediaCodec.createDecoderByType(mime)
        var started = false
        try {
            codec.configure(format, null, null, 0)
            codec.start(); started = true
            var inputDone = false
            var ended = false
            val info = MediaCodec.BufferInfo()
            var advance = android.os.SystemClock.elapsedRealtime()
            while (!ended) {
                checkCancelled(cancelled)
                if (android.os.SystemClock.elapsedRealtime() - advance > 20_000L)
                    throw IOException("audio codec stalled")
                while (!inputDone) {
                    checkCancelled(cancelled)
                    val slot = codec.dequeueInputBuffer(0)
                    if (slot < 0) break
                    val input = codec.getInputBuffer(slot) ?: throw IOException("no decoder input")
                    val pts = extractor.sampleTime
                    val size = if (extractor.sampleTrackIndex < 0 || pts > endUs) -1 else extractor.readSampleData(input, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(slot, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(slot, 0, size, pts, 0)
                        extractor.advance()
                    }
                }
                var slot = codec.dequeueOutputBuffer(info, 2_000)
                while (slot >= 0 || slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    advance = android.os.SystemClock.elapsedRealtime()
                    checkCancelled(cancelled)
                    if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val f = codec.outputFormat
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        encoding = if (f.containsKey(MediaFormat.KEY_PCM_ENCODING))
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        else android.media.AudioFormat.ENCODING_PCM_16BIT
                    } else if (slot >= 0) {
                        val buf = codec.getOutputBuffer(slot)?.order(ByteOrder.LITTLE_ENDIAN)
                        if (buf != null && info.size > 0) {
                            buf.position(info.offset); buf.limit(info.offset + info.size)
                            append(buf, info.presentationTimeUs)
                            onPts(info.presentationTimeUs)
                        }
                        codec.releaseOutputBuffer(slot, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            ended = true; break
                        }
                    }
                    slot = codec.dequeueOutputBuffer(info, 0)
                }
            }
        } finally {
            if (started) runCatching { codec.stop() }
            runCatching { codec.release() }
        }
        if (outSize == 0) throw IOException("empty audio")
        return DecodedPcm(out.copyOf(outSize), channels, rate, firstPtsUs)
    }

    /** Recorta [startUs, startUs+len) y pasa a estéreo 44.1 kHz exacto. */
    private fun resampleFragment(decoded: DecodedPcm, startUs: Long, lenMs: Long, cancelled: () -> Boolean): ShortArray {
        val frames = (lenMs * AUDIO_RATE / 1000).toInt().coerceAtLeast(1)
        val out = ShortArray(frames * 2)
        val srcFrames = decoded.samples.size / decoded.channels
        fun sample(frame: Double, channel: Int): Float {
            if (frame < 0 || frame >= srcFrames) return 0f
            val i = frame.toInt()
            val frac = (frame - i).toFloat()
            val ch = min(channel, decoded.channels - 1)
            val a = decoded.samples[i * decoded.channels + ch].toFloat()
            val b = if (i + 1 < srcFrames) decoded.samples[(i + 1) * decoded.channels + ch].toFloat() else a
            return a + (b - a) * frac
        }
        for (i in 0 until frames) {
            if (i % 4096 == 0) checkCancelled(cancelled)
            val srcFrame = (startUs - decoded.firstPtsUs).toDouble() * decoded.rate / 1_000_000.0 +
                i.toDouble() * decoded.rate / AUDIO_RATE
            out[i * 2] = sample(srcFrame, 0).toInt().coerceIn(-32768, 32767).toShort()
            out[i * 2 + 1] = sample(srcFrame, 1).toInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    private fun encodeAudio(
        pcm: ShortArray, outFile: File, cancelled: () -> Boolean, progress: (Float) -> Unit,
        bitrate: Int = FRAGMENT_BITRATE,
    ) {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, AUDIO_RATE, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        var releaseMuxer: MediaMuxer? = null
        var started = false
        var lastPts = -1L
        var track = -1
        try {
            val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            releaseMuxer = muxer
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start(); started = true
            val info = MediaCodec.BufferInfo()
            var fedFrames = 0
            val totalFrames = pcm.size / 2
            var inputDone = false
            var ended = false
            var advance = android.os.SystemClock.elapsedRealtime()
            while (!ended) {
                checkCancelled(cancelled)
                if (android.os.SystemClock.elapsedRealtime() - advance > 20_000L)
                    throw IOException("audio codec stalled")
                while (!inputDone) {
                    checkCancelled(cancelled)
                    val slot = codec.dequeueInputBuffer(0)
                    if (slot < 0) break
                    val input = codec.getInputBuffer(slot) ?: throw IOException("no encoder input")
                    input.clear()
                    // El tamaño de entrada AAC depende del codificador del dispositivo.
                    val capacityFrames = input.remaining() / 4
                    if (capacityFrames == 0) throw IOException("empty AAC input")
                    val chunkFrames = minOf(4096, capacityFrames, totalFrames - fedFrames)
                    if (chunkFrames <= 0) {
                        codec.queueInputBuffer(slot, 0, 0,
                            totalFrames * 1_000_000L / AUDIO_RATE,
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        input.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            .put(pcm, fedFrames * 2, chunkFrames * 2)
                        codec.queueInputBuffer(slot, 0, chunkFrames * 4,
                            fedFrames * 1_000_000L / AUDIO_RATE, 0)
                        fedFrames += chunkFrames
                        progress(fedFrames.toFloat() / totalFrames)
                    }
                }
                var slot = codec.dequeueOutputBuffer(info, 2_000)
                while (slot >= 0 || slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    advance = android.os.SystemClock.elapsedRealtime()
                    checkCancelled(cancelled)
                    if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        track = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                    } else if (slot >= 0) {
                        val buf = codec.getOutputBuffer(slot)
                        if (buf != null && info.size > 0 &&
                            info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            buf.position(info.offset); buf.limit(info.offset + info.size)
                            // Algunos AAC entregan una trama de priming con PTS negativo.
                            if (info.presentationTimeUs >= 0L) {
                                check(info.presentationTimeUs > lastPts) { "unordered AAC output" }
                                lastPts = info.presentationTimeUs
                                muxer.writeSampleData(track, buf, info)
                            }
                        }
                        codec.releaseOutputBuffer(slot, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            ended = true; break
                        }
                    }
                    slot = codec.dequeueOutputBuffer(info, 0)
                }
            }
            check(track >= 0 && lastPts >= 0) { "empty AAC output" }
            exportStage("aac-stop") { muxer.stop() }
        } finally {
            if (started) runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { releaseMuxer?.release() }
        }
    }

    /** Acceso aleatorio sobre la fuente de la preview pa MediaExtractor. */
    @androidx.annotation.OptIn(UnstableApi::class)
    private class SourceDataSource(
        private val factory: androidx.media3.datasource.DataSource.Factory,
        private val uri: Uri, private val cancelled: () -> Boolean,
    ) : MediaDataSource() {
        private var ds: androidx.media3.datasource.DataSource? = null
        private var pos = -1L
        private var size = -1L
        // Ventana en memoria (beta.49): MediaExtractor lee en pedacitos y
        // salta; sin ventana cada salto reabría la conexión remota y la
        // descarga tardaba un vergo o tronaba. Con ventana de 1 MiB casi
        // todo se sirve de memoria y la red se lee en secuencia.
        private var window = ByteArray(0)
        private var windowAt = -1L

        private fun openAt(position: Long) {
            runCatching { ds?.close() }
            val next = factory.createDataSource()
            val spec = androidx.media3.datasource.DataSpec.Builder()
                .setUri(uri).setPosition(position)
                .setLength(C.LENGTH_UNSET.toLong()).build()
            checkCancelled(cancelled)
            val length = try { exportStage("audio-source-open") { next.open(spec) } } catch (e: Exception) {
                runCatching { next.close() }
                throw e
            }
            if (length != C.LENGTH_UNSET.toLong()) size = position + length
            ds = next
            pos = position
        }

        private fun fillWindow(position: Long) {
            if (ds == null || pos != position) openAt(position)
            val chunk = ByteArray(1 shl 20)
            var read = 0
            while (read < chunk.size) {
                checkCancelled(cancelled)
                val n = exportStage("audio-source-read") { ds!!.read(chunk, read, chunk.size - read) }
                if (n < 0) break
                if (n == 0) throw IOException("empty audio source read")
                read += n
            }
            pos = position + read
            window = if (read == chunk.size) chunk else chunk.copyOf(read)
            windowAt = position
            if (read > 0 && size < 0 && read < chunk.size) size = position + read
        }

        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (size == 0) return 0
            if (this.size >= 0 && position >= this.size) return -1
            if (position < windowAt || position >= windowAt + window.size) {
                fillWindow(position)
                if (window.isEmpty()) return -1
            }
            val from = (position - windowAt).toInt()
            val n = minOf(size, window.size - from)
            System.arraycopy(window, from, buffer, offset, n)
            return n
        }

        override fun getSize(): Long {
            if (size < 0 && ds == null) runCatching { openAt(0) }
            return size
        }

        override fun close() {
            runCatching { ds?.close() }
            ds = null
            pos = -1
            window = ByteArray(0)
            windowAt = -1
        }
    }

    // ── Video: composición GL sobre la superficie del codificador ──

    private fun encodeVideo(
        req: Request, card: Bitmap, clip: StoryCoverTrack?,
        outFile: File, cancelled: () -> Boolean, onProgress: (Float) -> Unit,
    ) {
        val count = StoryFramePlan.count(req.snippetLenMs * 1000L)
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, W, H).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 8_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, StoryFramePlan.FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
            setInteger(MediaFormat.KEY_PRIORITY, 0)
        }
        val encoder = exportStage("avc-create") {
            val name = android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS)
                .findEncoderForFormat(format)
            if (name != null) MediaCodec.createByCodecName(name)
            else MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        }
        var input: Surface? = null
        var composer: GlComposer? = null
        val drain = StoryAvcDrain(encoder, outFile, count, cancelled, onProgress)
        try {
            android.util.Log.i(EXPORT_TAG, "export stage=avc-start codec=${encoder.name} frames=$count")
            val surface = exportStage("avc-configure") {
                encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                encoder.createInputSurface().also { input = it }
            }
            exportStage("avc-start") { encoder.start() }
            val gl = exportStage("egl-create") { GlComposer(surface, req, card) }
            composer = gl
            drain.start()
            fun render(index: Int) {
                drain.beforeDraw(index)
                val pts = StoryFramePlan.timeUs(index)
                gl.draw(req.snippetStartMs + pts / 1000L, pts)
                drain.submitted(index)
            }
            if (clip == null) {
                check(req.video == null)
                repeat(count) { render(it) }
            } else {
                StoryVideoDecoder(clip, gl.videoTextureId, drain::checkActive, gl::setVideoSize) { matrix, index ->
                    gl.setVideoMatrix(matrix)
                    gl.haveVideoFrame = true
                    render(index)
                }.render()
            }
            exportStage("avc-eos") { drain.finish() }
        } finally {
            drain.close()
            runCatching { composer?.release() }
            runCatching { input?.release() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
        }
    }

    /** Pistas intercaladas por PTS. Un error de stop() impide publicar el archivo. */
    private fun muxCopy(
        videoFile: File, audioFile: File, outFile: File, durationUs: Long,
        cancelled: () -> Boolean, progress: (Float) -> Unit,
    ) {
        val video = MediaExtractor()
        val audio = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            val out = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = out
            fun track(ex: MediaExtractor, file: File, mime: String): Int {
                ex.setDataSource(file.absolutePath)
                val index = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == mime }
                ex.selectTrack(index)
                return out.addTrack(ex.getTrackFormat(index))
            }
            val v = track(video, videoFile, MediaFormat.MIMETYPE_VIDEO_AVC)
            val a = track(audio, audioFile, MediaFormat.MIMETYPE_AUDIO_AAC)
            out.start()
            var buffer = ByteBuffer.allocateDirect(1 shl 20)
            val info = MediaCodec.BufferInfo()
            var videoCount = 0
            var lastVideo = -1L
            var lastAudio = -1L
            fun pts(ex: MediaExtractor) = ex.sampleTime.takeIf { it in 0L until durationUs } ?: Long.MAX_VALUE
            while (true) {
                checkCancelled(cancelled)
                val vt = pts(video)
                val at = pts(audio)
                val time = minOf(vt, at)
                if (time == Long.MAX_VALUE) break
                val isVideo = vt <= at
                val ex = if (isVideo) video else audio
                if (isVideo) {
                    check(time > lastVideo) { "unordered video PTS $time" }
                    lastVideo = time
                    videoCount++
                } else {
                    check(time > lastAudio) { "unordered audio PTS $time" }
                    lastAudio = time
                }
                val size = ex.sampleSize
                if (size !in 1L..16_777_216L) throw IOException("invalid encoded sample")
                if (size > buffer.capacity()) buffer = ByteBuffer.allocateDirect(size.toInt())
                buffer.clear()
                val n = ex.readSampleData(buffer, 0)
                if (n != size.toInt()) throw IOException("truncated encoded sample")
                val flags = if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0)
                    MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                info.set(0, n, time, flags)
                out.writeSampleData(if (isVideo) v else a, buffer, info)
                progress(time.toFloat() / durationUs)
                ex.advance()
            }
            check(videoCount == StoryFramePlan.count(durationUs)) { "incomplete video $videoCount" }
            check(lastAudio >= 0 && durationUs - lastAudio <= 75_000L) { "incomplete audio $lastAudio" }
            info.set(0, 0, durationUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            buffer.clear()
            out.writeSampleData(v, buffer, info)
            out.writeSampleData(a, buffer, info)
            exportStage("mux-stop") { out.stop() }
            progress(1f)
        } finally {
            runCatching { muxer?.release() }
            runCatching { video.release() }
            runCatching { audio.release() }
        }
    }

    private fun removePending(context: Context, uri: Uri) {
        runCatching {
            check(context.contentResolver.delete(uri, null, null) == 1) { "gallery delete failed" }
        }.onFailure { logStoryFailure("gallery-cleanup", it) }
    }

    private fun saveToGallery(
        context: Context, file: File, title: String, cancelled: () -> Boolean, progress: (Float) -> Unit,
    ): Uri {
        val name = "Sonet - " + title.replace(Regex("[\\\\/:*?\"<>|]"), " ")
            .trim().take(60).ifBlank { "historia" } + ".mp4"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Sonet")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("gallery insert failed")
        try {
            val size = file.length()
            val output = resolver.openOutputStream(uri) ?: throw IOException("gallery open failed")
            output.use { out ->
                file.inputStream().use { input ->
                    val buffer = ByteArray(256 * 1024)
                    var copied = 0L
                    while (true) {
                        checkCancelled(cancelled)
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        copied += n
                        progress(copied.toFloat() / size)
                    }
                    check(copied == size && size > 0L) { "incomplete gallery copy" }
                }
            }
            checkCancelled(cancelled)
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            check(resolver.update(uri, values, null, null) == 1) { "gallery publish failed" }
            checkCancelled(cancelled)
            return uri
        } catch (t: Throwable) {
            removePending(context, uri)
            throw t
        }
    }

    /**
     * Composición de cada fotograma: tarjeta, video en su rect de portada,
     * letra/tiempos (bitmap transparente que solo se redibuja cuando cambia
     * la línea o el segundo) y barra de progreso.
     */
    private class GlComposer(
        inputSurface: Surface,
        private val req: Request,
        card: Bitmap,
    ) {
        private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private var context: EGLContext = EGL14.EGL_NO_CONTEXT
        private var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        private val program2d: Int
        private val programExt: Int
        private val programColor: Int
        private val cardTexture: Int
        val videoTextureId: Int
        private val overlayTexture: Int
        private val quad: FloatBuffer
        private val overlayBitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        private val coverBounds by lazy(LazyThreadSafetyMode.NONE) {
            ShareCard.coverRect(
                ShareCardStyle.fromKey(req.styleKey),
                req.target.title, req.target.subtitle,
                if (req.totalMs > 0) req.totalMs else req.target.durationMs,
            )
        }
        private val progressBounds by lazy(LazyThreadSafetyMode.NONE) {
            ShareCard.progressRect(
                ShareCardStyle.fromKey(req.styleKey),
                req.target.title, req.target.subtitle, req.totalMs,
            )
        }
        private var overlayKey = ""
        private var videoMatrix = FloatArray(16).also { android.opengl.Matrix.setIdentityM(it, 0) }
        private var videoW = 0
        private var videoH = 0
        private var videoRotation = 0
        var haveVideoFrame = false

        init {
            check(display != EGL14.EGL_NO_DISPLAY) { "no EGL display" }
            val version = IntArray(2)
            check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize failed ${EGL14.eglGetError()}" }
            try {
                val attribs = intArrayOf(
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                    0x3142, 1, // EGL_RECORDABLE_ANDROID
                    EGL14.EGL_NONE,
                )
                val configs = arrayOfNulls<EGLConfig>(1)
                val numConfigs = IntArray(1)
                check(EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, numConfigs, 0) &&
                    numConfigs[0] > 0) { "eglChooseConfig failed ${EGL14.eglGetError()}" }
                val config = configs[0]!!
                val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
                context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
                check(context != EGL14.EGL_NO_CONTEXT) { "eglCreateContext failed ${EGL14.eglGetError()}" }
                val surfAttribs = intArrayOf(EGL14.EGL_NONE)
                surface = EGL14.eglCreateWindowSurface(display, config, inputSurface, surfAttribs, 0)
                check(surface != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface failed ${EGL14.eglGetError()}" }
                check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent failed ${EGL14.eglGetError()}" }
                // Mantener la cola síncrona del encoder. Intervalo cero puede descartar
                // buffers pendientes y esta Surface no se presenta en pantalla.
                GLES20.glViewport(0, 0, W, H)
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                program2d = buildProgram(FRAG_2D)
                programExt = buildProgram(FRAG_EXT)
                programColor = buildProgram(FRAG_COLOR)
                quad = ByteBuffer.allocateDirect(QUAD.size * 4)
                    .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                        put(QUAD); position(0)
                    }
                cardTexture = uploadBitmap(card)
                val textures = IntArray(2)
                GLES20.glGenTextures(2, textures, 0)
                videoTextureId = textures[0]
                overlayTexture = textures[1]
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTextureId)
                GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                    GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                    GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                    GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                    GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTexture)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, overlayBitmap, 0)
            } catch (t: Throwable) {
                release()
                throw t
            }
        }

        fun setVideoSize(w: Int, h: Int, rotation: Int) {
            videoW = w; videoH = h; videoRotation = rotation
        }

        fun setVideoMatrix(matrix: FloatArray) {
            videoMatrix = matrix
        }

        fun draw(songPositionMs: Long, ptsUs: Long) {
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            // Tarjeta completa.
            drawQuad(program2d, cardTexture, GLES20.GL_TEXTURE_2D,
                0f, 0f, 1f, 1f, 0f, floatArrayOf(0f, 0f, 1f, 1f), null, 0)
            // Video en el rect de portada, recorte centrado como la preview.
            if (req.video != null) {
                check(haveVideoFrame) { "missing cover texture at $ptsUs us" }
                val rect = coverBounds
                val rectAspect = (rect[2] * W) / max(1f, rect[3] * H)
                val rotated = videoRotation == 90 || videoRotation == 270
                val vw = if (rotated) videoH else videoW
                val vh = if (rotated) videoW else videoH
                val videoAspect = if (vh > 0) vw.toFloat() / vh else rectAspect
                var uvW = 1f
                var uvH = 1f
                if (videoAspect > rectAspect) uvW = rectAspect / videoAspect
                else if (videoAspect > 0f) uvH = videoAspect / rectAspect
                drawQuad(programExt, videoTextureId, GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                    rect[0], rect[1], rect[2], rect[3], rect[4] * W,
                    floatArrayOf((1f - uvW) / 2f, (1f - uvH) / 2f, uvW, uvH),
                    videoMatrix, 0)
            }
            // Letra + tiempos.
            updateOverlay(songPositionMs)
            drawQuad(program2d, overlayTexture, GLES20.GL_TEXTURE_2D,
                0f, 0f, 1f, 1f, 0f, floatArrayOf(0f, 0f, 1f, 1f), null, 0)
            // Barra de progreso en vivo.
            if (req.totalMs > 0) {
                val rect = progressBounds
                val barH = 10f * W / 1080f / H
                drawQuad(programColor, 0, 0, rect[0], rect[1], rect[2], barH, 5f,
                    floatArrayOf(0f, 0f, 1f, 1f), null, Color.argb(89, 255, 255, 255))
                val fraction = (songPositionMs.toFloat() / req.totalMs).coerceIn(0f, 1f)
                if (fraction > 0f) {
                    val fillW = max(rect[2] * fraction, barH * H / W)
                    drawQuad(programColor, 0, 0, rect[0], rect[1], fillW, barH, 5f,
                        floatArrayOf(0f, 0f, 1f, 1f), null, req.accentArgb)
                }
            }
            val err = GLES20.glGetError()
            check(err == GLES20.GL_NO_ERROR) { "GL error $err at $ptsUs us" }
            check(EGLExt.eglPresentationTimeANDROID(display, surface, ptsUs * 1000L)) {
                "eglPresentationTime ${EGL14.eglGetError()} at $ptsUs us"
            }
            check(EGL14.eglSwapBuffers(display, surface)) {
                "eglSwapBuffers ${EGL14.eglGetError()} at $ptsUs us"
            }
        }

        private fun drawQuad(
            program: Int, texture: Int, textureTarget: Int,
            x: Float, yTop: Float, w: Float, h: Float, radiusPx: Float,
            uvRect: FloatArray, texMatrix: FloatArray?, colorArgb: Int,
        ) {
            GLES20.glUseProgram(program)
            val aPos = GLES20.glGetAttribLocation(program, "aPos")
            val aUv = GLES20.glGetAttribLocation(program, "aUv")
            quad.position(0)
            GLES20.glEnableVertexAttribArray(aPos)
            GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, quad)
            quad.position(2)
            // El shader de color plano puede eliminar aUv completamente.
            if (aUv >= 0) {
                GLES20.glEnableVertexAttribArray(aUv)
                GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 16, quad)
            }
            val left = -1f + 2f * x
            val bottom = 1f - 2f * (yTop + h)
            val mvp = floatArrayOf(
                2f * w, 0f, 0f, 0f,
                0f, 2f * h, 0f, 0f,
                0f, 0f, 1f, 0f,
                left, bottom, 0f, 1f,
            )
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uMvp"), 1, false, mvp, 0)
            GLES20.glUniform4f(GLES20.glGetUniformLocation(program, "uUvRect"),
                uvRect[0], uvRect[1], uvRect[2], uvRect[3])
            GLES20.glUniform2f(GLES20.glGetUniformLocation(program, "uSizePx"), w * W, h * H)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uRadius"), radiusPx)
            if (texture != 0) {
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glBindTexture(textureTarget, texture)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uTex"), 0)
            }
            texMatrix?.let {
                GLES20.glUniformMatrix4fv(
                    GLES20.glGetUniformLocation(program, "uTexMatrix"), 1, false, it, 0)
            }
            if (program == programColor) {
                GLES20.glUniform4f(GLES20.glGetUniformLocation(program, "uColor"),
                    Color.red(colorArgb) / 255f, Color.green(colorArgb) / 255f,
                    Color.blue(colorArgb) / 255f, Color.alpha(colorArgb) / 255f)
            }
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glDisableVertexAttribArray(aPos)
            if (aUv >= 0) GLES20.glDisableVertexAttribArray(aUv)
        }

        /**
         * Letra igual que la preview (beta.55): fuente por defecto,
         * verso actual nítido y el siguiente abajo borroso; al avanzar
         * el siguiente se desliza hacia arriba quitándose lo borroso y
         * el actual desaparece deslizándose. La traducción va abajito
         * de su verso y se mueve con él. El deslizamiento dura 500 ms
         * desde que entra el verso, igual que en pantalla.
         */
        private fun updateOverlay(songPositionMs: Long) {
            val lines = if (req.showLyric) req.lyricLines else emptyList()
            val current = if (lines.isEmpty()) -1
                else lines.indexOfLast { it.timeMs <= songPositionMs + 150L }
            val second = songPositionMs / 1000
            val sliding = current > 0 && lines[current].timeMs > req.snippetStartMs + 150L &&
                songPositionMs + 150L - lines[current].timeMs in 0L..500L
            // Solo las líneas que pueden estar visibles. Incluir el alpha real también
            // invalida el último fotograma del fundido cuando queda exactamente a cero.
            val baseLine = maxOf(0, current)
            val gaps = if (lines.isEmpty()) "" else
                (maxOf(0, baseLine - 1)..minOf(lines.lastIndex, baseLine + 2)).joinToString {
                    storyLyricGapAlpha(lines, it, songPositionMs).toString()
                }
            val key = "$current|$second|$gaps|${if (sliding) songPositionMs else -1L}"
            if (key == overlayKey) return
            overlayKey = key
            val canvas = Canvas(overlayBitmap)
            canvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
            if (req.showLyric) {
                val portada = req.styleKey == "portada"
                val zoneTop = H * (if (portada) ShareCard.COVER_ZONE_TOP else ShareCard.LYRICS_ZONE_TOP)
                val zoneHeight = H * (if (portada) ShareCard.COVER_ZONE_HEIGHT else ShareCard.LYRICS_ZONE_HEIGHT)
                fun layout(text: CharSequence, size: Float, bold: Boolean, alpha: Int,
                           blurRadius: Float = 0f): StaticLayout {
                    val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(alpha, 255, 255, 255)
                        textSize = size
                        typeface = if (bold) req.lyricFace ?: Typeface.DEFAULT_BOLD
                            else req.translationFace ?: Typeface.DEFAULT
                        if (blurRadius > 0.5f) maskFilter = android.graphics.BlurMaskFilter(
                            blurRadius, android.graphics.BlurMaskFilter.Blur.NORMAL)
                    }
                    // Verso completo, sin «…» (beta.56): envuelve en las
                    // líneas que hagan falta dentro de su zona reservada.
                    return StaticLayout.Builder.obtain(text, 0, text.length, tp, W - (144f * W / 1080f).toInt())
                        .setAlignment(Layout.Alignment.ALIGN_CENTER)
                        .setIncludePad(false).setLineSpacing(0f, if (bold) 1.18f else 1.2f).build()
                }
                if (lines.isNotEmpty()) {
                    // Índice animado determinista: p = avance del
                    // deslizamiento del verso actual (0..1 en 500 ms).
                    val p = if (sliding) androidx.compose.animation.core.FastOutSlowInEasing.transform(
                        ((songPositionMs + 150L - lines[current].timeMs) / 500f).coerceIn(0f, 1f)
                    ) else 1f
                    val animated = max(current, 0) - (1f - p)
                    // Geometría FIJA (beta.56/57), igual que en pantalla:
                    // ranura del mismo alto pa cada verso y ancla superior
                    // fija; la traducción va justo debajo del texto real
                    // del verso, no en una zona reservada (beta.57).
                    val slotH = 128f * W / 360f
                    // Beta.72, igual que en pantalla: ventana con el
                    // verso siguiente completo; el ancla del actual no
                    // se mueve, el alto extra crece hacia abajo.
                    val windowH = slotH + 124f * W / 360f
                    val anchor = zoneTop + (zoneHeight - slotH * 1.38f) / 2f
                    canvas.save()
                    canvas.clipRect(0f, anchor, W.toFloat(), anchor + windowH)
                    val base = kotlin.math.floor(animated).toInt()
                    for (i in (base - 1)..(base + 2)) {
                        val line = lines.getOrNull(i) ?: continue
                        val d = i - animated
                        if (d < -1f || d > 2f) continue
                        val up = d.coerceIn(0f, 1f)
                        // Misma pausa sin letra que en pantalla
                        // (beta.58), determinista por tiempos.
                        val gapAlpha = storyLyricGapAlpha(lines, i, songPositionMs)
                        val alphaF = when {
                            d < 0f -> (1f + d).coerceIn(0f, 1f)
                            d <= 1f -> 1f - 0.55f * d
                            else -> (0.45f * ((1.25f - d) / 0.25f)).coerceIn(0f, 0.45f)
                        } * gapAlpha
                        if (alphaF <= 0.01f) continue
                        // Tamaño solo por el largo del verso, nunca por
                        // la animación: si cambiara al deslizarse, el
                        // verso se re-envolvería a mitad de camino.
                        val size = (when {
                            line.text.length <= 44 -> 72f
                            line.text.length <= 72 -> 63f
                            line.text.length <= 105 -> 55.5f
                            else -> 48f
                        }) * W / 1080f
                        val blur = if (android.os.Build.VERSION.SDK_INT >= 31) 2.6f * up * W / 360f else 0f
                        val main = layout(line.text, size, true,
                            (255 * alphaF).toInt(), blur)
                        val trans = req.translations.getOrNull(i)?.let { t ->
                            val tSize = (when {
                                t.length <= 50 -> 42f
                                t.length <= 85 -> 37.5f
                                else -> 33f
                            }) * W / 1080f
                            layout(t, tSize, false,
                                (165 * alphaF).toInt(), blur)
                        }
                        val y = anchor + d * slotH +
                            42f * W / 1080f * (1f - gapAlpha)
                        canvas.save()
                        canvas.translate(72f * W / 1080f, y)
                        main.draw(canvas)
                        canvas.restore()
                        // Traducción justo debajo del verso, mismo espacio
                        // chico siempre (beta.57).
                        if (trans != null) {
                            canvas.save()
                            canvas.translate(72f * W / 1080f, y + main.height + 12f * W / 1080f)
                            trans.draw(canvas)
                            canvas.restore()
                        }
                    }
                    canvas.restore()
                } else if (req.staticLyric.isNotBlank()) {
                    val mainSize = (when {
                        req.staticLyric.length <= 44 -> 72f
                        req.staticLyric.length <= 72 -> 63f
                        req.staticLyric.length <= 105 -> 55.5f
                        else -> 48f
                    }) * W / 1080f
                    val main = layout(req.staticLyric, mainSize, true, 255)
                    val trans = req.staticTranslation?.let { t ->
                        val tSize = (when {
                            t.length <= 50 -> 42f
                            t.length <= 85 -> 37.5f
                            else -> 33f
                        }) * W / 1080f
                        layout(t, tSize, false, 165)
                    }
                    val extra = if (trans != null) trans.height + 12f * W / 1080f else 0f
                    val top = zoneTop + maxOf(0f, (zoneHeight - main.height - extra) / 2f)
                    canvas.save()
                    canvas.translate(72f * W / 1080f, top)
                    main.draw(canvas)
                    if (trans != null) {
                        canvas.translate(0f, main.height + 12f * W / 1080f)
                        trans.draw(canvas)
                    }
                    canvas.restore()
                }
            }
            if (req.totalMs > 0) {
                val rect = progressBounds
                val totalSec = req.totalMs / 1000
                val atSec = (songPositionMs / 1000).coerceIn(0L, totalSec)
                val label = "%d:%02d  ·  %d:%02d".format(atSec / 60, atSec % 60, totalSec / 60, totalSec % 60)
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(191, 255, 255, 255)
                    textSize = 36f * W / 1080f
                }
                val layout = StaticLayout.Builder.obtain(label, 0, label.length, tp, (rect[2] * W).toInt())
                    .setMaxLines(1).build()
                canvas.save()
                canvas.translate(rect[0] * W, rect[1] * H + 38f * W / 1080f)
                layout.draw(canvas)
                canvas.restore()
            }
            // Título y artista sobre el video (Portada): el video tapa los
            // de la tarjeta, así que van en el overlay, encima de él.
            if (req.styleKey == "portada") {
                fun titleLayout(text: String, size: Float, bold: Boolean, alpha: Int, maxLines: Int): StaticLayout {
                    val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(alpha, 255, 255, 255); textSize = size
                        typeface = Typeface.create(Typeface.DEFAULT,
                            if (bold) Typeface.BOLD else Typeface.NORMAL)
                        setShadowLayer(18f, 0f, 4f, Color.argb(200, 0, 0, 0))
                    }
                    return StaticLayout.Builder.obtain(text, 0, text.length, tp, (900f * W / 1080f).toInt())
                        .setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).build()
                }
                val t = titleLayout(req.target.title, 76f * W / 1080f, true, 255, 2)
                val a = titleLayout(req.target.subtitle, 52f * W / 1080f, false, 220, 1)
                val s = W / 1080f
                val barHeight = if (req.totalMs > 0) 92f * s else 10f * s
                var y = H - 130f * s - barHeight - 44f * s - a.height - 20f * s - t.height
                canvas.save(); canvas.translate(90f * s, y); t.draw(canvas); canvas.restore()
                y += t.height + 20f * s
                canvas.save(); canvas.translate(90f * s, y); a.draw(canvas); canvas.restore()
            }
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTexture)
            GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, overlayBitmap)
        }

        private fun uploadBitmap(bitmap: Bitmap): Int {
            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0])
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            return textures[0]
        }

        private fun buildProgram(fragment: String): Int {
            fun shader(type: Int, source: String): Int {
                val id = GLES20.glCreateShader(type)
                GLES20.glShaderSource(id, source)
                GLES20.glCompileShader(id)
                val status = IntArray(1)
                GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, status, 0)
                check(status[0] != 0) { "shader: ${GLES20.glGetShaderInfoLog(id)}" }
                return id
            }
            val program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER, VERTEX))
            GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER, fragment))
            GLES20.glLinkProgram(program)
            val status = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
            check(status[0] != 0) { "program: ${GLES20.glGetProgramInfoLog(program)}" }
            return program
        }

        fun release() {
            runCatching {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglReleaseThread()
                EGL14.eglTerminate(display)
            }
            overlayBitmap.recycle()
        }

        companion object {
            // Quad unidad: (0,0) abajo-izquierda, (1,1) arriba-derecha.
            // La v de la textura 2D va invertida (la fila 0 del bitmap es
            // arriba); la externa la corrige su matriz de transformación.
            private val QUAD = floatArrayOf(
                0f, 0f, 0f, 1f,
                1f, 0f, 1f, 1f,
                0f, 1f, 0f, 0f,
                1f, 1f, 1f, 0f,
            )
            private const val VERTEX = """
                attribute vec4 aPos;
                attribute vec2 aUv;
                uniform mat4 uMvp;
                uniform vec4 uUvRect;
                varying vec2 vUv;
                varying vec2 vPos01;
                void main() {
                    gl_Position = uMvp * aPos;
                    vUv = uUvRect.xy + aUv * uUvRect.zw;
                    vPos01 = aPos.xy;
                }
            """
            private const val ROUNDED = """
                uniform vec2 uSizePx;
                uniform float uRadius;
                varying vec2 vPos01;
                bool outsideRounded() {
                    if (uRadius <= 0.5) return false;
                    vec2 p = vPos01 * uSizePx;
                    vec2 q = abs(p - uSizePx * 0.5) - (uSizePx * 0.5 - uRadius);
                    float d = length(max(q, vec2(0.0))) + min(max(q.x, q.y), 0.0) - uRadius;
                    return d > 0.0;
                }
            """
            private const val FRAG_2D = """
                precision mediump float;
                uniform sampler2D uTex;
                varying vec2 vUv;
                $ROUNDED
                void main() {
                    if (outsideRounded()) discard;
                    gl_FragColor = texture2D(uTex, vUv);
                }
            """
            private const val FRAG_EXT = """
                #extension GL_OES_EGL_image_external : require
                precision mediump float;
                uniform samplerExternalOES uTex;
                uniform mat4 uTexMatrix;
                varying vec2 vUv;
                $ROUNDED
                void main() {
                    if (outsideRounded()) discard;
                    // El quad ya trae v invertida pa bitmaps y la matriz de la
                    // textura externa también voltea: sin des-invertir aquí el
                    // video salía de cabeza (beta.50).
                    vec2 uv = (uTexMatrix * vec4(vUv.x, 1.0 - vUv.y, 0.0, 1.0)).xy;
                    gl_FragColor = texture2D(uTex, uv);
                }
            """
            private const val FRAG_COLOR = """
                precision mediump float;
                uniform vec4 uColor;
                varying vec2 vUv;
                $ROUNDED
                void main() {
                    if (outsideRounded()) discard;
                    gl_FragColor = vec4(uColor.rgb * uColor.a, uColor.a);
                }
            """
        }
    }
}
