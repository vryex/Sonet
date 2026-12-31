/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

import android.util.Log
import app.myspoti.power.EnergySettings
import com.music.spotui.di.Graph
import com.music.spotui.video.MusicVideoController
import kotlinx.coroutines.CancellationException

/**
 * El video de portada de una historia: el que el reproductor ya detecta
 * pa esa canción, en cualquiera de sus dos formas.
 *
 * El reproductor tiene DOS videos y cada look muestra uno: el Canvas de
 * Spotify (fondo en bucle del reproductor inmersivo y del clásico) y el
 * clip oficial sincronizado ([MusicVideoController], solo se prepara en
 * Classic: SongPlayer no lo busca bajo el look inmersivo). Beta.42 dejó
 * Historias solo con el clip oficial, así que una canción con Canvas
 * sonando en el reproductor inmersivo salía «sin video» en el editor
 * aunque el video se estaba viendo (beta.44). Aquí se preguntan las dos
 * fuentes del reproductor y gana la primera que tenga video.
 */
sealed interface StoryCoverVideo {
    val trackId: String

    /** Canvas de Spotify: bucle corto, sin mapa de tiempos. */
    data class Canvas(override val trackId: String, val url: String) : StoryCoverVideo

    /** Clip oficial sincronizado con la posición de la canción. */
    data class Clip(val ready: MusicVideoController.State.Ready) : StoryCoverVideo {
        override val trackId: String get() = ready.trackId
    }
}

object StoryCoverVideos {
    private const val TAG = "StoryVideo"

    class Lookup(val video: StoryCoverVideo?, val stage: String, val retryable: Boolean)

    /**
     * Lo que el reproductor ya sabe de esta canción, sin buscar nada:
     * si el clip oficial está puesto se usa ese; si no, el Canvas ya
     * resuelto (el que se ve de fondo). Al instante, sin red.
     */
    fun known(trackId: String): StoryCoverVideo? {
        val trackId = StorySources.trackIdOf(trackId)
        if (trackId.isBlank()) return null
        val clip = (MusicVideoController.state.value as? MusicVideoController.State.Ready)
            ?.takeIf { it.trackId == trackId }
        val canvasUrl = Graph.api.knownCanvas(trackId)?.getOrNull()?.takeIf { it.isNotBlank() }
            ?: CanvasPlayer.knownCanvasUrl(trackId)
        return when {
            clip != null && MusicVideoController.on.value -> StoryCoverVideo.Clip(clip)
            canvasUrl != null -> StoryCoverVideo.Canvas(trackId, canvasUrl)
            clip != null -> StoryCoverVideo.Clip(clip)
            else -> null
        }
    }

    /**
     * Busca el video en las dos fuentes del reproductor, EN SECUENCIA:
     * primero el Canvas (una consulta ligera) y solo si no hay, el clip
     * oficial. Beta.44 los lanzaba en paralelo y resolver el clip
     * descarga el audio de la canción pa alinearlo: competía con la
     * resolución del audio de la historia/preview y la dejaba muda, y
     * al ganar el Canvas la cancelación del clip quedaba a mitad de
     * descarga. Secuencial, el video nunca bloquea ni silencia el
     * audio; si falla, la historia suena igual con portada fija.
     * [freshCanvas]: un «sin Canvas» guardado no manda en el primer
     * intento al abrir el editor. [ignoreNoneCache]: igual pa el
     * «sin clip» guardado (editor sí, visor no: no re-resolver en bucle).
     */
    suspend fun lookup(
        trackId: String,
        title: String,
        artist: String,
        durationMs: Long,
        freshCanvas: Boolean,
        ignoreNoneCache: Boolean = true,
        // Only the heavy alignment waits for preview audio, never the reverse.
        beforeClip: (suspend () -> Long)? = null,
    ): Lookup {
        val trackId = StorySources.trackIdOf(trackId)
        if (trackId.isBlank()) return Lookup(null, "sin-id", retryable = false)
        known(trackId)?.let {
            Log.i(TAG, "story video: sí (etapa=reproductor)")
            return Lookup(it, "reproductor", retryable = false)
        }
        if (com.music.spotui.data.DataSaver.active) {
            Log.i(TAG, "story video: no (etapa=ahorro-datos)")
            return Lookup(null, "ahorro-datos", retryable = true)
        }
        // 1) Canvas: ligero, con tope pa no colgar el diagnóstico si la
        // sesión tarda en estar lista.
        var canvasStage = "disabled"
        var canvasRetryable = false
        if (EnergySettings.state.value.policy.allowCanvas) {
            var threw = false
            val found = try {
                kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                    Graph.api.lookupCanvas(trackId, fresh = freshCanvas)
                }
            } catch (t: CancellationException) {
                throw t
            } catch (t: Throwable) {
                threw = true
                Log.i(TAG, "canvas exception=${t.javaClass.simpleName}")
                null
            }
            val result = found?.stage ?: if (threw) "exception" else "timeout"
            Log.i(TAG, "canvas=$result")
            val canvasUrl = found?.url?.takeIf { it.isNotBlank() }
            if (canvasUrl != null) {
                CanvasPlayer.noteCanvas(trackId, canvasUrl)
                Log.i(TAG, "story video: sí (etapa=canvas)")
                return Lookup(StoryCoverVideo.Canvas(trackId, canvasUrl), "canvas", retryable = false)
            }
            canvasStage = result
            canvasRetryable = found?.retryable ?: true
        }
        // 2) Clip oficial: solo sin Canvas. Sin duración no se puede
        // verificar; reintentable, la duración puede llegar después.
        val clipDuration = beforeClip?.invoke() ?: durationMs
        known(trackId)?.let { return Lookup(it, "reproductor", retryable = false) }
        if (clipDuration <= 0L) {
            val stage = if (canvasRetryable) canvasStage else "buscando"
            Log.i(TAG, "story video: no (etapa=$stage)")
            return Lookup(null, stage, retryable = true)
        }
        val clip = try {
            MusicVideoController.lookupVideoForStory(
                trackId, title, artist, clipDuration, ignoreNoneCache = ignoreNoneCache)
        } catch (t: CancellationException) {
            throw t
        } catch (t: Throwable) {
            null
        }
        Log.i(TAG, "canvas=$canvasStage clip=${clip?.stage ?: "exception"}")
        if (clip?.ready != null) {
            Log.i(TAG, "story video: sí (etapa=clip)")
            return Lookup(StoryCoverVideo.Clip(clip.ready), "clip", retryable = false)
        }
        // Un error reintentable manda en el diagnóstico; un «sin video»
        // definitivo de las dos fuentes cierra la búsqueda.
        val retryable = canvasRetryable || (clip?.retryable ?: true)
        val stage = when {
            canvasRetryable -> canvasStage
            clip != null -> clip.stage
            else -> "error"
        }
        Log.i(TAG, "story video: no (etapa=$stage)")
        return Lookup(null, stage, retryable = retryable)
    }
}
