/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.di

import android.os.Handler
import android.os.SystemClock
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import app.myspoti.host.android.Logbook
import java.util.concurrent.atomic.AtomicLong

/** Solo etiquetas constantes y un contador efímero. Nunca pasar metadatos ni direcciones. */
class PlaybackTiming internal constructor(route: String, private val start: Long = SystemClock.elapsedRealtime()) :
    kotlin.coroutines.AbstractCoroutineContextElement(Key) {
    internal val sequence = counter.incrementAndGet()
    private val story = route.startsWith("viewer_") || route.startsWith("editor")
    private val prefix = (if (story) "audio78" else "audio71") + " #$sequence $route"
    init {
        val origin = when (route) {
            "editor_open" -> "open"
            "viewer_auto" -> "auto"
            else -> "tap"
        }
        Logbook.log("$prefix $origin +0ms")
        if (SystemClock.elapsedRealtime() > start) mark("handler")
    }
    internal fun outputAdvancing() {
        mark(if (story) "audible_proxy_audio_position_advancing" else "audio_position_advancing")
    }

    internal fun mark(stage: String) {
        Logbook.log("$prefix $stage +${SystemClock.elapsedRealtime() - start}ms")
    }
    companion object Key : kotlin.coroutines.CoroutineContext.Key<PlaybackTiming> { private val counter = AtomicLong() }
}

/** Un observador por intento. READY, reloj de Media3 y salida de AudioTrack son señales distintas. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class OutputProbe(private val player: ExoPlayer, private val timing: PlaybackTiming) :
    AnalyticsListener, Runnable {
    private val handler = Handler(player.applicationLooper)
    private val index = player.currentMediaItemIndex
    private val origin = player.currentPosition
    private var ready = false
    private var playing = false
    private var advancing = false
    private var closed = false
    private var polls = 0
    init {
        player.addAnalyticsListener(this)
        observe()
    }

    private fun observe() {
        if (closed) return
        if (player.currentMediaItemIndex != index) return close()
        if (!ready && player.playbackState == Player.STATE_READY) {
            ready = true
            timing.mark("READY")
        }
        if (!playing && player.isPlaying && player.volume > 0f) {
            playing = true
            timing.mark("playing")
            handler.postDelayed(this, 25)
        }
    }

    // Al reanudar la misma salida puede faltar el evento de AudioTrack.
    override fun run() {
        if (closed || player.currentMediaItemIndex != index || !player.isPlaying) return
        if (player.currentPosition > origin) timing.mark("position_advanced")
        else if (++polls < 40) handler.postDelayed(this, 25)
    }

    override fun onPlaybackStateChanged(eventTime: AnalyticsListener.EventTime, state: Int) = observe()
    override fun onIsPlayingChanged(eventTime: AnalyticsListener.EventTime, isPlaying: Boolean) = observe()
    override fun onAudioPositionAdvancing(eventTime: AnalyticsListener.EventTime, playoutStartSystemTimeMs: Long) {
        if (!closed && !advancing && eventTime.windowIndex == index &&
            player.currentMediaItemIndex == index && player.isPlaying && player.volume > 0f) {
            observe()
            advancing = true
            timing.outputAdvancing()
        }
    }
    override fun onAudioUnderrun(eventTime: AnalyticsListener.EventTime, bufferSize: Int,
                                 bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) {
        if (!closed && eventTime.windowIndex == index) timing.mark("underrun")
    }

    fun close() {
        if (closed) return
        closed = true
        handler.removeCallbacks(this)
        player.removeAnalyticsListener(this)
    }
}
