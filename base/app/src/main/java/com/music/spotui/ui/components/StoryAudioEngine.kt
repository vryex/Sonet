/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.ClippingMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.music.spotui.automix.StoryMix
import com.music.spotui.di.OutputProbe
import com.music.spotui.di.PlaybackTiming

/**
 * El reproductor propio de UN fragmento de Stories (visor o editor).
 *
 * Nunca toca el reproductor principal: ni su cola, ni su canción, ni su
 * posición. No pide foco de audio (la principal sigue sonando, solo atenuada
 * en local por [StoryMix] mientras esto es audible), no crea otra sesión
 * multimedia y excluye vídeo. Al liberarlo no hay nada que restaurar.
 *
 * Visor: la fuente se recorta con [ClippingMediaSource] al intervalo exacto.
 * Editor: la pista queda entera y desplazable, con la puerta de
 * [StoryPreviewAudio] silenciando fuera de la ventana.
 */
@OptIn(UnstableApi::class)
class StoryAudioEngine(context: Context, private val gated: Boolean = false) {
    private val appContext = context.applicationContext
    val gate: StoryPreviewAudio.Gate? = if (gated) StoryPreviewAudio.Gate() else null

    // All engine operations run on the application looper. Also covers nested viewers.
    private companion object { var owner: StoryAudioEngine? = null }

    @Volatile var released = false
        private set
    @Volatile var ended = false
        private set
    @Volatile var failed = false
        private set
    private var timing: PlaybackTiming? = null
    private var probe: OutputProbe? = null
    internal fun trace(value: PlaybackTiming?, prepared: Boolean) {
        timing = value
        probe?.close()
        probe = null
        if (value != null && prepared) {
            value.mark("source_reused")
            value.mark("prepare_reused")
            probe = OutputProbe(exo, value)
        }
    }

    private val exo: ExoPlayer = run {
        val renderers = object : DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                // Sin puerta, el sink por defecto a secas: super.buildAudioSink
                // devuelve AudioSink? en media3 1.8 y no compila como AudioSink.
                val g = gate
                val builder = DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                if (g == null) return builder.build()
                return StoryPreviewAudio.Sink(builder.setAudioProcessors(arrayOf(g)).build(), g)
            }
        }
        ExoPlayer.Builder(appContext, renderers)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                false, // sin gestión de foco: no pausa a nadie
            )
            .setHandleAudioBecomingNoisy(false)
            .setLoadControl(androidx.media3.exoplayer.DefaultLoadControl.Builder()
            // 350 ms de contenido para empezar. No es una espera fija de reloj.
            .setBufferDurationsMs(10_000, 50_000, 350, 1_000)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build())
                    .build()
            .also { player ->
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
                player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_ENDED && !released) {
                            ended = true
                            StoryMix.audible(this@StoryAudioEngine, false)
                            if (owner === this@StoryAudioEngine) owner = null
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        StoryMix.audible(this@StoryAudioEngine,
                            isPlaying && !released && owner === this@StoryAudioEngine)
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (released) return
                        app.myspoti.host.android.Logbook.log(
                            "stories audio: engine error ${error.errorCodeName} (${error.errorCode})")
                        failed = true
                        StoryMix.audible(this@StoryAudioEngine, false)
                        timing?.mark("player_error")
                    }
                })
            }
    }

    /**
     * Prepara [source] en pausa. Con [clipStartMs]/[clipEndMs] la posición del
     * motor es relativa al fragmento (0 = inicio elegido); sin recorte es la
     * posición absoluta en la canción (editor).
     */
    fun prepare(source: StorySources.Source, clipStartMs: Long? = null, clipEndMs: Long? = null,
                startMs: Long = 0L) {
        if (released) return
        val uri = StorySources.uriOf(source) ?: run { failed = true; return }
        ended = false
        failed = false
        pause()
        probe?.close()
        val item = MediaItem.Builder().setUri(uri).apply {
            when {
                source is StorySources.Source.Dash -> setMimeType("audio/mp4")
                (source as? StorySources.Source.Remote)?.format == "m4a" -> setMimeType("audio/mp4")
                (source as? StorySources.Source.Remote)?.format == "mp3" -> setMimeType("audio/mpeg")
                (source as? StorySources.Source.Remote)?.format == "flac" -> setMimeType("audio/flac")
            }
        }.build()
        val fragmentTrace = timing?.takeIf {
            source is StorySources.Source.Remote && source.cacheKey.startsWith("story-fragment:")
        }
        fragmentTrace?.mark("cache_factory_begin")
        val factory = StorySources.dataSourceFactory(appContext, source, fragmentTrace)
        fragmentTrace?.mark("cache_factory_end")
        var mediaSource: MediaSource =
            ProgressiveMediaSource.Factory(factory).createMediaSource(item)
        if (clipStartMs != null && clipEndMs != null && clipEndMs > clipStartMs) {
            mediaSource = ClippingMediaSource(
                mediaSource,
                clipStartMs * 1_000L,
                clipEndMs * 1_000L,
            )
        }
        // El extractor aún puede necesitar la cabecera y el índice remoto.
        exo.setMediaSource(mediaSource, startMs.coerceAtLeast(0L))
        timing?.let {
            it.mark("prepare")
            probe = OutputProbe(exo, it)
        }
        exo.prepare()
    }

    fun play() {
        if (released || failed || ended) return
        if (owner !== this) {
            owner?.pause()
            owner = this
        }
        if (exo.volume != 1f) exo.volume = 1f
        if (!exo.playWhenReady) exo.play()
    }
    fun pause() {
        if (released) return
        if (owner === this) owner = null
        // Corte audible inmediato (beta.40): volumen a cero ANTES de pausar,
        // sin esperar a que el sink vacíe su buffer; play() lo restaura.
        if (exo.volume == 0f && !exo.playWhenReady) return
        if (exo.volume != 0f) exo.volume = 0f
        if (exo.playWhenReady) exo.pause()
        StoryMix.audible(this, false)
    }

    fun seekTo(positionMs: Long) {
        if (released) return
        ended = false
        exo.seekTo(positionMs.coerceAtLeast(0L))
    }

    val positionMs: Long get() = if (released) 0L else exo.currentPosition.coerceAtLeast(0L)
    val durationMs: Long get() = if (released) 0L else exo.duration.takeIf { it > 0 } ?: 0L
    val isPlaying: Boolean get() = !released && exo.isPlaying
    val buffering: Boolean get() = !released && exo.playbackState == Player.STATE_BUFFERING
    val ready: Boolean get() = !released && exo.playbackState == Player.STATE_READY

    fun release() {
        if (released) return
        probe?.close()
        pause()
        released = true
        StoryMix.audible(this, false)
        runCatching { exo.stop() }
        runCatching { exo.release() }
    }
}
