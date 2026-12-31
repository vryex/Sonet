/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.extensions

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class SharedAudioRequestsTest {
    @Test fun tapJoinsWarmupEvenIfListLeaves() = runBlocking {
        withTimeout(5_000) {
            val requests = SharedAudioRequests<String, Int>()
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Int>()
            val warm = async { requests.get("p:a") { started.complete(Unit); release.await() } }
            started.await()
            val tap = async(start = CoroutineStart.UNDISPATCHED) { requests.get("p:a") { error("duplicate") } }
            warm.cancelAndJoin()
            assertEquals(7, requests.get("q:a") { 7 })
            release.complete(2)
            assertEquals(2, tap.await())
        }
    }

    @Test fun lateAnswerCannotReplaceFreshOne() = runBlocking {
        withTimeout(5_000) {
            val requests = SharedAudioRequests<String, Int>()
            val release = CompletableDeferred<Int>()
            val published = mutableListOf<Int>()
            val old = async(start = CoroutineStart.UNDISPATCHED) {
                requests.get("a", publish = { published.add(it) }) { release.await() }
            }
            assertEquals(2, requests.get("a", fresh = true, publish = { published.add(it) }) { 2 })
            release.complete(1)
            assertEquals(1, old.await())
            assertEquals(listOf(2), published)
        }
    }

    @Test fun lastReaderCancelsWorkAndMissIsNotCached() = runBlocking {
        withTimeout(5_000) {
            val requests = SharedAudioRequests<String, Int?>()
            val started = CompletableDeferred<Unit>()
            val stopped = CompletableDeferred<Unit>()
            val read = async {
                requests.get("a") {
                    started.complete(Unit)
                    try { awaitCancellation() } finally { stopped.complete(Unit) }
                }
            }
            started.await()
            read.cancelAndJoin()
            stopped.await()
            assertNull(requests.get("a") { null })
            assertEquals(3, requests.get("a") { 3 })
        }
    }

    @Test fun boundedCatalogRequestSurvivesWatchdog() = runBlocking {
        withTimeout(5_000) {
            val requests = SharedAudioRequests<String, Int>(finishWhenUnused = true)
            val release = CompletableDeferred<Int>()
            val first = async(start = CoroutineStart.UNDISPATCHED) { requests.get("a") { release.await() } }
            first.cancelAndJoin()
            val next = async(start = CoroutineStart.UNDISPATCHED) { requests.get("a") { error("duplicate") } }
            release.complete(42)
            assertEquals(42, next.await())
        }
    }

    @Test fun signedAddressExpiresFromIssueNotLastRead() {
        assertTrue(offerFresh(100, 100, 5))
        assertTrue(offerFresh(104, 100, 5))
        assertFalse(offerFresh(105, 100, 5))
        assertFalse(offerFresh(99, 100, 5))
        assertFalse(offerFresh(100, 100, 0))
    }

    @Test fun onlyActualPlaybackRetriesSpeculativeMiss() {
        assertTrue(retryAheadMiss(ahead = false, answeredAhead = true, found = false))
        assertFalse(retryAheadMiss(ahead = true, answeredAhead = true, found = false))
        assertFalse(retryAheadMiss(ahead = false, answeredAhead = false, found = false))
        assertFalse(retryAheadMiss(ahead = false, answeredAhead = true, found = true))
    }
}
