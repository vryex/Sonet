/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.automix

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Mezcla de Stories: mientras un fragmento suena en su reproductor propio, la
 * canción principal SOLO se atenúa en la salida local del teléfono. Nunca se
 * pausa, no se toca su cola, su posición ni su transporte, y no hay nada que
 * restaurar al cerrar (su reloj siguió corriendo). El volumen de otros
 * dispositivos Connect queda fuera.
 *
 * Dos salidas locales posibles: el Web Player (causa propia en
 * SpotifyPlayer.setStoryHushed, sin pisar la del vídeo ni la del espejo) y el
 * reproductor local de descargas/extensiones (ganancia en SegueProcessor,
 * sobre la que cada pista ya recibe, fundidos incluidos).
 */
object StoryMix {
    /** Ganancia local mientras un fragmento es audible; 1 = sin atenuar. */
    @Volatile var gain: Float = 1f
        private set

    private const val DUCK = 0.12f
    private val owners = mutableSetOf<Any>()
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var wanted = false

    /** [owner] (el motor del fragmento) empieza o deja de ser audible. */
    fun audible(owner: Any, on: Boolean) {
        val now = synchronized(owners) {
            if (on) owners.add(owner) else owners.remove(owner)
            owners.isNotEmpty()
        }
        gain = if (now) DUCK else 1f
        if (now == wanted) return
        wanted = now
        // En orden, gana el último deseo: un on/off rápido nunca deja la
        // canción principal silenciada.
        scope.launch {
            lock.withLock {
                runCatching {
                    app.myspoti.host.android.MyspotiRuntime.spotify.player.setStoryHushed(wanted)
                }
            }
        }
    }

    /** Cierre total (visor/editor fuera): nadie suena, sin atenuación. */
    fun releaseAll() {
        synchronized(owners) { owners.clear() }
        gain = 1f
        if (!wanted) return
        wanted = false
        scope.launch {
            lock.withLock {
                runCatching {
                    app.myspoti.host.android.MyspotiRuntime.spotify.player.setStoryHushed(false)
                }
            }
        }
    }
}
