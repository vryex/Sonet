/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.database.StandaloneDatabaseProvider
import app.myspoti.extensions.FileTransform
import app.myspoti.extensions.PatternedBlowfish
import app.myspoti.host.android.Logbook
import com.music.spotui.data.offline.DashLive
import com.music.spotui.data.offline.OfflineCrypto
import com.music.spotui.data.offline.OfflineDownloader
import com.music.spotui.data.offline.OfflineStore
import com.music.spotui.di.PlaybackTiming
import com.music.spotui.extensions.SharedAudioRequests
import com.music.spotui.extensions.offerFresh
import com.music.spotui.extensions.Extensions
import com.music.spotui.extensions.MediaDataSource
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * De dónde suena un fragmento de Stories, sin tocar el reproductor principal:
 * - Descargada: el archivo cifrado de la app, leído solo por
 *   [OfflineCrypto.Factory] (descifra al leer; nunca se copia a la caché).
 * - Sin descargar: una oferta de la extensión de descargas
 *   ([Extensions.download], la misma ruta que bajar la canción), leída por
 *   [MediaDataSource] con la política de red de la app y el agente de
 *   descarga, con caché temporal privada de 64 MiB. No se encola ninguna
 *   descarga ni se exporta nada.
 *
 * Usa el ISRC si está disponible (espera corta inicial solo con el proveedor incluido),
 * aceptando todo tipo de archivo que una descarga acepta (progresivo,
 * `dash-flac` y con transform) y reintentando cuando la fuente no pudo
 * contestar (ocupada, apartada, límite): eso no es «no la tiene» y antes
 * dejaba la historia muda en silencio pa siempre en esa sesión.
 * Sin DRM y sin audio del Web Player como fuente.
 */
object StorySources {

    sealed interface Source {
        /** Archivo local cifrado (o plano) de una descarga de la app. */
        data class Downloaded(val file: File, val durationMs: Long) : Source
        /** Archivo progresivo remoto de la extensión. */
        data class Remote(
            val url: String,
            val headers: Map<String, String>,
            val format: String,
            val cacheKey: String,
            val transform: FileTransform? = null,
        ) : Source
        /** Manifiesto DASH de FLAC en MP4 fragmentado, leído como un archivo. */
        data class Dash(
            val manifest: String,
            val headers: Map<String, String>,
        ) : Source
        data object None : Source
    }

    fun trackIdOf(songId: String): String {
        // Same bare id the player prepares with, whatever shape the song
        // arrived in: spotify:track:ID, an open.spotify.com/track/ID link,
        // or the bare ID. A mismatched id would miss the player's cache.
        // buildSpotifyPlayQuery appends |search text, even for a catalogue hit.
        val raw = songId.trim().substringBefore('|').substringBefore('?').substringBefore('#')
        return when {
            raw.startsWith("spotify:track:") -> raw.removePrefix("spotify:track:").substringBefore(':')
            "/track/" in raw -> raw.substringAfter("/track/").substringBefore('/')
            else -> raw
        }.trim().takeIf { id -> id.all { it.isLetterOrDigit() } }.orEmpty()
    }

    internal fun trackUri(songId: String, spotifyTrackId: String = ""): String {
        val id = trackIdOf(spotifyTrackId).ifBlank { trackIdOf(songId) }
        return if (id.isEmpty()) songId else "spotify:track:$id"
    }

    /** La descarga de esta canción si está en el teléfono (con su duración). */
    fun downloaded(songId: String): Source.Downloaded? {
        val id = trackIdOf(songId)
        if (id.isBlank()) return null
        val track = OfflineStore.tracks[id] ?: return null
        val file = OfflineStore.audioFile(track)
        if (!file.isFile || file.length() <= 0L) return null
        return Source.Downloaded(file, track.durationMs)
    }

    fun downloadedDurationMs(songId: String): Long = downloaded(songId)?.durationMs ?: 0L

