/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

import android.media.MediaCodec
import android.media.MediaMuxer
import android.os.SystemClock
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException

/** Consumidor único del AVC. Puede liberar búferes aunque EGL esté bloqueado en swap. */
internal class StoryAvcDrain(
    private val codec: MediaCodec,
    private val file: File,
    private val expected: Int,
    private val cancelled: () -> Boolean,
    private val progress: (Float) -> Unit,
) {
    @Volatile private var closing = false
    @Volatile private var failure: Throwable? = null
    @Volatile private var submitted = 0
    @Volatile private var rendering = -1
    private var written = 0
    private val worker = Thread({ runDrain() }, "StoryAvcDrain")

    fun start() = worker.start()

    fun checkActive() {
        failure?.let { throw it }
        if (cancelled()) throw CancellationException("export cancelled")
    }

    fun beforeDraw(index: Int) {
        checkActive()
        rendering = index
    }

    fun submitted(index: Int) {
        submitted = index + 1
        rendering = -1
        checkActive()
    }

    fun finish() {
        checkActive()
        check(submitted == expected) { "incomplete render $submitted of $expected" }
        codec.signalEndOfInputStream()
        worker.join()
        checkActive()
        check(written == expected) { "incomplete AVC $written of $expected" }
    }

    fun close() {
        closing = true
        worker.join()
    }

    private fun runDrain() {
        var stage = "create"
        var muxer: MediaMuxer? = null
        try {
            val out = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = out
            val bi = MediaCodec.BufferInfo()
            var track = -1
            var advance = SystemClock.elapsedRealtime()
            var previous = Long.MIN_VALUE
            while (!closing) {
                checkActive()
                stage = if (rendering >= 0) "render-or-swap" else "drain"
                if (SystemClock.elapsedRealtime() - advance > 15_000L)
                    throw IOException("no AVC output for 15s")
                val slot = codec.dequeueOutputBuffer(bi, 10_000)
                if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    stage = "format"
                    check(track == -1) { "AVC format changed twice" }
                    track = out.addTrack(codec.outputFormat)
                    out.start()
                } else if (slot >= 0) {
                    try {
                        if (bi.size > 0 && bi.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            stage = "write"
                            check(track >= 0 && written < expected) { "unexpected AVC sample" }
                            val data = codec.getOutputBuffer(slot) ?: throw IOException("missing AVC packet")
                            check(bi.presentationTimeUs > previous) { "non-monotonic AVC PTS ${bi.presentationTimeUs} after $previous" }
                            previous = bi.presentationTimeUs
                            // Sin B-frames. Eliminar únicamente el origen que puede añadir el driver.
                            bi.presentationTimeUs = StoryFramePlan.timeUs(written)
                            out.writeSampleData(track, data, bi)
                            written++
                            advance = SystemClock.elapsedRealtime()
                            progress(written.toFloat() / expected)
                        }
                    } finally {
                        codec.releaseOutputBuffer(slot, false)
                    }
                    if (bi.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        stage = "finalize"
                        check(track >= 0 && written == expected) { "AVC EOS $written of $expected" }
                        out.stop()
                        return
                    }
                }
            }
        } catch (t: Throwable) {
            failure = t
            logStoryFailure("avc-$stage submitted=$submitted written=$written rendering=$rendering", t)
            // Desconectar el consumidor desbloquea al productor si la cola de Surface se llenó.
            runCatching { codec.stop() }
        } finally {
            runCatching { muxer?.release() }
        }
    }
}
