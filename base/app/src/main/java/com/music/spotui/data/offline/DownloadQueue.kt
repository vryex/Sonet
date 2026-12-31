package com.music.spotui.data.offline

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Runs [block] holding [slot], pacing first. The slot is released when [block] calls the
 * release it is handed (the file fetch starting), or when [block] ends, whichever first —
 * and also when pacing or the block is cancelled: pacing used to sit outside the try, so
 * cancelling a song while it paced leaked the only lookup slot and every later download
 * queued forever behind it, all rows reading "En cola" with none active.
 */
internal suspend fun <T> withLookupSlot(
    slot: Semaphore,
    pace: suspend () -> Unit,
    block: suspend (release: () -> Unit) -> T,
): T {
    slot.acquire()
    val released = AtomicBoolean(false)
    fun release() { if (released.compareAndSet(false, true)) slot.release() }
    try {
        pace()
        return block { release() }
    } finally {
        release()
    }
}

/**
 * The download queue's workers, without Android: [offer] starts them on first use, so a queue
 * resumed from disk at launch processes its first song with no intervention. A worker never
 * dies on a song's failure, and a delayed retry ([offerDelayed]) sleeps outside the workers,
 * so one song's backoff never blocks the songs behind it.
 */
internal class DownloadQueueRunner<T>(
    private val scope: CoroutineScope,
    private val workers: Int,
    private val process: suspend (T) -> Unit,
) {
    private val queue = Channel<T>(Channel.UNLIMITED)
    @Volatile private var started = false

    private fun start() {
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
            repeat(workers) {
                scope.launch {
                    for (item in queue) {
                        try {
                            process(item)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            // One song's failure must not kill the worker: the queue behind
                            // it would sit in "En cola" forever with nobody processing it.
                        }
                    }
                }
            }
        }
    }

    fun offer(item: T) {
        start()
        queue.trySend(item)
    }

    /** [item] back into the queue after [delayMs], if it is still wanted then. */
    fun offerDelayed(item: T, delayMs: Long, stillWanted: () -> Boolean) {
        start()
        scope.launch {
            delay(delayMs)
            if (stillWanted()) queue.trySend(item)
        }
    }
}