    // Ofertas reutilizables unos minutos: abrir la siguiente historia (o
    // volver a la misma) no vuelve a preguntar a la extensión. Máx. 12.
    // Una oferta que falla al sonar se invalida con [fresh]: su dirección
    // pudo caducar y reusarla dejaba la historia muda.
    private data class Offer(val at: Long, val source: Source)
    // Only demanded media may start an extension call. The last waiter cancels it.
    private val requests = SharedAudioRequests<String, Source>()
    private val remoteGate = kotlinx.coroutines.sync.Mutex()
    // Precarga de Inicio (beta.79): una sola en vuelo, siempre cede ante lo
    // urgente. Una resolución urgente de otra canción cancela la precarga en
    // curso (libera la extensión); la de la misma canción se une a su trabajo
    // compartido y suena en cuanto llegue, sin preguntar dos veces.
    private val preloadLock = Any()
    private var preloadJob: Job? = null
    private var preloadKey: String? = null
    private val urgentCount = java.util.concurrent.atomic.AtomicInteger(0)

    /** Hay una resolución urgente (editor/visor) en curso: el precache cede. */
    fun urgentActive(): Boolean = urgentCount.get() > 0

    // Un visor anidado no debe borrar el registro de su padre al cerrarse.
    private val viewers = java.util.concurrent.ConcurrentHashMap<StorySlot, String>()
    internal fun registerViewer(slot: StorySlot) { viewers[slot] = slot.story.id }
    internal fun unregisterViewer(slot: StorySlot) { viewers.remove(slot) }
    internal fun isViewing(storyId: String) = viewers.containsValue(storyId)
    private val writerGate = kotlinx.coroutines.sync.Mutex()
    private val offers = LinkedHashMap<String, Offer>()
    private const val OFFER_TTL_MS = 3 * 60_000L
    private const val OFFER_MAX = 12

    private fun memoKey(profileKey: String, songId: String, title: String, artist: String, album: String, durationMs: Long) =
        "${com.music.spotui.data.api.ProfileCache.epoch}|$profileKey|${trackIdOf(songId)}|$title|$artist|$album|$durationMs"

    /** Solo exportación. El visor y el editor no anidan reintentos. */
    private val RETRY_DELAYS_MS = listOf(0L, 2_000L, 5_000L, 10_000L)

    /**
     * Resuelve la fuente: primero la descarga local; si no, la extensión.
     * [forceRemote] salta la descarga (falló antes de sonar: un intento de red).
     * [fresh] salta la oferta guardada (falló al sonar: dirección caducada).
     * La cancelación se propaga. Una consulta sin oferta devuelve [Source.None].
     */
    suspend fun resolve(
        context: Context,
        profileKey: String,
        songId: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        coverUrl: String,
        forceRemote: Boolean = false,
        fresh: Boolean = false,
        timing: PlaybackTiming? = null,
        preload: Boolean = false,
    ): Source = withContext(Dispatchers.IO) {
        // Nunca en el hilo principal (beta.63): listar descargas y
        // preguntar a la extensión no congelan el editor.
        resolveIo(context, profileKey, songId, title, artist, album,
            durationMs, coverUrl, forceRemote, fresh, timing, preload)
    }

    /**
     * Precarga la oferta de una historia del feed pa que al tocarla suene al
     * instante. Secuencial desde el llamador, tope corto por historia y sin
     * reintentos: si tarda o falla, la siguiente; lo urgente la cancela.
     */
    suspend fun preload(
        context: Context,
        profileKey: String,
        songId: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        coverUrl: String,
    ) {
        if (downloaded(songId) != null || !Extensions.hasDownloadSource()) return
        supervisorScope {
            val work = async {
                resolve(context, profileKey, songId, title, artist, album,
                    durationMs, coverUrl, timing = PlaybackTiming("editor_preload"),
                    preload = true)
            }
            try {
                if (withTimeoutOrNull(15_000L) { work.await() } == null) work.cancel()
            } catch (e: CancellationException) {
                // Lo urgente canceló esta precarga: la pasada sigue con la
                // siguiente. Solo se propaga si el llamador también murió.
                if (!currentCoroutineContext()[Job]!!.isActive) throw e
            }
        }
    }

