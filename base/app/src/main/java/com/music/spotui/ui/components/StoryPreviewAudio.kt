/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Recorte móvil del editor: la pista completa queda cargada y desplazable en
 * el reproductor propio, y esta puerta silencia las muestras fuera de la
 * ventana elegida. Mover el selector no recarga ni reinicia la fuente; al
 * estabilizarse el gesto se hace un seek exacto al nuevo inicio.
 */
@UnstableApi
object StoryPreviewAudio {

    class Gate : BaseAudioProcessor() {
        @Volatile var startUs: Long = 0L
        @Volatile var endUs: Long = Long.MAX_VALUE / 4
        @Volatile private var positionUs: Long = 0L

        fun window(startMs: Long, lenMs: Long) {
            startUs = startMs * 1_000L
            endUs = (startMs + lenMs) * 1_000L
        }

        /** Desde [Sink], antes del buffer que describe: su sitio en la canción. */
        fun mark(sourceUs: Long) { positionUs = sourceUs }

        override fun onConfigure(format: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
            if (format.encoding != C.ENCODING_PCM_16BIT && format.encoding != C.ENCODING_PCM_FLOAT)
                return AudioProcessor.AudioFormat.NOT_SET
            if (format.channelCount !in 1..2) return AudioProcessor.AudioFormat.NOT_SET
            return format
        }

        override fun queueInput(input: ByteBuffer) {
            val size = input.remaining()
            if (size == 0) return
            val format = inputAudioFormat
            val frames = size / format.bytesPerFrame
            val at = positionUs
            positionUs = at + frames * 1_000_000L / format.sampleRate
            val out = replaceOutputBuffer(size)
            val start = startUs
            val end = endUs
            // Buffer entero dentro: copia tal cual.
            if (at >= start && positionUs <= end) { out.put(input); out.flip(); return }
            val channels = format.channelCount
            val pcm = input.order(ByteOrder.nativeOrder())
            val frameUs = 1_000_000L / format.sampleRate
            for (f in 0 until frames) {
                val t = at + f * frameUs
                // Rampa de 3 ms en los bordes pa que no chasquee.
                val gain = when {
                    t < start || t >= end -> 0f
                    else -> minOf(1f, (t - start) / 3_000f, (end - t) / 3_000f).coerceAtLeast(0f)
                }
                repeat(channels) {
                    if (format.encoding == C.ENCODING_PCM_FLOAT) out.putFloat(pcm.getFloat() * gain)
                    else out.putShort((pcm.getShort() * gain).toInt().coerceIn(-32768, 32767).toShort())
                }
            }
            out.flip()
        }

        override fun onReset() { positionUs = 0L }
    }

    /** Dice a la [Gate] dónde está cada buffer en la canción. */
    class Sink(sink: AudioSink, private val gate: Gate) : ForwardingAudioSink(sink) {
        private var offsetUs = 0L
        private var last = Long.MIN_VALUE

        override fun setOutputStreamOffsetUs(outputStreamOffsetUs: Long) {
            offsetUs = outputStreamOffsetUs
            super.setOutputStreamOffsetUs(outputStreamOffsetUs)
        }

        override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
            if (presentationTimeUs != last) {
                last = presentationTimeUs
                gate.mark(presentationTimeUs - offsetUs)
            }
            return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        }

        override fun flush() { last = Long.MIN_VALUE; super.flush() }
    }
}
