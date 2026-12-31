/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.spotui.data.api.ProfileCache
import com.music.spotui.data.entity.LyricLine
import com.music.spotui.data.offline.OfflineStore
import com.music.spotui.di.PlaybackTiming
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext

/**
 * Token de generación del visor: cada cambio de story visible avanza la
 * generación y solo la vigente puede arrancar audio. Una resolución que
 * llega tarde (o un bucle viejo) con generación anterior nunca suena.
 */
class StoryAudioGate {
    var generation = 0
        private set
    /** La única story en pantalla; null = ninguna (visor cerrado). */
    var visibleId: String? = null
        private set
    /** App en segundo plano: lo visible tampoco suena hasta volver. */
    var suspended = false
        private set

    fun advance(): Int = ++generation

    /** Quien está en pantalla está activo, punto: sin depender del orden
     *  en que Compose lance los efectos del visor. */
    fun activate(storyId: String): Int {
        visibleId = storyId
        return advance()
    }

    fun deactivate(storyId: String) {
        if (visibleId == storyId) {
            visibleId = null
            advance()
        }
    }

    fun setSuspended(value: Boolean) { suspended = value }

    fun canPlay(storyId: String): Boolean = storyId == visibleId && !suspended

    fun isCurrent(gen: Int, storyId: String, visibleId: String?): Boolean =
        gen == generation && storyId == visibleId && storyId == this.visibleId
}

/**
 * La visita visible posee el motor y la resolución. Preparar tarjeta, letra
 * y video no depende de los reintentos de audio.
 */
class StorySlot(val story: StoryItem) {
    /** Solo la story visible está activa; la precargada nunca suena. */
    @Volatile var active = false
        private set
    /** App en segundo plano: nada de este slot puede arrancar audio. */
    @Volatile var suspended = false
        private set
    var card by mutableStateOf<Bitmap?>(null)
        private set
    var lyrics by mutableStateOf<List<LyricLine>>(emptyList())
        private set
    /** Traducción por verso, alineada con [lyrics]: va abajito de cada
     *  verso original, nunca lo reemplaza (beta.54). */
    var translations by mutableStateOf<List<String?>>(emptyList())
        private set
    var staticTranslation by mutableStateOf<String?>(null)
        private set
    /** Video de portada: el que detecta el reproductor, resuelto al ver
     *  con su misma detección; null = imagen. */
    var storyVideo by mutableStateOf<StoryCoverVideo?>(null)
        private set
    /** Video pedido pero no encontrado tras los intentos: el visor
     *  retira la cubierta oscura y deja la portada normal (beta.53). */
    var videoUnavailable by mutableStateOf(false)
        private set
    internal var playback by mutableStateOf<StoryPlayback?>(null)
        private set
    /** La fuente vigente es el fragmento del servidor (empieza en 0), no la
     *  canción resuelta: cambia la ventana de reproducción y la descarga
     *  WYSIWYG no puede usar esa fuente como si fuera la pista entera. */
    @Volatile private var fragmentSource = false
    private var visuals: Job? = null
    private var released = false

    /** La letra vive solo en Letra (siempre) y Portada (si se pidió). */
    val showsLyrics: Boolean
        get() = story.cardStyle == "letra" || (story.cardStyle == "portada" && story.showLyric)

    fun setActive(value: Boolean) {
        active = value
        if (!value) {
            StorySources.unregisterViewer(this)
            playback?.release()
            playback = null
        }
    }

    fun setSuspended(value: Boolean) {
        suspended = value
        if (value) silence()
    }

    fun silence() { playback?.pause() }
    internal fun playIfAllowed() { playback?.playIfAllowed() }