    private suspend fun resolveIo(
        context: Context,
        profileKey: String,
        songId: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        coverUrl: String,
        forceRemote: Boolean = false,
        fresh: Boolean = false,
        timing: PlaybackTiming? = null,
        preload: Boolean = false,
    ): Source {
        val key = memoKey(profileKey, songId, title, artist, album, durationMs)
        if (preload) {
            val job = currentCoroutineContext()[Job]
            synchronized(preloadLock) {
                preloadJob = job
                preloadKey = key
            }
        } else {
            urgentCount.incrementAndGet()
            synchronized(preloadLock) {
                if (preloadKey != null && preloadKey != key) preloadJob?.cancel()
            }
        }
        try {
            return resolveIoInner(context, profileKey, songId, title, artist, album,
                durationMs, coverUrl, forceRemote, fresh, timing, preload, key)
        } finally {
            if (preload) synchronized(preloadLock) {
                if (preloadKey == key) { preloadJob = null; preloadKey = null }
            } else urgentCount.decrementAndGet()
        }
    }

    private suspend fun resolveIoInner(
        context: Context,
        profileKey: String,
        songId: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        coverUrl: String,
        forceRemote: Boolean,
        fresh: Boolean,
        timing: PlaybackTiming?,
        preload: Boolean,
        key: String,
    ): Source {
        if (!forceRemote) downloaded(songId)?.let {
            Logbook.log("stories audio: downloaded file")
            return it
        }
        val id = trackIdOf(songId)
        if (id.isBlank() || durationMs <= 0L) {
            Logbook.log("stories audio: none (no id or duration)")
            return Source.None
        }
        fun cached(): Source? = synchronized(offers) {
            offers[key]?.takeIf { offerFresh(android.os.SystemClock.elapsedRealtime(), it.at, OFFER_TTL_MS) }?.source
        }
        if (fresh) synchronized(offers) { offers.remove(key) }
        else cached()?.let { timing?.mark("offer_hit"); return it }
        timing?.mark("offer_miss")
        // La precarga nunca encola detrás de lo urgente ni lo estorba: si el
        // visor/editor/exportación están resolviendo, esta pasada se salta.
        if (preload && urgentCount.get() > 0) return Source.None
        return requests.get(key, fresh, publish = { result ->
            if (result !is Source.None) synchronized(offers) {
                if (offers[key]?.source !== result) {
                    offers[key] = Offer(android.os.SystemClock.elapsedRealtime(), result)
                    while (offers.size > OFFER_MAX) offers.remove(offers.keys.first())
                }
            }
        }) {
            if (!fresh) cached()?.let { return@get it }
            remote(key, id, title, artist, album, durationMs, coverUrl, timing, fresh,
                cachedOffer = { if (fresh) null else cached() })
        }
    }

