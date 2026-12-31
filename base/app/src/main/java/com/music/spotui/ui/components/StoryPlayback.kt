/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.spotui.data.api.ProfileCache
import com.music.spotui.di.PlaybackTiming
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Main thread only. The visit owns the request, the player and the single retry. */
internal class StoryPlayback(
    context: Context,
    private val scope: CoroutineScope,
    private val editor: Boolean,
    private val window: () -> StoryTimeline.Window,
    private val permitted: () -> Boolean,
    private val resolve: suspend (Boolean, PlaybackTiming) -> StorySources.Source,
) {
    private val app = context.applicationContext
    private val epoch = ProfileCache.epoch
    private val owner = ProfileCache.id
    private fun current() = !disposed && epoch == ProfileCache.epoch &&
        (owner == null || owner == ProfileCache.id)
    private fun now() = SystemClock.elapsedRealtime()
    private var guard = StoryStartGuard(now())
    private var trace: PlaybackTiming? = null
    private var job: Job? = null
    private var generation = 0
    private var disposed = false
    private var freshAttempt = false
    private var failed = false
    private var offset = 0L
    private var requested = false
    private var paused = false
    private var pendingFresh: Boolean? = null
    private var reportedProgress = false
    var engine: StoryAudioEngine? = null
        private set
    var source: StorySources.Source? = null
        private set
    var loading by mutableStateOf(false)
        private set
    var advancing by mutableStateOf(false)
        private set
    var exhausted by mutableStateOf(false)
        private set
    var prepared by mutableStateOf(false)
        private set

    /** Only the open editor prepares before Play. No audio intent is implied. */
    fun warm() {
        if (current() && !requested && (trace == null || pendingFresh != null)) {
            trace = PlaybackTiming("editor_open")
            load(pendingFresh ?: false)
        }
    }

    fun begin(timing: PlaybackTiming, elapsed: Long = 0L) {
        if (!current()) return
        val previous = trace
        trace = timing
        requested = true
        reportedProgress = false
        paused = false
        offset = elapsed
        guard = StoryStartGuard(now())
        val existing = engine
        val refresh = exhausted || failed || existing?.failed == true
        exhausted = false
        val pending = pendingFresh
        when {
            refresh -> load(true)
            pending != null -> load(pending)
            existing != null -> {
                if (existing.ended) seek(elapsed)
                existing.trace(timing, prepared = true)
                guard.prepared(now(), elapsed)
                playIfAllowed()
            }
            job?.isActive == true -> timing.mark("join_request_#${previous?.sequence}")
            else -> load(false)
        }
    }

    private fun discard() {
        generation++
        job?.cancel()
        job = null
        engine?.release()
        engine = null
        source = null
        prepared = false
        advancing = false
    }

    private fun load(fresh: Boolean) {
        discard()
        pendingFresh = null
        freshAttempt = fresh
        failed = false
        reportedProgress = false
        val token = generation
        val attempt = checkNotNull(trace)
        val budget = guard.sourceBudget()
        attempt.mark(if (fresh) "resolve_fresh" else "resolve")
        job = scope.launch {
            try {
                val result = withTimeoutOrNull(budget) { resolve(fresh, attempt) }
                coroutineContext.ensureActive()
                if (token != generation || !current()) return@launch
                if (result == null || result is StorySources.Source.None) {
                    trace?.mark(if (result == null) "source_timeout" else "source_none")
                    failed = true
                    if (!requested) exhausted = true
                    return@launch
                }
                val range = window()
                if (!editor) trace?.mark("engine_begin")
                val player = StoryAudioEngine(app, gated = editor)
                engine = player
                source = result
                trace?.mark(StorySources.timingStage(result))
                player.trace(trace, prepared = false)
                if (editor) {
                    player.gate?.window(range.startMs, range.lenMs)
                    player.prepare(result, startMs = range.startMs + offset)
                } else {
                    player.prepare(result, range.startMs, range.endMs, startMs = offset)
                }
                guard.prepared(now(), offset)
                prepared = true
                playIfAllowed()
            } catch (e: CancellationException) {
                coroutineContext.ensureActive()
                if (token == generation) {
                    trace?.mark("source_cancelled")
                    failed = true
                    if (!requested) exhausted = true
                }
            } catch (_: Exception) {
                if (token == generation) {
                    trace?.mark("attempt_error")
                    failed = true
                    if (!requested) exhausted = true
                }
            }
        }
    }

    fun playIfAllowed() {
        if (current() && requested && !exhausted && !failed && permitted()) {
            if (paused) {
                guard.pause(now())
                trace?.mark("resume")
                paused = false
            }
            pendingFresh?.let { load(it) }
            engine?.play()
        }
    }

    // A covered window must not retain the extension ahead of a nested viewer.
    // Preserve the retry budget and the last real position across the interruption.
    fun yieldWindow() {
        pause()
        if (engine == null && job?.isActive == true && !failed) {
            pendingFresh = freshAttempt
            trace?.mark("yield_window")
            discard()
        }
    }

    fun pause(manual: Boolean = false) {
        if (!paused && requested) trace?.mark("pause")
        if (manual) requested = false
        paused = true
        engine?.pause()
        guard.pause(now())
        advancing = false
        loading = false
    }

    fun seek(elapsed: Long) {
        offset = elapsed
        val range = window()
        engine?.gate?.window(range.startMs, range.lenMs)
        engine?.seekTo(if (editor) range.startMs + elapsed else elapsed)
        if (engine != null) guard.prepared(now(), elapsed)
        advancing = false
    }

    /** Sample the real clip position. A motionless isPlaying is still a stall. */
    fun tick(): Long? {
        if (!requested || !current() || !permitted()) {
            if (!editor && !paused) trace?.mark(when {
                !requested -> "tick_unrequested"
                !current() -> "tick_not_current"
                else -> "tick_denied"
            })
            pause()
            return null
        }
        playIfAllowed()
        val player = engine
        val range = window()
        val broken = failed || player?.failed == true
        if (!broken && player?.ended == true) return range.lenMs
        val playing = player?.isPlaying == true
        val position = if (playing && player != null) {
            (player.positionMs - (if (editor) range.startMs else 0L)).coerceIn(0L, range.lenMs)
        } else offset
        val time = now()
        val action = guard.sample(time, broken, playing, position)
        if (action != StoryStartGuard.WAIT) {
            trace?.mark(when {
                broken -> "failure"
                player == null -> "resolve_deadline"
                player.buffering -> "buffer_stall"
                else -> "position_stall"
            })
            if (action == StoryStartGuard.RETRY) {
                trace?.mark("retry")
                load(true)
                loading = true
            } else {
                trace?.mark("give_up")
                requested = false
                exhausted = true
                loading = false
                discard()
            }
            return null
        }
        advancing = guard.advancing()
        loading = guard.loading(time)
        if (!advancing || !playing) return null
        if (!reportedProgress) {
            reportedProgress = true
            trace?.mark("clip_advancing")
        }
        offset = maxOf(offset, position)
        return offset
    }

    fun release() {
        if (disposed) return
        disposed = true
        requested = false
        discard()
    }
}