    internal fun activate(context: Context, scope: CoroutineScope, profileKey: String,
                          suspendedNow: Boolean, trace: PlaybackTiming, epoch: Long, canPlay: () -> Boolean) {
        if (released) return
        setSuspended(suspendedNow)
        StorySources.registerViewer(this)
        setActive(true)
        val appContext = context.applicationContext
        val range = StoryTimeline.Window(story.snippetStartMs.coerceAtLeast(0L),
            story.snippetDurationMs.coerceIn(1_000L, 60_000L))
        playback?.release()
        fragmentSource = false
        playback = StoryPlayback(appContext, scope, editor = false,
            window = { StoryTimeline.viewerWindow(range, fragmentSource) },
            permitted = { active && !released && !suspended && canPlay() }) resolve@{ fresh, timing ->
            fun sameAccount() = StorySession.usable(profileKey, ProfileCache.id, epoch, ProfileCache.epoch)
            suspend fun song(): StorySources.Source {
                if (!sameAccount()) return StorySources.Source.None
                return StorySources.resolve(appContext, profileKey, story.songId, story.title,
                    story.artist, story.album, story.durationMs, story.coverUrl,
                    forceRemote = fresh, fresh = fresh, timing = timing)
            }
            fragmentSource = false
            if (!sameAccount()) return@resolve StorySources.Source.None
            if (fresh || !story.hasAudio || story.id.isBlank() || app.myspoti.engine.BuildConfig.PRUEBAS) {
                if (!fresh) timing.mark("fragment_not_available")
                return@resolve song()
            }

            val expected = epoch to StorySession.hash(profileKey)
            suspend fun fragment(): StorySources.Source.Remote? {
                timing.mark("fragment_session_ready")
                val clip = withContext(Dispatchers.IO) {
                    if (sameAccount() && ProfileCache.verifiedId == profileKey)
                        StoriesApi.fragmentSource(appContext, profileKey, story) else null
                }
                if (!sameAccount() || StoriesStore.binding.value != expected) {
                    timing.mark("fragment_session_lost")
                    return null
                }
                if (clip == null) timing.mark("fragment_token_missing")
                return clip
            }

            // El feed puede ser solo pintura. Esperar la activación de ESTA
            // sesión sin disparar otro registro. Si tarda, el respaldo compite
            // dentro del mismo presupuesto de resolución de StoryPlayback.
            val result = if (StoriesStore.binding.value == expected) fragment() ?: song()
            else coroutineScope {
                timing.mark("fragment_session_wait")
                val clip = async {
                    StoriesStore.binding.first { it == expected }
                    fragment()
                }
                val backup = async {
                    delay(2_000L)
                    timing.mark("fragment_slow_session_backup")
                    song()
                }
                try {
                    select<StorySources.Source> {
                        clip.onAwait { it ?: backup.await() }
                        backup.onAwait { if (it is StorySources.Source.None) clip.await() ?: it else it }
                    }
                } finally {
                    clip.cancel()
                    backup.cancel()
                }
            }
            if (!sameAccount()) return@resolve StorySources.Source.None
            if (result is StorySources.Source.Remote && result.cacheKey.startsWith("story-fragment:")) {
                if (StoriesStore.binding.value != expected) {
                    timing.mark("fragment_session_lost")
                    return@resolve song()
                }
                fragmentSource = true
                timing.mark("fragment_selected")
            }
            result
        }.also { it.begin(trace) }
        // Trabajo hermano: renovar audio nunca cancela una imagen, letra o video pendiente.
        if (visuals == null) visuals = scope.launch {
            // Tarjeta y letra en paralelo, sin bloquear el audio ni al revés.
            // En un reintento del vigilante ya están: no se rehacen.
            launch {
                // Bitmap sin letra: la animada va en su zona reservada.
                card = ShareCard.render(
                    appContext,
                    ShareTarget(story.songId, story.title, story.artist, coverOf(), story.durationMs,
                        story.album, "", positionMs = story.snippetStartMs),
                    ShareCardStyle.fromKey(story.cardStyle),
                    reserveLyricZone = showsLyrics,
                    liveProgress = true,
                    hideCoverTitle = story.cardStyle == "portada",
                )
            }
            if (showsLyrics) launch {
                val lines = StoriesApi.syncedLyrics(story)
                // Traducción elegida al publicar (beta.52): se resuelve al
                // ver, con la caché de la app; si falla o ya está en el
                // idioma, la letra original. La descarga usa estas líneas.
                lyrics = lines
                if (story.showTranslated) {
                    translations = storyLyricTranslations(appContext, lines).orEmpty()
                    if (story.lyric.isNotBlank()) staticTranslation =
                        storyLyricTranslations(appContext,
                            listOf(LyricLine(0L, story.lyric)))?.firstOrNull()
                }
            }
            // Video en paralelo desde el inicio (beta.47): antes se
            // buscaba después de resolver el audio y tardaba muchos
            // segundos en salir. Canvas es ligero y el clip no toca el
            // motor de audio; si falla, portada fija y la historia suena.
            if (story.showVideo) launch {
                val trackId = StorySources.trackIdOf(story.songId)
                storyVideo = StoryCoverVideos.known(trackId)
                (storyVideo as? StoryCoverVideo.Canvas)?.let { CanvasPlayer.warm(appContext, it.url) }
                var attempts = 0
                while (storyVideo == null && !released && attempts < 3) {
                    if (attempts > 0) kotlinx.coroutines.delay(1_000L)
                    if (released || storyVideo != null) break
                    val lookup = StoryCoverVideos.lookup(
                        trackId, story.title, story.artist, story.durationMs,
                        freshCanvas = attempts == 0, ignoreNoneCache = false)
                    attempts++
                    storyVideo = lookup.video
                    (storyVideo as? StoryCoverVideo.Canvas)?.let { CanvasPlayer.warm(appContext, it.url) }
                    if (storyVideo != null || !lookup.retryable) break
                }
                if (storyVideo == null && !released) videoUnavailable = true
            }
        }
    }

