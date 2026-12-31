package com.music.spotui.data.offline

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class DownloadQueueTest {
    private fun await(latch: CountDownLatch) =
        assertTrue("timed out", latch.await(10, TimeUnit.SECONDS))

    @Test fun cancellingWhilePacingReleasesTheLookupSlot() { runBlocking {
        // Regression (beta.15): pacing sat outside the try, so cancelling a song while it
        // paced leaked the only lookup slot and the whole queue sat in "En cola" forever.
        val slot = Semaphore(1)
        val pacing = CountDownLatch(1)
        val first = async(Dispatchers.Unconfined) {
            withLookupSlot(slot, pace = {
                pacing.countDown()
                suspendCancellableCoroutine<Unit> { }
            }) { "never" }
        }
        await(pacing)
        first.cancelAndJoin()
        assertEquals("ok", withLookupSlot(slot, pace = {}) { release -> release(); "ok" })
        // And the early release really frees it for the next lookup.
        assertEquals("again", withLookupSlot(slot, pace = {}) { "again" })
    } }

    @Test fun resumedQueueProcessesItsFirstSongWithoutIntervention() {
        // A queue resumed from disk at launch: offering the pending songs is enough, the
        // workers start by themselves and the first song is processed.
        val job = SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.Unconfined)
        val done = ConcurrentHashMap.newKeySet<String>()
        val latch = CountDownLatch(3)
        val runner = DownloadQueueRunner<String>(scope, workers = 2) { done += it; latch.countDown() }
        listOf("a", "b", "c").forEach { runner.offer(it) }
        await(latch)
        assertEquals(setOf("a", "b", "c"), done)
        job.cancel()
    }

    @Test fun aDelayedRetryDoesNotBlockTheSongsBehindIt() {
        // Regression (beta.15): the backoff slept inside the worker, so two busy answers
        // froze the whole queue. The retry now sleeps outside the workers.
        val job = SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.Unconfined)
        val done = ConcurrentHashMap.newKeySet<String>()
        val nextLatch = CountDownLatch(1)
        val busyLatch = CountDownLatch(1)
        lateinit var runner: DownloadQueueRunner<String>
        runner = DownloadQueueRunner(scope, workers = 1) { item ->
            if (item == "busy" && "busy" !in done) {
                runner.offerDelayed(item, 2_000) { true }
            } else {
                done += item
                if (item == "next") nextLatch.countDown() else busyLatch.countDown()
            }
        }
        runner.offer("busy"); runner.offer("next")
        await(nextLatch)
        // "next" finished long before the retry came back.
        assertTrue("busy" !in done)
        job.cancel()
    }

    @Test fun aFailingSongDoesNotKillTheWorker() {
        val job = SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.Unconfined)
        val latch = CountDownLatch(1)
        val runner = DownloadQueueRunner<String>(scope, workers = 1) { item ->
            if (item == "boom") throw IllegalStateException("boom") else latch.countDown()
        }
        runner.offer("boom"); runner.offer("after")
        await(latch)
        job.cancel()
    }
}
