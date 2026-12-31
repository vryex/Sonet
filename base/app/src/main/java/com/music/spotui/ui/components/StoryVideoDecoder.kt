/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import java.io.IOException
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/** Una única textura pendiente. El callback no depende del hilo de Compose. */
internal class StoryVideoDecoder(
    private val track: StoryCoverTrack,
    private val textureId: Int,
    private val checkActive: () -> Unit,
    private val setSize: (Int, Int, Int) -> Unit,
    private val draw: (FloatArray, Int) -> Unit,
) {
    private var tick = 0
    private var stage = "init"
    private var lastPts = -1L

    fun render() {
        val f = track.format
        val mime = f.getString(MediaFormat.KEY_MIME) ?: throw IOException("missing video mime")
        val width = f.getInteger(MediaFormat.KEY_WIDTH)
        val height = f.getInteger(MediaFormat.KEY_HEIGHT)
        fun value(key: String) = if (f.containsKey(key)) f.getInteger(key) else 0
        val rotation = value(MediaFormat.KEY_ROTATION)
        setSize(width, height, rotation)
        val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter {
            !it.isEncoder && !it.isAlias && it.supportedTypes.any { type -> type.equals(mime, true) }
        }.sortedByDescending { info ->
            val supported = runCatching { info.getCapabilitiesForType(mime).isFormatSupported(f) }
                .getOrDefault(false)
            (if (supported) 2 else 0) + (if (info.isHardwareAccelerated) 1 else 0)
        }
        Log.i(EXPORT_TAG, "export stage=decoder-select mime=$mime ${width}x$height rotation=$rotation " +
            "profile=${value(MediaFormat.KEY_PROFILE)} level=${value(MediaFormat.KEY_LEVEL)} " +
            "codecs=${codecs.joinToString { it.name }}")
        if (codecs.isEmpty()) throw IOException("no installed video decoder")
        // Android 10 ya admite la clave. La constante pública llegó en API 31.
        f.setInteger("allow-frame-drop", 0)
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, maxOf(value(MediaFormat.KEY_MAX_INPUT_SIZE),
            track.packets.maxOf { it.size }))
        val callbacks = HandlerThread("StoryFrames").apply { start() }
        try {
            for ((index, info) in codecs.withIndex()) {
                checkActive()
                stage = "create"
                try {
                    decode(info.name, Handler(callbacks.looper), width, height)
                    return
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logStoryFailure("decoder-$stage codec=${info.name} tick=$tick " +
                        "pass=${track.ticks.getOrNull(tick)?.pass} ptsUs=$lastPts", e)
                    checkActive()
                    // Solo el decodificador cambia. No se duplica ningún tick ya entregado.
                    if (stage == "draw" || tick >= track.ticks.size || index == codecs.lastIndex) throw e
                }
            }
        } finally {
            callbacks.quitSafely()
            callbacks.join(1000)
        }
    }

    private fun decode(name: String, handler: Handler, width: Int, height: Int) {
        val st = SurfaceTexture(textureId)
        val ready = Semaphore(0)
        val matrix = FloatArray(16)
        var surface: Surface? = null
        var decoder: MediaCodec? = null
        try {
            st.setDefaultBufferSize(width, height)
            st.setOnFrameAvailableListener({ ready.release() }, handler)
            val output = Surface(st)
            surface = output
            val dec = MediaCodec.createByCodecName(name)
            decoder = dec
            track.file.inputStream().channel.use { channel ->
                while (tick < track.ticks.size) {
                    checkActive()
                    val pass = track.ticks[tick].pass
                    val firstTick = tick
                    Log.d(EXPORT_TAG, "export stage=decoder-start codec=$name pass=$pass tick=$tick")
                    // Cada vuelta empieza con CSD, fotograma clave y PTS locales. El reloj
                    // del codificador y la posición del audio nunca vuelven a cero.
                    stage = "configure"
                    dec.configure(track.format, output, null, 0)
                    stage = "start"
                    dec.start()
                    var packet = track.packets.indexOfLast {
                        it.sync && it.pts <= track.ticks[tick].sourceUs
                    }.coerceAtLeast(0)
                    channel.position(track.packets[packet].offset)
                    var sentEos = false
                    var advance = SystemClock.elapsedRealtime()
                    val bi = MediaCodec.BufferInfo()
                    var highest = 0L
                    lastPts = -1L
                    while (tick < track.ticks.size && track.ticks[tick].pass == pass) {
                        checkActive()
                        if (SystemClock.elapsedRealtime() - advance > 10_000)
                            throw IOException("no decoder output for 10s")
                        stage = "input"
                        while (!sentEos) {
                            checkActive()
                            val id = dec.dequeueInputBuffer(0)
                            if (id < 0) break
                            if (packet == track.packets.size) {
                                dec.queueInputBuffer(id, 0, 0, highest + 1, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sentEos = true
                                break
                            }
                            val sample = track.packets[packet++]
                            val buffer = dec.getInputBuffer(id) ?: throw IOException("missing video input")
                            buffer.clear()
                            if (sample.size > buffer.capacity()) throw IOException("video packet too large")
                            buffer.limit(sample.size)
                            while (buffer.hasRemaining()) {
                                if (channel.read(buffer) <= 0) throw IOException("truncated local video")
                            }
                            val pts = sample.pts - track.origin
                            highest = maxOf(highest, pts)
                            dec.queueInputBuffer(id, 0, sample.size, pts, 0)
                        }
                        stage = "output"
                        val slot = dec.dequeueOutputBuffer(bi, 2_000)
                        if (slot < 0) continue
                        val eos = bi.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        val pts = bi.presentationTimeUs + track.origin
                        val target = track.ticks[tick].sourceUs
                        val picture = bi.size > 0 && bi.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                        val use = picture && pts >= target
                        dec.releaseOutputBuffer(slot, use)
                        if (use) {
                            stage = "texture"
                            val deadline = SystemClock.elapsedRealtime() + 4_000L
                            while (!ready.tryAcquire(25, TimeUnit.MILLISECONDS)) {
                                checkActive()
                                if (SystemClock.elapsedRealtime() >= deadline)
                                    throw IOException("SurfaceTexture timeout at $pts us")
                            }
                            st.updateTexImage()
                            st.getTransformMatrix(matrix)
                            if (pts - target > 100_000L) throw IOException("missing frame $target got $pts")
                            lastPts = pts
                            stage = "draw"
                            while (tick < track.ticks.size && track.ticks[tick].pass == pass &&
                                track.ticks[tick].sourceUs <= pts) {
                                checkActive()
                                draw(matrix, tick)
                                tick++
                            }
                            advance = SystemClock.elapsedRealtime()
                        }
                        stage = "eos"
                        if (eos && tick < track.ticks.size && track.ticks[tick].pass == pass)
                            throw IOException("early video EOS")
                    }
                    stage = "stop"
                    dec.stop()
                    check(tick > firstTick) { "empty cover pass" }
                }
            }
        } finally {
            runCatching { decoder?.release() }
            runCatching { surface?.release() }
            runCatching { st.setOnFrameAvailableListener(null) }
            runCatching { st.release() }
        }
    }
}