    /** Reutiliza los recursos del visor sin abrir un editor ni iniciar otra reproducción. */
    internal suspend fun exportRequest(accent: Int): StoryVideoExport.Request {
        check(story.mine && active && !released)
        // El menú puede abrirse antes de que termine la precarga de letra y video.
        check(kotlinx.coroutines.withTimeoutOrNull(90_000L) {
            visuals?.join()
            true
        } == true)
        check(active && !released)
        val video = if (story.showVideo) checkNotNull(storyVideo) else null
        val duration = story.durationMs.takeIf { it > 0 }
            ?: (story.snippetStartMs + story.snippetDurationMs)
        return StoryVideoExport.Request(
            target = ShareTarget(story.songId, story.title, story.artist, coverOf(), duration,
                story.album, positionMs = story.snippetStartMs),
            styleKey = story.cardStyle,
            card = card,
            showLyric = showsLyrics,
            lyricLines = if (showsLyrics) lyrics else emptyList(),
            staticLyric = if (showsLyrics) story.lyric else "",
            translations = if (showsLyrics) translations else emptyList(),
            staticTranslation = if (showsLyrics) staticTranslation else null,
            snippetStartMs = story.snippetStartMs,
            snippetLenMs = story.snippetDurationMs,
            totalMs = duration,
            video = video,
            accentArgb = accent,
            // El fragmento del servidor empieza en 0: no es la pista entera
            // que la exportación recorta; sin fuente, exporta resolviendo.
            audioSource = playback?.source?.takeUnless {
                playback?.engine?.failed == true || fragmentSource
            },
        )
    }

    /** Portada local de la descarga si la remota no sirve pa mostrarla. */
    private fun coverOf(): String {
        if (story.coverUrl.startsWith("http")) return story.coverUrl
        val id = StorySources.trackIdOf(story.songId)
        val track = OfflineStore.tracks[id] ?: return story.coverUrl
        return OfflineStore.coverFile(track)?.let { Uri.fromFile(it).toString() } ?: story.coverUrl
    }

    fun release() {
        if (released) return
        released = true
        setActive(false)
        visuals?.cancel()
    }
}
