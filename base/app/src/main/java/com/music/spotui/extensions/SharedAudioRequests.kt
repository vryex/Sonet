/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.extensions

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/** Comparte trabajo en curso, jamás un resultado negativo. El último interesado cancela salvo consulta acotada de ISRC. */
internal class SharedAudioRequests<K, V>(private val finishWhenUnused: Boolean = false) {
    private class Request<V>(val work: Deferred<V>, var users: Int = 0)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = mutableMapOf<K, Request<V>>()

    suspend fun get(key: K, fresh: Boolean = false, publish: (V) -> Unit = {}, load: suspend () -> V): V {
        val request = synchronized(pending) {
            val old = pending[key]
            val current = if (!fresh && old != null && !old.work.isCompleted) old else {
                lateinit var created: Request<V>
                created = Request(scope.async(start = CoroutineStart.LAZY) {
                    val value = load()
                    synchronized(pending) {
                        if (pending[key] === created) publish(value)
                    }
                    value
                })
                pending[key] = created
                created.work.invokeOnCompletion {
                    synchronized(pending) {
                        if (pending[key] === created) pending.remove(key)
                    }
                }
                created
            }
            current.users++
            current
        }
        try {
            return request.work.await()
        } finally {
            val last = synchronized(pending) {
                request.users--
                val cancel = request.users == 0 && !finishWhenUnused
                if (cancel && pending[key] === request) pending.remove(key)
                cancel
            }
            if (last) request.work.cancel()
        }
    }
}

internal fun offerFresh(now: Long, at: Long, ttl: Long): Boolean = now - at in 0 until ttl

internal fun retryAheadMiss(ahead: Boolean, answeredAhead: Boolean, found: Boolean): Boolean =
    !ahead && answeredAhead && !found