    private suspend fun remote(key: String, id: String, title: String, artist: String,
                               album: String, durationMs: Long, coverUrl: String,
                               timing: PlaybackTiming?, fresh: Boolean,
                               cachedOffer: () -> Source? = { null }): Source {
        if (timing == null && !Extensions.hasDownloadSource()) return Source.None
        val base = Extensions.trackInfo(id, title, artist, album, durationMs,
            coverUrl.takeIf { it.startsWith("http") })
        timing?.mark("isrc_begin")
        // The bundled helper uses ISRC as a last query. Keep the shared lookup alive
        // for the next attempt. Other providers may require the exact recording.
        val track = if (!fresh && timing != null && Extensions.onlyBundledDownload()) {
            kotlinx.coroutines.withTimeoutOrNull(900L) { Extensions.withIsrc(base) } ?: base
        } else Extensions.withIsrc(base)
        timing?.mark(if (track.isrc.isNullOrBlank()) "isrc_missing" else "isrc_found")
        // Progresivo y ligero primero (m4a/mp3 sin transformar); FLAC y DASH
        // solo si no hay otra cosa. Todo lo que una descarga acepta sirve.
        fun fit(files: List<app.myspoti.extensions.DownloadFile>): Int =
            files.maxOfOrNull { fileFit(it) } ?: 0
        // Export keeps its existing backoff. Playback has one budget in StoryPlayback.
        val delays = if (timing == null) RETRY_DELAYS_MS else listOf(0L)
        for (waitMs in delays) {
            if (waitMs > 0) delay(waitMs)
            timing?.mark("gate_wait")
            val source = try {
                remoteGate.withLock {
                    timing?.mark("gate_acquired")
                    cachedOffer() ?: Extensions.download(
                        track, "small", fit = ::fit, bestFit = 3,
                        graceMs = { best -> if (best >= 3) 300L else 1_200L },
                        story = true, storyTrace = timing,
                    ) { rounds ->
                        rounds.flatMap { it.files }.filter { usable(it) }
                            .maxByOrNull { fileFit(it) }?.let { file -> sourceOf(file, key) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Extensions.NotAnswering) {
                timing?.mark("not_answering")
                continue
            } catch (_: Exception) {
                timing?.mark("extension_error")
                return Source.None
            }
            return source ?: Source.None
        }
        return Source.None
    }

    internal fun timingStage(source: Source): String = when (source) {
        is Source.Downloaded -> "source_local"
        is Source.Dash -> "source_dash"
        is Source.Remote -> when {
            source.cacheKey.startsWith("story-fragment:") -> "source_fragment"
            source.transform != null -> "source_transform"
            source.format == "m4a" -> "source_m4a"
            source.format == "mp3" -> "source_mp3"
            source.format == "flac" -> "source_flac"
            else -> "source_remote"
        }
        Source.None -> "source_none"
    }

    internal fun usable(file: app.myspoti.extensions.DownloadFile): Boolean = when {
        file.format == "dash-flac" -> !file.manifest.isNullOrBlank()
        else -> !file.url.isNullOrBlank()
    }

    internal fun sourceOf(file: app.myspoti.extensions.DownloadFile, key: String): Source =
        if (file.format == "dash-flac") {
            Source.Dash(manifest = file.manifest!!, headers = file.headers)
        } else {
            Source.Remote(
                url = file.url!!,
                headers = file.headers,
                format = file.format,
                cacheKey = "story:$key:${file.format}:${file.url.hashCode()}",
                transform = file.transform,
            )
        }

    internal fun fileFit(file: app.myspoti.extensions.DownloadFile): Int = when {
        !usable(file) -> 0
        file.format == "m4a" && file.transform == null -> 3
        file.format == "mp3" && file.transform == null -> 2
        file.format == "m4a" || file.format == "mp3" -> 2
        file.format == "flac" || file.format == "dash-flac" -> 1
        else -> 0
    }

    // Caché temporal privada del proceso: fragmentos remotos ya leídos.
    @Volatile private var cache: SimpleCache? = null

    @OptIn(UnstableApi::class)
    private fun storyCache(context: Context): SimpleCache = cache ?: synchronized(this) {
        cache ?: SimpleCache(
            File(context.cacheDir, "story-fragments"),
            // 64 MiB (beta.84): un fragmento de 60 s a 160 kbps pesa
            // ~1.2 MB; con 24 MiB la caché se llenaba con ~20 historias.
            LeastRecentlyUsedCacheEvictor(64L * 1024 * 1024),
            StandaloneDatabaseProvider(context),
        ).also { cache = it }
    }

    // Diagnóstico temporal. Nunca imprimir la clave ni las cabeceras.
    private val warmReads = java.util.concurrent.ConcurrentHashMap<DataSource, String>()

    /**
     * Fábrica de lectura pa una fuente. La descargada va directa por
     * [OfflineCrypto.Factory] (sin pasar por la caché de red); la remota
     * progresiva por [MediaDataSource] + caché temporal con su clave; la
     * DASH y la transformada se leen como en el reproductor principal.
     */
    @OptIn(UnstableApi::class)
    fun dataSourceFactory(context: Context, source: Source): DataSource.Factory =
        dataSourceFactory(context, source, null)

    @OptIn(UnstableApi::class)
    internal fun dataSourceFactory(context: Context, source: Source, trace: PlaybackTiming?): DataSource.Factory = when (source) {
        is Source.Downloaded -> OfflineCrypto.Factory(context)
        is Source.Dash -> DataSource.Factory { DashDataSource(source) }
        is Source.Remote -> if (source.transform != null) {
            DataSource.Factory { TransformDataSource(source) }
        } else CacheDataSource.Factory()
            .setCache(storyCache(context.applicationContext))
            // La política de red de la app, con las cabeceras de la oferta y
            // el agente de descarga (como al descargar, sin encolar nada).
            .setUpstreamDataSourceFactory(DataSource.Factory {
                val upstream = MediaDataSource(OfflineDownloader.DownloadUa).also { ds ->
                    source.headers.forEach { (k, v) -> ds.setRequestProperty(k, v) }
                }
                if (trace == null && source.cacheKey.startsWith("story-fragment:")) {
                    object : DataSource by upstream {
                        override fun open(dataSpec: DataSpec): Long {
                            warmReads[upstream] = source.cacheKey
                            Logbook.log("stories audio: warm_net_open")
                            return upstream.open(dataSpec)
                        }
                        override fun close() {
                            try { upstream.close() } finally {
                                if (warmReads.remove(upstream) != null) Logbook.log("stories audio: warm_net_close")
                            }
                        }
                    }
                } else if (trace == null) upstream else object : DataSource by upstream {
                    override fun open(dataSpec: DataSpec): Long {
                        if (warmReads.containsValue(source.cacheKey)) trace.mark("warm_overlap")
                        trace.mark(if (dataSpec.position == 0L) "net_open" else "net_range")
                        try {
                            val available = upstream.open(dataSpec)
                            trace.mark(when (upstream.getResponseCode()) {
                                200 -> if (dataSpec.position > 0L) "net_200_skip" else "net_200"
                                206 -> "net_206"
                                else -> "net_other"
                            })
                            return available
                        } catch (e: androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                            trace.mark(when (e.responseCode) {
                                401 -> "net_401"
                                403 -> "net_403"
                                404 -> "net_404"
                                416 -> "net_416"
                                else -> "net_status_error"
                            })
                            throw e
                        } catch (e: IOException) {
                            trace.mark("net_open_io")
                            throw e
                        }
                    }
                }
            })
            .setEventListener(if (trace == null) null else object : CacheDataSource.EventListener {
                override fun onCachedBytesRead(cacheSizeBytes: Long, cachedBytesRead: Long) {
                    if (cachedBytesRead > 0) trace.mark("cache_bytes")
                }
                override fun onCacheIgnored(reason: Int) { trace.mark("cache_ignored") }
            })
            .setCacheKeyFactory { source.cacheKey }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        Source.None -> OfflineCrypto.Factory(context)
    }

    /**
     * Precachea el fragmento completo en la caché de historias (beta.84):
     * baja solo los pedazos que falten, con las cabeceras de la fuente, pa
     * que al abrir la historia el audio ya esté en el teléfono y arranque
     * al instante aunque sea la primera vez. Si ya está completo no toca la
     * red. Cualquier fallo se traga: al verla se streamea como siempre.
     */
    @OptIn(UnstableApi::class)
    suspend fun precacheFragment(context: Context, source: Source.Remote,
                                 storyId: String): Boolean {
        if (source.transform != null) return true
        fun shouldYield() = urgentActive() || isViewing(storyId)
        if (shouldYield()) return false
        // Serializar solo los escritores especulativos, nunca el visor.
        return withContext(Dispatchers.IO) {
            try {
                writerGate.withLock {
                    currentCoroutineContext().ensureActive()
                    if (com.music.spotui.data.DataSaver.active) return@withLock true
                    if (shouldYield()) return@withLock false
                    val dataSource = dataSourceFactory(context, source)
                        .createDataSource() as? CacheDataSource ?: return@withLock true
                    val spec = DataSpec.Builder().setUri(Uri.parse(source.url)).setKey(source.cacheKey).build()
                    val writer = CacheWriter(dataSource, spec, null, null)
                    supervisorScope {
                        val writing = async { writer.cache() }
                        try {
                            while (!writing.isCompleted) {
                                if (shouldYield()) return@supervisorScope false
                                delay(150)
                            }
                            writing.await()
                            true
                        } finally {
                            writer.cancel()
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Logbook.log("stories audio: precache_error")
                true // Fallo no urgente, seguir con el siguiente fragmento.
            }
        }
    }

    fun uriOf(source: Source): Uri? = when (source) {
        is Source.Downloaded -> Uri.fromFile(source.file)
        is Source.Remote -> Uri.parse(source.url)
        is Source.Dash -> Uri.parse("story-dash://fragment")
        Source.None -> null
    }

    /** El manifiesto DASH leído como un solo archivo, como en el reproductor. */
    @OptIn(UnstableApi::class)
    private class DashDataSource(private val source: Source.Dash) : BaseDataSource(false) {
        private var live: DashLive? = null
        private var at = 0L
        private var left = 0L
        private var opened = false

        override fun open(dataSpec: DataSpec): Long {
            transferInitializing(dataSpec)
            val dash = DashLive.open(source.manifest, source.headers, OfflineDownloader.DownloadUa)
            if (dataSpec.position > dash.length) throw IOException("position past the end")
            live = dash
            at = dataSpec.position
            left = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length
                else dash.length - dataSpec.position
            opened = true
            transferStarted(dataSpec)
            return left
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val dash = live ?: return C.RESULT_END_OF_INPUT
            if (length == 0) return 0
            if (left == 0L) return C.RESULT_END_OF_INPUT
            val n = dash.read(at, buffer, offset, minOf(length.toLong(), left).toInt())
            if (n < 0) return C.RESULT_END_OF_INPUT
            at += n
            left -= n
            bytesTransferred(n)
            return n
        }

        override fun getUri(): Uri = Uri.parse("story-dash://fragment")

        override fun close() {
            live = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }

    /** Archivo con transform: se descifra al leer, alineado por segmentos. */
    @OptIn(UnstableApi::class)
    private class TransformDataSource(private val source: Source.Remote) : BaseDataSource(false) {
        private val upstream = MediaDataSource(OfflineDownloader.DownloadUa).also { ds ->
            source.headers.forEach { (k, v) -> ds.setRequestProperty(k, v) }
        }
        private var decoded: InputStream? = null
        private var left = C.LENGTH_UNSET.toLong()
        private var opened = false

        override fun open(dataSpec: DataSpec): Long {
            transferInitializing(dataSpec)
            val transform = source.transform!!
            val aligned = dataSpec.position / transform.segmentBytes * transform.segmentBytes
            val skip = dataSpec.position - aligned
            val spec = DataSpec.Builder()
                .setUri(Uri.parse(source.url))
                .setPosition(aligned)
                .setLength(C.LENGTH_UNSET.toLong())
                .build()
            val available = upstream.open(spec)
            val input = object : InputStream() {
                override fun read(): Int {
                    val b = ByteArray(1)
                    return if (upstream.read(b, 0, 1) < 0) -1 else b[0].toInt() and 255
                }
                override fun read(b: ByteArray, off: Int, len: Int) = upstream.read(b, off, len)
            }
            val stream = PatternedBlowfish.open(input, transform, aligned)
            var toSkip = skip
            while (toSkip-- > 0) if (stream.read() < 0) throw IOException("transform: seek past end")
            decoded = stream
            val rest = if (available == C.LENGTH_UNSET.toLong()) available
                else (available - skip).coerceAtLeast(0)
            left = if (dataSpec.length == C.LENGTH_UNSET.toLong()) rest
                else if (rest == C.LENGTH_UNSET.toLong()) dataSpec.length
                else minOf(rest, dataSpec.length)
            opened = true
            transferStarted(dataSpec)
            return left
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val stream = decoded ?: return C.RESULT_END_OF_INPUT
            if (length == 0) return 0
            if (left == 0L) return C.RESULT_END_OF_INPUT
            val want = if (left == C.LENGTH_UNSET.toLong()) length
                else minOf(length.toLong(), left).toInt()
            val n = stream.read(buffer, offset, want)
            if (n > 0 && left != C.LENGTH_UNSET.toLong()) left -= n
            if (n > 0) bytesTransferred(n)
            return n
        }

        override fun getUri(): Uri = Uri.parse(source.url)

        override fun close() {
            decoded = null
            runCatching { upstream.close() }
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }
}
