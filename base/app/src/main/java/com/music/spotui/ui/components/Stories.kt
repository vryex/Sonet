package com.music.spotui.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.myspoti.engine.R
import com.music.spotui.di.PlaybackTiming
import app.myspoti.host.android.MyspotiRuntime
import com.bumptech.glide.integration.compose.CrossFade
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.music.spotui.data.api.ProfileCache
import com.music.spotui.ui.immersive.components.ImmersiveSongRow
import com.music.spotui.ui.immersive.shell.immersiveGlassSurface
import com.music.spotui.ui.navigation.isImmersive
import com.music.spotui.ui.immersive.shell.immersiveHazeSource
import com.music.spotui.ui.immersive.shell.LocalImmersiveBackdrop
import com.music.spotui.ui.immersive.shell.LocalImmersiveFrostPage
import com.music.spotui.ui.immersive.shell.backdrop.backdrops.layerBackdrop
import com.music.spotui.ui.immersive.shell.backdrop.backdrops.rememberLayerBackdrop
import com.music.spotui.ui.theme.AppAccent
import com.music.spotui.ui.theme.AppMuted
import com.music.spotui.ui.theme.AppBackground
import com.music.spotui.ui.theme.AppText
import com.music.spotui.ui.theme.tone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

/**
 * Sonet Stories: 24 h song stories, public / friends / selected people.
 * Server: https://sonet-stories.pages.dev (Cloudflare Pages + D1). Device token
 * encrypted at rest with an Android Keystore key. The Spotify access token is
 * sent to the server only once, over HTTPS, to recover/link the account: the
 * server checks the authenticated Spotify profile and discards the proof.
 */


/**
 * Acento de Historias: el del tema activo. En el look inmersivo (liquid
 * glass) es el acento de ese look; en el clásico, el de la app. Antes
 * Historias usaba siempre el clásico, que sin tema elegido cae al verde
 * de Spotify aunque el tema puesto fuera otro (beta.43).
 */
internal fun storyAccentColor(): Color =
    if (com.music.spotui.data.preferences.LookPref.look ==
        com.music.spotui.data.preferences.Look.IMMERSIVE)
        com.music.spotui.ui.immersive.Immersive.Accent
    else AppAccent

/** Texto/icono legible encima del acento, según su luminosidad. */
internal fun storyOnAccent(accent: Color): Color =
    if (accent.luminance() > 0.45f) Color.Black else Color.White

data class StoryUser(val id: String, val username: String, val displayName: String, val friendCode: String = "", val avatarUrl: String = "") {
    /** Nombre bonito del perfil; el username interno feo (sonet.NNNNNN) nunca se muestra. */
    val label: String get() = displayName.ifBlank { if (username.matches(Regex("sonet\\..*"))) "Sonet" else username }
    val handle: String get() = if (username.isBlank()) "" else "@$username"
}

data class StoryItem(
    val id: String,
    val author: StoryUser,
    val audience: String,
    val songId: String,
    val title: String,
    val artist: String,
    val album: String,
    val coverUrl: String,
    val durationMs: Long,
    val cardStyle: String,
    val lyric: String,
    val createdAt: Long,
    val mine: Boolean,
    val seen: Boolean,
    val snippetStartMs: Long = 0L,
    val snippetDurationMs: Long = 15_000L,
    val showLyric: Boolean = true,
    val showVideo: Boolean = false,
    val showTranslated: Boolean = false,
    val viewCount: Int = 0,
    /** El servidor guarda el fragmento AAC ya recortado (beta.81): el visor
     *  lo reproduce directo sin resolver la canción. false = resolver como
     *  siempre (historias viejas o fragmento que no se pudo subir). */
    val hasAudio: Boolean = false,
    /** Bitrate del fragmento en el servidor (beta.83); 0 = viejo a 128 kbps
     *  o desconocido. Solo con >= 160 kbps se reutiliza al guardar. */
    val audioBitrate: Int = 0,
)

/** Caché en memoria de los anillos: al hacer scroll la fila sale de composición y
 *  vuelve; sin esto recargaba el feed y parpadeaba (desaparecía unos ms). */
object StoriesCache {
    var account: StoryUser? = null
    var stories: List<StoryItem> = emptyList()
    var loadedAt: Long = 0L
    var profileKey: String = ""
    var epoch = -1L
    fun matches(key: String) = key.isNotBlank() && epoch == ProfileCache.epoch && profileKey == key
    fun fresh(key: String) = loadedAt > 0 && matches(key) &&
        System.currentTimeMillis() - loadedAt < 60_000
    /** Cambio de cuenta: nada de la anterior se muestra ni se usa pa publicar. */
    fun invalidate() { account = null; stories = emptyList(); loadedAt = 0L; profileKey = "" }
    fun invalidateFeed() { loadedAt = 0L }
}

/** Subida en curso: el anillo de mi foto muestra el progreso hasta terminar/fallar.
 *  Si ya hay una subiendo, la nueva se ENCOLA (antes se descartaba en silencio y
 *  la story se perdía): se suben en orden, una tras otra. */
object StoriesUpload {
    var uploading by mutableStateOf(false)
    var progress by mutableStateOf(0f)
    var failed by mutableStateOf(false)
    private val scope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.Main)
    var ownerEpoch by mutableStateOf(-1L)
        private set
    var failure by mutableStateOf("")
        private set
    private data class Job(val epoch: Long, val block: suspend () -> Unit, val onDone: () -> Unit,
                           val onError: (String) -> Unit)
    private val queue = ArrayDeque<Job>()
    fun start(block: suspend () -> Unit, onDone: () -> Unit, onError: (String) -> Unit) {
        queue.addLast(Job(ProfileCache.epoch, block, onDone, onError))
        if (uploading) return
        uploading = true
        scope.launch {
            while (queue.isNotEmpty()) {
                val job = queue.removeFirst()
                if (job.epoch != ProfileCache.epoch) continue
                ownerEpoch = job.epoch
                failure = ""
                failed = false; progress = 0.05f
                val ticker = launch {
                    while (progress < 0.9f) { kotlinx.coroutines.delay(120); progress += 0.04f }
                }
                runCatching { job.block() }
                    .onSuccess { ticker.cancel(); progress = 1f; if (job.epoch == ProfileCache.epoch) job.onDone() }
                    .onFailure {
                        ticker.cancel()
                        if (job.epoch == ProfileCache.epoch) {
                            failed = true
                            failure = (it as? StoriesApi.ApiError)?.message ?: "upload_error"
                            job.onError(failure)
                        }
                    }
                kotlinx.coroutines.delay(900)
            }
            uploading = false; progress = 0f; failed = false
        }
    }
}

object StoriesStore {
    private const val PREF = "sonet_stories"
    private const val ALIAS = "sonet_stories_token"

    private fun prefs(context: Context) = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    /** Cuenta Stories de UNA cuenta de Spotify (por hash): cada cuenta su usuario/código/token. */
    fun account(context: Context, hash: String): StoryUser? {
        val p = prefs(context)
        val id = p.getString("acct.$hash.id", null) ?: return null
        return StoryUser(id, p.getString("acct.$hash.username", "") ?: "",
            p.getString("acct.$hash.display", "") ?: "",
            p.getString("acct.$hash.code", "") ?: "", p.getString("acct.$hash.avatar", "") ?: "")
    }

    /** Hashes de todas las cuentas Stories guardadas en el teléfono (beta.77). */
    fun hashes(context: Context): List<String> =
        prefs(context).all.keys.mapNotNull { key ->
            key.removePrefix("acct.").removeSuffix(".id")
                .takeIf { key.startsWith("acct.") && key.endsWith(".id") && it.isNotBlank() }
        }.distinct()

    fun tokenFor(context: Context, hash: String): String? {
        val enc = prefs(context).getString("acct.$hash.token", null) ?: return null
        return runCatching { decrypt(enc) }.getOrNull()
    }

    @Synchronized fun saveAccount(context: Context, hash: String, user: StoryUser, token: String?,
                    linked: Boolean? = null) {
        val e = prefs(context).edit()
            .putString("acct.$hash.id", user.id).putString("acct.$hash.username", user.username)
            .putString("acct.$hash.display", user.displayName).putString("acct.$hash.code", user.friendCode)
            .putString("acct.$hash.avatar", user.avatarUrl)
            .remove("current")
        if (!token.isNullOrBlank()) e.putString("acct.$hash.token", encrypt(token))
        if (linked != null) e.putBoolean("acct.$hash.linked", linked)
        e.apply()
    }

    /** ¿La cuenta ya quedó vinculada a esta sesión de Spotify en el servidor?
     *  null = de antes de esta marca (cuentas de register-spotify: vinculadas). */
    fun linked(context: Context, hash: String): Boolean? {
        val p = prefs(context)
        return if (p.contains("acct.$hash.linked")) p.getBoolean("acct.$hash.linked", false) else null
    }

    // Solo ensureAccountLocked activa la sesión. El feed local no la autoriza.
    private val active = MutableStateFlow<Pair<Long, String>?>(null)
    internal val binding = active.asStateFlow()

    fun activate(hash: String, epoch: Long) {
        if (epoch == ProfileCache.epoch) active.value = epoch to hash
    }

    @Suppress("UNUSED_PARAMETER")
    fun currentHash(context: Context): String? {
        val (epoch, hash) = active.value ?: return null
        if (epoch != ProfileCache.epoch) return null
        return hash.takeIf { ProfileCache.id?.let(StorySession::hash) == it }
    }

    @Synchronized fun reject(context: Context, hash: String, rejected: String?) {
        if (rejected.isNullOrBlank() || tokenFor(context, hash) != rejected) return
        prefs(context).edit().remove("acct.$hash.token").apply()
        if (active.value?.second == hash) {
            active.value = null
            StoriesCache.invalidate()
        }
    }

    /** Salir/cambiar de cuenta: el puntero activo deja de apuntar a la anterior. */
    fun clearCurrent(context: Context) {
        active.value = null
        prefs(context).edit().remove("current").apply()
        StoriesCache.invalidate()
    }

    /** Nombre visible elegido en Sonet: no se pisa con el de Spotify. */
    fun customName(context: Context, hash: String): String =
        prefs(context).getString("acct.$hash.customName", "") ?: ""
    fun setCustomName(context: Context, hash: String, name: String) {
        prefs(context).edit().putString("acct.$hash.customName", name).apply()
    }

    /** Cuenta de la sesión activa (la última asegurada). */
    fun user(context: Context): StoryUser? = currentHash(context)?.let { account(context, it) }

    /** Feed guardado en disco por cuenta (beta.80): al abrir la app las
     *  burbujas se pintan al instante y el feed fresco las reemplaza en
     *  segundo plano. Solo pintura de ESA cuenta (llave = hash); las
     *  historias vencidas (>24 h) no se pintan. */
    fun saveFeed(context: Context, hash: String, stories: List<StoryItem>) {
        val arr = JSONArray()
        for (st in stories) arr.put(JSONObject()
            .put("id", st.id).put("audience", st.audience)
            .put("author", JSONObject().put("id", st.author.id)
                .put("username", st.author.username).put("displayName", st.author.displayName)
                .put("friendCode", st.author.friendCode).put("avatarUrl", st.author.avatarUrl))
            .put("song", JSONObject().put("id", st.songId).put("title", st.title)
                .put("artist", st.artist).put("album", st.album)
                .put("coverUrl", st.coverUrl).put("durationMs", st.durationMs))
            .put("cardStyle", st.cardStyle).put("lyric", st.lyric)
            .put("createdAt", st.createdAt).put("mine", st.mine).put("seen", st.seen)
            .put("snippetStartMs", st.snippetStartMs)
            .put("snippetDurationMs", st.snippetDurationMs)
            .put("showLyric", st.showLyric).put("showVideo", st.showVideo)
            .put("showTranslated", st.showTranslated).put("viewCount", st.viewCount)
            .put("hasAudio", st.hasAudio).put("audioBitrate", st.audioBitrate))
        prefs(context).edit().putString("feed.$hash", arr.toString()).apply()
    }

    fun loadFeed(context: Context, hash: String): List<StoryItem> {
        val raw = prefs(context).getString("feed.$hash", null) ?: return emptyList()
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60_000L
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { StoriesApi.parseStory(arr.getJSONObject(it)) }
                .filter { it.createdAt > cutoff }
        }.getOrDefault(emptyList())
    }

    // --- Legado beta.27/28: una sola cuenta pa todo el teléfono (el bug). ---
    fun legacyUser(context: Context): StoryUser? {
        val p = prefs(context)
        val id = p.getString("id", null) ?: return null
        return StoryUser(id, p.getString("username", "") ?: "", p.getString("display", "") ?: "",
            p.getString("code", "") ?: "", p.getString("avatar", "") ?: "")
    }

    fun legacyToken(context: Context): String? {
        val enc = prefs(context).getString("token", null) ?: return null
        return runCatching { decrypt(enc) }.getOrNull()
    }

    fun legacyLinkedHash(context: Context): String? = prefs(context).getString("linked", null)

    fun clearLegacy(context: Context) {
        prefs(context).edit().remove("id").remove("username").remove("display")
            .remove("code").remove("avatar").remove("token").remove("linked").apply()
    }

    private fun key(): javax.crypto.SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? javax.crypto.SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val body = Base64.encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        return "$iv:$body"
    }

    private fun decrypt(enc: String): String {
        val (iv, body) = enc.split(":", limit = 2)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        return String(cipher.doFinal(Base64.decode(body, Base64.NO_WRAP)), Charsets.UTF_8)
    }
}

object StoriesApi {
    private const val BASE = "https://sonet-stories.pages.dev"
    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build()
    }

    class ApiError(message: String, val status: Int = 0, val code: String = "") : Exception(message)

    private fun error(context: Context, code: String, details: String = code, status: Int = 0): ApiError {
        val resource = when (code) {
            "identity_mismatch", "session_changed" -> R.string.stories_identity_error
            "rate_limited", "spotify_unavailable_429" -> R.string.stories_limit_error
            "bridge_anonymous", "bridge_expired", "invalid_spotify_token", "unauthorized" -> R.string.stories_session_error
            "network", "timeout", "spotify_unavailable_network", "spotify_unavailable_timeout" -> R.string.stories_network_error
            "username_taken" -> R.string.stories_username_taken
            "bad_username", "invalid" -> R.string.stories_username_invalid
            else -> R.string.stories_verify_error
        }
        return ApiError(context.getString(resource) + "\n" + details, status, code)
    }

    suspend fun call(context: Context, method: String, path: String, body: JSONObject? = null,
                     tokenOverride: String? = null): JSONObject {
        val epoch = ProfileCache.epoch
        val owner = StoriesStore.currentHash(context)
        val register = path == "/v1/register-spotify"
        val upload = path == "/v1/stories" && method == "POST"
        val secure = register || upload
        try {
            return withContext(Dispatchers.IO) {
                if (epoch != ProfileCache.epoch || (!register && owner == null)) throw error(context, "session_changed")
                val token = tokenOverride ?: owner?.let { StoriesStore.tokenFor(context, it) }
                val builder = Request.Builder().url(BASE + path)
                if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer $token")
                val payload = (body ?: JSONObject()).toString().toRequestBody("application/json".toMediaType())
                when (method) {
                    "GET" -> builder.get()
                    "POST" -> builder.post(payload)
                    "DELETE" -> builder.delete(payload)
                    else -> builder.method(method, payload)
                }
                http.newCall(builder.build()).execute().use { res ->
                    val text = res.body?.string().orEmpty()
                    if (epoch != ProfileCache.epoch) throw error(context, "session_changed")
                    val json = runCatching { JSONObject(text) }.getOrNull()
                    if (!res.isSuccessful) {
                        val err = json?.optJSONObject("error")
                        val code = StorySession.code(err?.optString("code").orEmpty())
                        val diag = err?.optJSONObject("diag")
                        val detail = StorySession.diagnostic(res.code, code, res.header("x-sonet-revision")) {
                            diag?.optString(it).orEmpty()
                        }
                        if (!register && res.code == 401 && owner != null)
                            StoriesStore.reject(context, owner, token)
                        if (upload) throw ApiError(context.getString(R.string.stories_upload_failed) +
                            "\n$detail", res.code, code)
                        // Nunca el mensaje crudo del servidor: mezcla idiomas.
                        // Texto localizado por código + diagnóstico técnico.
                        throw error(context, code.ifBlank { "server_error" }, detail, res.code)
                    }
                    json ?: throw error(context, "response_json", "HTTP ${res.code} response_json", res.code)
                }
            }
        } catch (e: java.net.SocketTimeoutException) { throw error(context, "timeout") }
        catch (e: java.io.IOException) { throw error(context, "network") }
    }

    /**
     * GET con el token de UNA cuenta guardada, sin depender de la sesión activa
     * (beta.77): el aviso de solicitudes revisa también las cuentas que no están
     * en uso. Solo lectura; un 401 retira el token de esa cuenta y de ninguna otra.
     */
    suspend fun callForAccount(context: Context, hash: String, path: String): JSONObject {
        if (app.myspoti.engine.BuildConfig.PRUEBAS)
            throw ApiError(context.getString(app.myspoti.engine.R.string.lab_stories_disabled))
        val token = StoriesStore.tokenFor(context, hash)
            ?: throw error(context, "unauthorized")
        try {
            return withContext(Dispatchers.IO) {
                val builder = Request.Builder().url(BASE + path)
                    .header("Authorization", "Bearer $token").get()
                http.newCall(builder.build()).execute().use { res ->
                    val text = res.body?.string().orEmpty()
                    val json = runCatching { JSONObject(text) }.getOrNull()
                    if (!res.isSuccessful) {
                        if (res.code == 401) StoriesStore.reject(context, hash, token)
                        val code = StorySession.code(
                            json?.optJSONObject("error")?.optString("code").orEmpty())
                        throw error(context, code.ifBlank { "server_error" }, code, res.code)
                    }
                    json ?: throw error(context, "response_json", "HTTP ${res.code} response_json", res.code)
                }
            }
        } catch (e: java.net.SocketTimeoutException) { throw error(context, "timeout") }
        catch (e: java.io.IOException) { throw error(context, "network") }
    }

    // Subida del fragmento (beta.81): hasta ~1 MB en redes lentas, timeouts
    // más amplios que el JSON normal. Mismo cliente base (sin redirects).
    private val uploadHttp by lazy {
        http.newBuilder().readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS).build()
    }

    /** Id de la historia recién creada según la respuesta del POST. */
    fun createdStoryId(json: JSONObject): String? =
        (json.optJSONObject("story")?.let { str(it, "id") } ?: str(json, "id"))
            .takeIf { it.isNotBlank() }

    /**
     * Sube el fragmento AAC ya recortado de una historia publicada
     * (PUT /v1/stories/:id/audio, binario crudo). Solo con el token de la
     * cuenta dueña ([expectedHash] = la que publicó) y sin cambio de sesión:
     * si la cuenta cambió, no se sube nada como la otra. El llamador traga
     * cualquier fallo: la historia ya está publicada sin fragmento.
     */
    suspend fun uploadFragment(context: Context, storyId: String, file: java.io.File,
                               expectedHash: String) {
        if (app.myspoti.engine.BuildConfig.PRUEBAS)
            throw ApiError(context.getString(app.myspoti.engine.R.string.lab_stories_disabled))
        val epoch = ProfileCache.epoch
        if (file.length() !in 1L..1_500_000L) throw error(context, "fragment_size")
        withContext(Dispatchers.IO) {
            if (epoch != ProfileCache.epoch || StoriesStore.currentHash(context) != expectedHash)
                throw error(context, "session_changed")
            val token = StoriesStore.tokenFor(context, expectedHash)?.takeIf { it.isNotBlank() }
                ?: throw error(context, "unauthorized")
            val id = java.net.URLEncoder.encode(storyId, "UTF-8")
            val request = Request.Builder().url("$BASE/v1/stories/$id/audio")
                .header("Authorization", "Bearer $token")
                .header("x-audio-bitrate", StoryVideoExport.FRAGMENT_BITRATE.toString())
                .put(file.asRequestBody("audio/mp4".toMediaType()))
                .build()
            uploadHttp.newCall(request).execute().use { res ->
                res.body?.string()
                if (epoch != ProfileCache.epoch) throw error(context, "session_changed")
                if (!res.isSuccessful) {
                    if (res.code == 401) StoriesStore.reject(context, expectedHash, token)
                    throw error(context, "fragment_upload", "HTTP ${res.code}", res.code)
                }
            }
        }
    }

    /**
     * Fuente directa del fragmento guardado en el servidor (beta.81), o null
     * si la historia no trae fragmento o no hay token de ESTA cuenta: el
     * visor cae a resolver la canción como siempre. [profileKey] es el id de
     * Spotify del visor; el token solo se usa si la cuenta activa asegurada
     * es exactamente la de ese id (nunca el de otra cuenta).
     */
    fun fragmentSource(context: Context, profileKey: String,
                       story: StoryItem): StorySources.Source.Remote? {
        if (!story.hasAudio || story.id.isBlank()) return null
        if (app.myspoti.engine.BuildConfig.PRUEBAS) return null
        val hash = StoriesStore.currentHash(context) ?: run {
            app.myspoti.host.android.Logbook.logEvery("fragment_unbound", 300L, "stories audio: fragment_unbound")
            return null
        }
        if (profileKey.isBlank() || StorySession.hash(profileKey) != hash) {
            app.myspoti.host.android.Logbook.log("stories audio: fragment_wrong_profile")
            return null
        }
        val token = StoriesStore.tokenFor(context, hash)?.takeIf { it.isNotBlank() } ?: run {
            app.myspoti.host.android.Logbook.logEvery("fragment_no_token", 300L, "stories audio: fragment_no_token")
            return null
        }
        val id = java.net.URLEncoder.encode(story.id, "UTF-8")
        return StorySources.Source.Remote(
            url = "$BASE/v1/stories/$id/audio",
            headers = mapOf("Authorization" to "Bearer $token"),
            format = "m4a",
            cacheKey = "story-fragment:${story.id}",
        )
    }

    /**
     * Baja el fragmento del servidor a un temporal pa reutilizarlo al
     * guardar la historia (beta.83), o null si no se puede: sin fragmento a
     * calidad de guardado, sin token de ESTA cuenta o cualquier fallo de red.
     * El llamador cae al camino completo de siempre y borra el temporal.
     */
    suspend fun downloadFragment(context: Context, story: StoryItem): java.io.File? {
        if (!story.hasAudio || story.id.isBlank() ||
            story.audioBitrate < StoryVideoExport.FRAGMENT_BITRATE) return null
        if (app.myspoti.engine.BuildConfig.PRUEBAS) return null
        val epoch = ProfileCache.epoch
        val hash = StoriesStore.currentHash(context) ?: return null
        val token = StoriesStore.tokenFor(context, hash)?.takeIf { it.isNotBlank() }
            ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val id = java.net.URLEncoder.encode(story.id, "UTF-8")
                val request = Request.Builder().url("$BASE/v1/stories/$id/audio")
                    .header("Authorization", "Bearer $token")
                    .get().build()
                uploadHttp.newCall(request).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    val body = res.body ?: return@use null
                    if (body.contentLength() > 1_500_000L) return@use null
                    val tmp = java.io.File(context.cacheDir,
                        "story-save-fragment-${System.nanoTime()}.m4a")
                    try {
                        body.byteStream().use { input ->
                            tmp.outputStream().use { input.copyTo(it) }
                        }
                        if (epoch != ProfileCache.epoch ||
                            tmp.length() !in 1L..1_500_000L) {
                            tmp.delete(); null
                        } else tmp
                    } catch (e: Exception) {
                        tmp.delete(); throw e
                    }
                }
            }.getOrElse { e ->
                if (e is kotlinx.coroutines.CancellationException) throw e
                null
            }
        }
    }

    /** optString convierte JSON null en el texto "null": nunca mostrar eso. */
    fun str(o: JSONObject, key: String): String =
        if (o.isNull(key)) "" else o.optString(key).takeIf { it != "null" } ?: ""

    fun parseUser(o: JSONObject) = StoryUser(
        str(o, "id"), str(o, "username"), str(o, "displayName"), str(o, "friendCode"),
        str(o, "avatarUrl"),
    )

    // A cancelled UI waiter must not remove or cancel a live token rotation.
    private val flightLock = Any()
    private val flights = mutableMapOf<Triple<Long, String, Boolean>, kotlinx.coroutines.Deferred<StoryUser>>()
    private val rotation = kotlinx.coroutines.sync.Mutex()
    // Reuse a recent failure on scroll/open. Only the explicit retry button
    // bypasses this short debounce. No credentials or raw server strings.
    private class Failure(val epoch: Long, val until: Long, val message: String, val status: Int, val code: String)
    @Volatile private var recent: Failure? = null
    private val ensureScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    suspend fun ensureAccount(context: Context, force: Boolean = false, retry: Boolean = false): StoryUser {
        // Sonet Pruebas never registers an account nor touches the real
        // Historias server: no mixing with the daily app.
        if (app.myspoti.engine.BuildConfig.PRUEBAS)
            throw ApiError(context.getString(app.myspoti.engine.R.string.lab_stories_disabled))
        val epoch = ProfileCache.epoch
        val app = context.applicationContext
        val id = ProfileCache.awaitId(app, 18_000)
            ?: throw error(app, "profile_missing", "profile_missing t=${System.currentTimeMillis()}")
        val last = recent
        if (!force && !retry && last != null && last.epoch == epoch &&
            android.os.SystemClock.elapsedRealtime() < last.until && StoriesStore.currentHash(app) == null)
            throw ApiError(last.message, last.status, last.code)
        val key = Triple(epoch, id, force)
        val deferred = synchronized(flightLock) {
            flights[key] ?: ensureScope.async {
                rotation.withLock {
                    try {
                        ensureAccountLocked(app, id, epoch, force).also { recent = null }
                    } catch (e: ApiError) {
                        if (epoch == ProfileCache.epoch)
                            recent = Failure(epoch, android.os.SystemClock.elapsedRealtime() + 30_000,
                                e.message.orEmpty(), e.status, e.code)
                        throw e
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (_: Exception) { throw error(app, "local_error") }
                }
            }.also { task ->
                flights[key] = task
                task.invokeOnCompletion {
                    synchronized(flightLock) { if (flights[key] === task) flights.remove(key) }
                }
            }
        }
        val result = deferred.await()
        if (!StorySession.usable(id, ProfileCache.id, epoch, ProfileCache.epoch))
            throw error(app, "session_changed")
        return result
    }

    // Never stringify a token-bearing object.
    private class SpotifyProof(val access: String, val cid: String, val version: String)

    private suspend fun spotifyAccessToken(context: Context, epoch: Long): SpotifyProof {
        var reason = "bridge_error"
        repeat(3) { attempt ->
            if (epoch != ProfileCache.epoch) throw error(context, "session_changed")
            try {
                val t = kotlinx.coroutines.withTimeoutOrNull(6_000) {
                    MyspotiRuntime.spotify.bridge.call("token.get").jsonObject
                }
                fun field(k: String) = t?.get(k)?.jsonPrimitive?.contentOrNull.orEmpty()
                val access = field("accessToken")
                val expires = field("expiresAtMs").toLongOrNull()
                reason = when {
                    t == null -> "bridge_timeout"
                    field("isAnonymous") == "true" -> "bridge_anonymous"
                    access.isBlank() -> "bridge_empty"
                    expires != null && expires <= System.currentTimeMillis() + 15_000 -> "bridge_expired"
                    else -> return SpotifyProof(access, field("clientId"), field("appVersion"))
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { reason = "bridge_error" }
            if (attempt < 2) kotlinx.coroutines.delay(500L * (attempt + 1))
        }
        throw error(context, reason)
    }

    private suspend fun ensureAccountLocked(context: Context, id: String, epoch: Long, force: Boolean): StoryUser {
        fun checkSession() {
            if (!StorySession.usable(id, ProfileCache.id, epoch, ProfileCache.epoch))
                throw error(context, "session_changed")
        }
        checkSession()
        val hash = StorySession.hash(id)
        // Never guess the owner of an unbound single-account legacy record.
        if (StoriesStore.legacyLinkedHash(context) == hash) {
            StoriesStore.legacyUser(context)?.let { legacy ->
                if (StoriesStore.account(context, hash) == null)
                    StoriesStore.saveAccount(context, hash, legacy, StoriesStore.legacyToken(context), true)
                StoriesStore.clearLegacy(context)
            }
        }
        val mine = StoriesStore.account(context, hash)
        val device = StoriesStore.tokenFor(context, hash)
        val linked = StoriesStore.linked(context, hash)
        val hasToken = !device.isNullOrBlank()
        val verified = StoriesStore.currentHash(context) == hash && linked == true && hasToken
        val custom = StoriesStore.customName(context, hash)
        val name = ProfileCache.name.orEmpty()
        val avatar = ProfileCache.imageUrl.orEmpty()
        val display = custom.ifBlank { name.ifBlank { "Sonet" } }
        var proof = StorySession.needsProof(force, mine != null, hasToken, linked)
        var lengths = "cidLen=0 verLen=0 prepared=false"
        fun diagnostic() = "$lengths proof=$proof mine=${mine != null} device=$hasToken linked=$linked force=$force t=${System.currentTimeMillis()}"
        try {
            val unchanged = mine != null && mine.displayName == display && (avatar.isBlank() || mine.avatarUrl == avatar)
            if (verified && !proof && unchanged && mine != null) return mine
            // Beta.80: cuenta ya vinculada con token y sin cambios: el id de
            // Spotify verificado ya prueba de quién es; activar directo sin
            // el viaje de register-spotify en cada arranque en frío. Si el
            // token murió, el feed da 401 y se fuerza el registro completo.
            if (!force && !proof && unchanged && mine != null && hasToken && linked == true) {
                StoriesStore.activate(hash, epoch)
                return mine
            }
            val hint = name.lowercase()
                .replace(Regex("[áàä]"), "a").replace(Regex("[éèë]"), "e").replace(Regex("[íìï]"), "i")
                .replace(Regex("[óòö]"), "o").replace(Regex("[úùü]"), "u").replace("ñ", "n")
                .replace(Regex("[^a-z0-9]+"), ".").trim('.')
            val body = JSONObject().put("spotifyHash", hash).put("displayName", display)
                .put("avatarUrl", avatar).put("usernameHint", hint)
            checkSession()
            // Validate a restored device credential against this exact Spotify hash first.
            // Linked=false is never trusted locally. A server-confirmed binding repairs a stale flag.
            if (hasToken && !force) {
                try {
                    val json = call(context, "POST", "/v1/register-spotify",
                        body.put("checkOnly", unchanged || proof), tokenOverride = device)
                    checkSession()
                    val user = parseUser(json.getJSONObject("user"))
                    if (user.id.isBlank()) throw error(context, "response_user")
                    StoriesStore.saveAccount(context, hash, user, null, linked = true)
                    StoriesStore.activate(hash, epoch)
                    return user
                } catch (e: ApiError) {
                    checkSession()
                    if (e.status == 401 && e.code == "proof_required") {
                        StoriesStore.reject(context, hash, device)
                        proof = true
                    } else if (mine != null && StorySession.fallback(verified, proof, e.status) &&
                        StoriesStore.currentHash(context) == hash) return mine
                    else throw e
                }
            }
            checkSession()
            val session = spotifyAccessToken(context, epoch)
            lengths = "cidLen=${session.cid.length} verLen=${session.version.length} prepared=true"
            checkSession()
            body.remove("checkOnly")
            body.put("spotifyAccessToken", session.access)
            if (session.cid.isNotBlank()) body.put("spotifyClientId", session.cid)
            if (session.version.isNotBlank()) body.put("spotifyAppVersion", session.version)
            // Do not present a rejected or unbound device credential for merging.
            val json = call(context, "POST", "/v1/register-spotify", body, tokenOverride = "")
            checkSession()
            val user = parseUser(json.getJSONObject("user"))
            val newToken = str(json, "token")
            if (user.id.isBlank() || newToken.isBlank()) throw error(context, "response_user")
            if (json.optBoolean("recovered") && custom.isBlank() &&
                user.displayName.isNotBlank() && user.displayName != name)
                StoriesStore.setCustomName(context, hash, user.displayName)
            StoriesStore.saveAccount(context, hash, user, newToken, linked = true)
            StoriesStore.activate(hash, epoch)
            return user
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: ApiError) { throw ApiError("${e.message}\n${diagnostic()}", e.status, e.code) }
        catch (_: org.json.JSONException) { throw error(context, "response_user", "response_user ${diagnostic()}") }
        catch (_: Exception) { throw error(context, "local_error", "local_error ${diagnostic()}") }
    }

    fun parseStory(o: JSONObject): StoryItem {
        val song = o.optJSONObject("song") ?: JSONObject()
        return StoryItem(
            id = o.optString("id"),
            author = parseUser(o.optJSONObject("author") ?: JSONObject()),
            audience = o.optString("audience"),
            songId = StorySources.trackUri(str(song, "id")),
            title = str(song, "title"),
            artist = str(song, "artist"),
            album = str(song, "album"),
            coverUrl = str(song, "coverUrl"),
            durationMs = song.optLong("durationMs"),
            cardStyle = o.optString("cardStyle", "cristal"),
            lyric = str(o, "lyric"),
            createdAt = o.optLong("createdAt"),
            mine = o.optBoolean("mine"),
            seen = o.optBoolean("seen"),
            snippetStartMs = o.optLong("snippetStartMs"),
            snippetDurationMs = o.optLong("snippetDurationMs", 15_000L).coerceIn(3_000L, 60_000L),
            showLyric = o.optBoolean("showLyric", true),
            showVideo = o.optBoolean("showVideo", false),
            showTranslated = o.optBoolean("showTranslated", false),
            viewCount = o.optInt("viewCount"),
            hasAudio = o.optBoolean("hasAudio", false),
            audioBitrate = if (o.isNull("audioBitrate")) 0 else o.optInt("audioBitrate"),
        )
    }

    suspend fun feed(context: Context): List<StoryItem> {
        val out = mutableListOf<StoryItem>()
        var cursor: String? = null
        repeat(10) {
            val path = "/v1/feed?scope=home&limit=100" +
                (cursor?.let { "&cursor=" + java.net.URLEncoder.encode(it, "UTF-8") } ?: "")
            val json = call(context, "GET", path)
            val arr = json.optJSONArray("stories") ?: JSONArray()
            out += (0 until arr.length()).map { parseStory(arr.getJSONObject(it)) }
            cursor = if (json.isNull("nextCursor")) null else json.optString("nextCursor").ifBlank { null }
            if (cursor == null) return out
        }
        return out
    }

    /** Letra sincronizada real pa animarla con el fragmento (nunca tiesa).
     *  [totalMs] es la duración REAL de la pista (la resuelta, no la que traiga
     *  el destino, que puede venir en 0): sin ella el matching elige otra
     *  grabación y la letra va desfasada. Solo líneas con tiempos (synced):
     *  una letra plana no se anima como si estuviera sincronizada. */
    suspend fun syncedLyrics(story: StoryItem): List<com.music.spotui.data.entity.LyricLine> =
        syncedLyrics(story.songId, story.title, story.artist, story.album, story.durationMs, story.coverUrl)

    suspend fun syncedLyrics(uri: String, title: String, artist: String, album: String,
                             totalMs: Long, coverUrl: String): List<com.music.spotui.data.entity.LyricLine> {
        // El mismo Track que arma el reproductor: id pelón (no el uri tal
        // cual, que en forma de enlace fallaba la caché y pedía otra
        // grabación) y duración real. Sin duración no se busca por
        // título/artista: ese matching elige otra versión y la letra va
        // desfasada; solo vale lo que el reproductor ya tenga guardado.
        val track = com.music.spotui.data.api.LyricsApi.Track(
            StorySources.trackIdOf(uri), title, artist, album, totalMs, coverUrl)
        val found = runCatching {
            com.music.spotui.data.api.LyricsApi.cached(track)?.takeIf { it.synced }
                ?: if (totalMs <= 0L) null else kotlinx.coroutines.withTimeoutOrNull(12_000) {
                    // Como el reproductor: tras buscar, manda lo asentado en
                    // caché, no la primera respuesta parcial que llegó.
                    com.music.spotui.data.api.LyricsApi.fetch(track)
                    com.music.spotui.data.api.LyricsApi.cached(track)
                }
        }.getOrNull()
        if (found == null || !found.synced) return emptyList()
        return reliableLines(found, totalMs)
    }

    /**
     * Líneas con tiempos confiables pa animar, o nada: una letra de otra
     * grabación (tiempos que pasan la duración, acaban a la mitad o no
     * avanzan) se trata como sin letra sincronizada — sin estilo Letra ni
     * switch — antes que mostrarla desincronizada (beta.43).
     */
    fun reliableLines(lyrics: com.music.spotui.data.entity.Lyrics,
                      totalMs: Long): List<com.music.spotui.data.entity.LyricLine> {
        if (!lyrics.synced) return emptyList()
        val lines = lyrics.lines
            .filter { it.text.isNotBlank() && it.timeMs >= 0 }
            .sortedBy { it.timeMs }
            .distinctBy { it.timeMs to it.text }
        if (lines.size < 3) return emptyList()
        val last = lines.last().timeMs
        if (totalMs > 0L) {
            if (last > totalMs + 15_000L) return emptyList()
            if (last < totalMs / 2) return emptyList()
            if (lines.first().timeMs > totalMs / 2) return emptyList()
        }
        // Los tiempos tienen que avanzar de verdad, no venir todos pegados.
        if (last - lines.first().timeMs < 10_000L) return emptyList()
        // Laboratorio (Sonet Pruebas): el ajuste fino de tiempo también mueve
        // la letra de la historia, con sus palabras.
        val offset = com.music.spotui.data.preferences.LyricsTimingOffsetPref.applied()
        if (offset == 0L) return lines
        return lines.map { l -> l.copy(
            timeMs = (l.timeMs + offset).coerceAtLeast(0),
            words = l.words?.map { w -> w.copy(
                startMs = (w.startMs + offset).coerceAtLeast(0),
                endMs = if (w.endMs > 0) (w.endMs + offset).coerceAtLeast(0) else w.endMs) },
            backgroundWords = l.backgroundWords?.map { w -> w.copy(
                startMs = (w.startMs + offset).coerceAtLeast(0),
                endMs = if (w.endMs > 0) (w.endMs + offset).coerceAtLeast(0) else w.endMs) },
        ) }
    }
}

/**
 * Avisos de historias dentro de la app con el material del tema activo
 * (liquid glass si ese tema está puesto; la superficie del tema en los
 * demás), en vez del toast genérico del sistema (beta.40). Entra desde
 * arriba como notificación, se va solo y no tapa el reproductor.
 */
object StoryNotice {
    var text by mutableStateOf("")
        private set
    var isError by mutableStateOf(false)
        private set
    var showKey by mutableIntStateOf(0)
        private set
    fun show(message: String, error: Boolean = false) {
        if (message.isBlank()) return
        text = message; isError = error; showKey++
    }
    fun clear(key: Int) { if (key == showKey) text = "" }
}

private fun toast(context: Context, text: String) = StoryNotice.show(text)

@Composable
fun StoryNoticeHost() {
    val key = StoryNotice.showKey
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(key) {
        if (key == 0) return@LaunchedEffect
        visible = true
        kotlinx.coroutines.delay(3_200)
        visible = false
        kotlinx.coroutines.delay(350)
        StoryNotice.clear(key)
    }
    Box(
        Modifier.fillMaxSize().statusBarsPadding()
            .padding(top = 10.dp, start = 16.dp, end = 16.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedVisibility(
            visible = visible && StoryNotice.text.isNotBlank(),
            enter = slideInVertically { -it } + fadeIn(tween(260)),
            exit = slideOutVertically { -it } + fadeOut(tween(220)),
        ) {
            val shape = RoundedCornerShape(50)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.widthIn(max = 420.dp)
                    .clip(shape).background(storyButtonSurface())
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                // Sin puntito de color (beta.60): texto limpio sobre la
                // superficie opaca del tema; el error va en rojo.
                Text(StoryNotice.text,
                    color = if (StoryNotice.isError) Color(0xFFFF6B6B) else AppText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Opciones de la historia (tres puntos) como hoja del tema activo
 * (beta.60): fondo opaco AMOLED/tema, filas con icono, nada del
 * dropdown de Android viejo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoryOptionsSheet(
    mine: Boolean, canSave: Boolean, onDismiss: () -> Unit,
    onSave: () -> Unit, onDelete: () -> Unit,
    onReport: () -> Unit, onBlock: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = storyPageColor()) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 4.dp)) {
            if (mine) {
                StoryMenuRow(Icons.Outlined.Download,
                    stringResource(R.string.stories_download_video),
                    enabled = canSave, onClick = onSave)
                StoryMenuRow(Icons.Outlined.Delete,
                    stringResource(R.string.stories_delete),
                    tint = Color(0xFFFF6B6B), onClick = onDelete)
            } else {
                StoryMenuRow(Icons.Outlined.Flag,
                    stringResource(R.string.stories_report), onClick = onReport)
                StoryMenuRow(Icons.Outlined.Block,
                    stringResource(R.string.stories_block),
                    tint = Color(0xFFFF6B6B), onClick = onBlock)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun StoryMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector, label: String,
    enabled: Boolean = true, tint: Color = AppText, onClick: () -> Unit,
) {
    val alpha = if (enabled) 1f else 0.4f
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(56.dp)
            .clip(RoundedCornerShape(14.dp))
            .then(if (enabled) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 12.dp),
    ) {
        Icon(icon, null, tint = tint.copy(alpha = alpha),
            modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Text(label, color = tint.copy(alpha = alpha), fontSize = 16.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Pérdida de foco de ventana = primer aviso de salida (antes que ON_PAUSE):
 * pausa síncrona ahí, sin resto audible al minimizar (beta.40). Abrir
 * vistas/menús dentro de la misma ventana no pierde foco; un diálogo
 * interno sí, pero ahí la historia ya está pausada y al cerrarlo el foco
 * vuelve y reanuda solo si no había pausa manual.
 */
@Composable
private fun WindowFocusPause(onLoss: () -> Unit, onGain: () -> Unit) {
    val view = androidx.compose.ui.platform.LocalView.current
    val lossNow = androidx.compose.runtime.rememberUpdatedState(onLoss)
    val gainNow = androidx.compose.runtime.rememberUpdatedState(onGain)
    DisposableEffect(view) {
        val observer = view.viewTreeObserver
        val listener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus) gainNow.value() else lossNow.value()
        }
        observer.addOnWindowFocusChangeListener(listener)
        if (view.hasWindowFocus()) gainNow.value() else lossNow.value()
        onDispose {
            val tree = if (observer.isAlive) observer else view.viewTreeObserver
            if (tree.isAlive) tree.removeOnWindowFocusChangeListener(listener)
        }
    }
}

/** A navigation entry can stay STARTED under a sheet even while its Activity is resumed. */
@Composable
private fun storyHostLifecycle(): Lifecycle {
    val context = LocalContext.current
    val fallback = LocalLifecycleOwner.current.lifecycle
    return remember(context, fallback) {
        var host: Context = context
        while (host is android.content.ContextWrapper && host !is android.app.Activity) {
            val base = host.baseContext
            if (base === host) break
            host = base
        }
        (host as? androidx.lifecycle.LifecycleOwner)?.lifecycle ?: fallback
    }
}

/**
 * Video de portada: el mismo que el reproductor detecta pa la canción
 * ([StoryCoverVideos]: Canvas de Spotify en bucle o clip oficial
 * sincronizado, lo que el reproductor tenga). Silenciado en su propio
 * reproductor — nunca el compartido del reproductor principal —; el clip
 * va sincronizado con la posición en el fragmento con su mapa de
 * tiempos y el Canvas en bucle; pausa al minimizar/cerrar; si el stream
 * falla, se re-resuelve una vez y si no, queda la portada normal.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun StoryCoverVideoView(
    video: StoryCoverVideo,
    songPositionMs: Long,
    playing: Boolean,
    modifier: Modifier = Modifier,
    onFrameShown: () -> Unit = {},
    onFailed: () -> Unit = {},
) {
    val context = LocalContext.current
    val videoKey = when (video) {
        is StoryCoverVideo.Canvas -> "canvas:" + video.url
        is StoryCoverVideo.Clip -> "clip:" + video.ready.videoUrl
    }
    var failed by remember(videoKey) { mutableStateOf(false) }
    var streamRetries by remember(videoKey) { mutableIntStateOf(0) }
    var canvasUrl by remember(videoKey) {
        mutableStateOf((video as? StoryCoverVideo.Canvas)?.url)
    }
    var frameShown by remember(videoKey) { mutableStateOf(false) }
    val requested by androidx.compose.runtime.rememberUpdatedState(playing)
    val exo = remember(videoKey) {
        androidx.media3.exoplayer.ExoPlayer.Builder(context.applicationContext)
            // Sin foco de audio y sin pista de audio (beta.45): el video
            // de portada jamás roba, atenúa ni pausa el audio de la
            // historia ni el principal; es solo imagen en movimiento.
            .setAudioAttributes(
                androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                    .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                false,
            )
            .setLoadControl(androidx.media3.exoplayer.DefaultLoadControl.Builder()
                .setBufferDurationsMs(1_000, 4_000, 250, 500).build())
            .build().apply {
                volume = 0f
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_AUDIO, true)
                    .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, true)
                    .build()
                repeatMode = if (video is StoryCoverVideo.Canvas)
                    androidx.media3.common.Player.REPEAT_MODE_ALL
                else androidx.media3.common.Player.REPEAT_MODE_OFF
                addListener(object : androidx.media3.common.Player.Listener {
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        if (streamRetries < 1) streamRetries++ else failed = true
                    }
                    override fun onRenderedFirstFrame() {
                        frameShown = true
                        onFrameShown()
                        if (!requested) pause()
                    }
                })
            }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(failed) { if (failed) onFailed() }
    val positionNow by androidx.compose.runtime.rememberUpdatedState(songPositionMs)
    // Carga el stream con el mismo camino del reproductor y arranca en el
    // punto del clip que corresponde a la posición de la canción.
    LaunchedEffect(exo, videoKey, streamRetries) {
        when (video) {
            is StoryCoverVideo.Canvas -> {
                // Reintento: la dirección guardada pudo caducar; se pide
                // una fresca antes de rendirse a la portada.
                val url = if (streamRetries == 0) canvasUrl else
                    com.music.spotui.di.Graph.api.lookupCanvas(video.trackId, fresh = true).url
                        .also { canvasUrl = it }
                if (url.isNullOrBlank()) { failed = true; return@LaunchedEffect }
                failed = false
                val cached = androidx.media3.datasource.cache.CacheDataSource.Factory()
                    .setCache(com.music.spotui.di.SongPlayer.mediaCache(context.applicationContext))
                    .setUpstreamDataSourceFactory(
                        androidx.media3.datasource.DefaultHttpDataSource.Factory())
                exo.setMediaSource(
                    androidx.media3.exoplayer.source.DefaultMediaSourceFactory(cached)
                        .createMediaSource(androidx.media3.common.MediaItem.fromUri(url)))
                exo.prepare()
            }
            is StoryCoverVideo.Clip -> {
                val source = com.music.spotui.video.MusicVideoController
                    .storyStream(video.ready.videoUrl, fresh = streamRetries > 0)
                if (source == null) { failed = true; return@LaunchedEffect }
                failed = false
                exo.setMediaSource(source)
                exo.prepare()
                exo.seekTo(video.ready.map.toVideo(positionNow.coerceAtLeast(0L)))
            }
        }
        // Arranca aunque la preview esté en pausa pa pintar el primer
        // fotograma al instante; al pintarlo se pausa si no se pidió play.
        exo.playWhenReady = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    }
    LaunchedEffect(exo, playing, lifecycle, frameShown) {
        exo.playWhenReady = (playing || !frameShown) &&
            lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    }
    // Sincronía con el fragmento: deriva grande (mover el selector, volver
    // de minimizar, loop de la preview) se corrige con un seek; la chica se
    // deja correr pa no congelar la imagen a cada tick.
    LaunchedEffect(exo, songPositionMs) {
        // Solo el clip oficial se sincroniza; el Canvas corre en bucle.
        val clip = (video as? StoryCoverVideo.Clip)?.ready ?: return@LaunchedEffect
        if (exo.playbackState == androidx.media3.common.Player.STATE_READY) {
            val target = clip.map.toVideo(songPositionMs.coerceAtLeast(0L))
            if (kotlin.math.abs(exo.currentPosition - target) > 2_500L) exo.seekTo(target)
        }
    }
    DisposableEffect(exo, lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            exo.playWhenReady = requested &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            exo.release()
        }
    }
    WindowFocusPause(
        onLoss = { exo.pause() },
        onGain = {
            if (requested && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) exo.play()
        },
    )
    if (!failed) {
        // Superficie NUEVA por video (beta.48): reutilizar la misma
        // PlayerView entre historias dejaba el último fotograma de la
        // anterior (keep_content_on_player_reset) mezclado con la tarjeta
        // nueva unos milisegundos. Y invisible hasta su primer fotograma:
        // mientras tanto se ve la tarjeta completa de ESTA historia, sin
        // parpadeos ni fotogramas ajenos. Sin toques: la navegación del
        // visor va encima y el video jamás se queda con el tap.
        key(videoKey) {
            androidx.compose.ui.viewinterop.AndroidView(
                modifier = modifier.alpha(if (frameShown) 1f else 0f),
                update = { if (it.player !== exo) it.player = exo; it.isClickable = false; it.isFocusable = false },
                factory = { ctx ->
                    (android.view.LayoutInflater.from(ctx)
                        .inflate(R.layout.canvas_player_view, null)
                        as androidx.media3.ui.PlayerView).apply {
                        setArtworkDisplayMode(
                            androidx.media3.ui.PlayerView.ARTWORK_DISPLAY_MODE_OFF)
                        setDefaultArtwork(null)
                        isClickable = false
                        isFocusable = false
                        player = exo
                    }
                },
            )
        }
    }
}

/** Video sobre el rect de portada de la tarjeta (fracciones de ShareCard),
 *  en el punto del clip que va con la posición de la canción. */
/**
 * Cubierta oscura sobre el rect de portada mientras el video pinta su
 * primer fotograma (beta.53): la tarjeta trae la portada estática
 * horneada y, aunque la vecina venga pre-pintada, la textura tarda un
 * fotograma en presentarse al volverse visible (alpha/z-order), y ese
 * fotograma era la portada estática que Brian veía. Con la cubierta
 * DEBAJO del video, cualquier hueco muestra fondo oscuro — nunca la
 * portada — y en cuanto el video pinta, lo tapa por completo.
 */
@Composable
private fun StoryVideoPlaceholder(
    styleKey: String, title: String, artist: String, durationMs: Long,
) {
    val rect = remember(styleKey, title, artist, durationMs) {
        ShareCard.coverRect(ShareCardStyle.fromKey(styleKey), title, artist, durationMs)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth; val h = maxHeight
        Box(Modifier
            .offset(x = w * rect[0], y = h * rect[1])
            .width(w * rect[2]).height(h * rect[3])
            .clip(RoundedCornerShape(w * rect[4]))
            .background(Color(0xFF101010)))
    }
}

@Composable
private fun StoryCardVideoOverlay(
    video: StoryCoverVideo,
    styleKey: String, title: String, artist: String,
    durationMs: Long, songPositionMs: Long, playing: Boolean,
) {
    val rect = remember(styleKey, title, artist, durationMs) {
        ShareCard.coverRect(ShareCardStyle.fromKey(styleKey), title, artist, durationMs)
    }
    // Si el stream muere del todo, la cubierta se retira y queda la
    // portada normal; si pinta, la cubierta queda tapada por el video.
    var failed by remember(video) { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth; val h = maxHeight
        if (!failed) StoryVideoPlaceholder(styleKey, title, artist, durationMs)
        StoryCoverVideoView(
            video = video,
            songPositionMs = songPositionMs,
            playing = playing,
            onFrameShown = { failed = false },
            onFailed = { failed = true },
            modifier = Modifier
                .offset(x = w * rect[0], y = h * rect[1])
                .width(w * rect[2]).height(h * rect[3])
                .clip(RoundedCornerShape(w * rect[4])),
        )
    }
}


/** En Portada el video ocupa toda la tarjeta y tapaba título/artista
 *  horneados en el bitmap (beta.47): se redibujan encima del video. */
@Composable
private fun StoryCardTitleOverlay(title: String, artist: String) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Misma geometría que el bitmap 1080×1920 (título 76, artista 52,
        // hueco 20, base a 266 del fondo): con y sin video queda en el
        // mismo pixel, sin saltar ni duplicarse (beta.50).
        val u = maxWidth.value / 1080f
        Column(
            Modifier.align(Alignment.BottomStart)
                .padding(start = maxWidth * (90f / 1080f), end = maxWidth * (90f / 1080f),
                    bottom = maxHeight * (266f / 1920f))
        ) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold,
                fontSize = (76f * u).sp, lineHeight = (90f * u).sp, maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = androidx.compose.ui.text.TextStyle(
                    shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.8f),
                        androidx.compose.ui.geometry.Offset(0f, 2f), 8f)))
            Spacer(Modifier.height((20f * u).dp))
            Text(artist, color = Color.White.copy(alpha = 0.86f),
                fontSize = (52f * u).sp, lineHeight = (62f * u).sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = androidx.compose.ui.text.TextStyle(
                    shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.8f),
                        androidx.compose.ui.geometry.Offset(0f, 2f), 8f)))
        }
    }
}

/**
 * Barra de progreso de la canción EN VIVO sobre la tarjeta (beta.41): la
 * horneada en el bitmap quedaba quieta en la posición inicial. Va en el
 * mismo rect que dibujaba ShareCard (progressRect), avanza interpolando
 * entre ticks del reloj real del audio y se congela exacta al pausar.
 */
@Composable
private fun StoryCardProgressOverlay(
    styleKey: String, title: String, artist: String,
    durationMs: Long, positionMs: Long,
) {
    if (durationMs <= 0) return
    val rect = remember(styleKey, title, artist, durationMs) {
        ShareCard.progressRect(ShareCardStyle.fromKey(styleKey), title, artist, durationMs)
    }
    val fraction = (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    val animated = remember(styleKey, title) { Animatable(fraction) }
    LaunchedEffect(fraction) {
        if (kotlin.math.abs(fraction - animated.value) > 0.05f) animated.snapTo(fraction)
        else animated.animateTo(fraction, tween(120, easing = LinearEasing))
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth; val h = maxHeight
        val barHeight = maxOf(h * (10f / 1920f), 3.dp)
        Canvas(
            Modifier.offset(x = w * rect[0], y = h * rect[1])
                .width(w * rect[2]).height(barHeight)
        ) {
            val radius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
            drawRoundRect(Color.White.copy(alpha = 0.35f), size = size, cornerRadius = radius)
            val shown = animated.value
            if (shown > 0f) drawRoundRect(
                storyAccentColor(),
                size = androidx.compose.ui.geometry.Size(
                    maxOf(size.width * shown, size.height), size.height),
                cornerRadius = radius,
            )
        }
        val totalSec = durationMs / 1000
        val atSec = (positionMs / 1000).coerceIn(0L, totalSec)
        Text(
            "%d:%02d  ·  %d:%02d".format(atSec / 60, atSec % 60, totalSec / 60, totalSec % 60),
            color = Color.White.copy(alpha = 0.75f),
            fontSize = (w.value * 36f / 1080f).coerceIn(10f, 16f).sp,
            modifier = Modifier.offset(
                x = w * rect[0],
                y = h * rect[1] + barHeight + h * (28f / 1920f),
            ),
        )
    }
}

/** Hora relativa estilo IG: ahora / 5 min / 16 h / ayer / 2 d. */
@Composable
fun storyRelativeTime(createdAt: Long): String {
    val diff = (System.currentTimeMillis() - createdAt).coerceAtLeast(0L)
    val min = diff / 60_000
    val hours = diff / 3_600_000
    val days = diff / 86_400_000
    return when {
        min < 1 -> stringResource(R.string.stories_time_now)
        min < 60 -> stringResource(R.string.stories_time_minutes, min.toInt())
        hours < 24 -> stringResource(R.string.stories_time_hours, hours.toInt())
        days == 1L -> stringResource(R.string.stories_time_yesterday)
        else -> stringResource(R.string.stories_time_days, days.toInt())
    }
}



/**
 * Fin estimado de un verso (beta.58, más generoso en beta.59): si la
 * fuente trae tiempos por palabra, el fin real de la última; si no, una
 * estimación por el largo del texto. En beta.58 la estimación quedaba
 * corta en versos cantados lento/estirados y la letra se iba antes de
 * que terminara el verso: mejor que se quede un poco más. Sirve pa
 * detectar las pausas sin letra.
 */
internal fun storyLineEndMs(line: com.music.spotui.data.entity.LyricLine): Long {
    val wordEnd = line.words?.maxOfOrNull {
        if (it.endMs > it.startMs) it.endMs else it.startMs + 400L
    }
    if (wordEnd != null) return maxOf(wordEnd, line.timeMs + 800L)
    return line.timeMs + (1_200L + line.text.length * 110L).coerceIn(2_500L, 8_000L)
}

/**
 * Pausa típica (beta.58): en los huecos sin letra la letra desaparece y
 * regresa cuando viene el siguiente verso. Devuelve el multiplicador de
 * alpha de la línea [index] en [positionMs] (posición real en la
 * canción). Hueco grande = más de 6 s entre el fin estimado del verso
 * actual y el siguiente (beta.59: solo pausas claras esconden la
 * letra); los huecos cortos no parpadean. Al salir, todo se desvanece
 * en 700 ms tras 1.2 s de gracia; al volver, solo entra el
 * verso que viene (borroso abajo, como siempre) desde 1.1 s antes, y ya
 * en su sitio se desliza a la posición actual. Antes del primer verso y
 * después del último pasa lo mismo. La zona queda vacía en su sitio:
 * nada se reacomoda. Pantalla y descarga usan esta misma función.
 */
internal fun storyLyricGapAlpha(
    lines: List<com.music.spotui.data.entity.LyricLine>,
    index: Int, positionMs: Long,
): Float {
    if (lines.isEmpty()) return 0f
    fun ramp(from: Long, duration: Long): Float =
        ((positionMs - from).toFloat() / duration).coerceIn(0f, 1f)
    val first = lines.first()
    if (positionMs < first.timeMs) {
        // Intro sin letra: escondida hasta que se acerca el primer
        // verso, y entra desvaneciéndose (sin brinco al cruzar un
        // umbral: el fundido manda siempre antes del primer verso).
        return if (index <= 1) ramp(first.timeMs - 1_100L, 800L) else 0f
    }
    val current = lines.indexOfLast { it.timeMs <= positionMs }
    if (current < 0) return 1f
    val end = storyLineEndMs(lines[current])
    val next = lines.getOrNull(current + 1)
        // Outro: tras el último verso la letra se va y ya no regresa.
        ?: return 1f - ramp(end + 1_200L, 700L)
    if (next.timeMs - end <= 6_000L) return 1f
    val fadeOutStart = end + 1_200L
    return when {
        positionMs < fadeOutStart -> 1f
        positionMs < fadeOutStart + 700L -> 1f - ramp(fadeOutStart, 700L)
        positionMs < next.timeMs - 1_100L -> 0f
        // Regreso: entra solo el verso que viene; el anterior no reaparece.
        index == current + 1 -> ramp(next.timeMs - 1_100L, 800L)
        else -> 0f
    }
}

/**
 * Letra de historia (beta.55): fuente por defecto del reproductor normal
 * (Inter en inmersivo, Manrope en clásico), sin selector. Animación fija:
 * verso actual nítido arriba y el siguiente abajo borroso/atenuado; al
 * avanzar, el siguiente se DESLIZA de abajo hacia arriba hasta la posición
 * actual y se le quita lo borroso, mientras el actual desaparece
 * deslizándose hacia arriba. Nada cambia al instante. La traducción va
 * abajito de su verso y se desliza con él. [positionMs] es la posición
 * real en la canción.
 */
@Composable
fun AnimatedStoryLyrics(lines: List<com.music.spotui.data.entity.LyricLine>, positionMs: Long,
                        modifier: Modifier = Modifier, fontScale: Float = 1f,
                        translations: List<String?> = emptyList()) {
    if (lines.isEmpty()) return
    val at = positionMs + 150L
    val current = lines.indexOfLast { it.timeMs <= at }
    // Índice animado: se desliza de un verso al siguiente en 500 ms. Saltos
    // (mover el fragmento, regresar) se aplican al instante, sin barrido.
    val animated = remember(lines) { Animatable(maxOf(current, 0).toFloat()) }
    LaunchedEffect(current) {
        val target = maxOf(current, 0).toFloat()
        if (kotlin.math.abs(target - animated.value) == 1f) {
            animated.animateTo(target, tween(500,
                easing = androidx.compose.animation.core.FastOutSlowInEasing))
        } else animated.snapTo(target)
    }
    val family = if (isImmersive()) com.music.spotui.ui.look.ImmersiveDisplay
        else com.music.spotui.ui.theme.AppSans
    // Geometría FIJA (beta.56/57): cada verso vive en una ranura del
    // mismo alto y su ancla superior no se mueve según el largo del
    // texto: el deslizamiento ocurre dentro de la zona y nada se
    // reacomoda mientras avanza. La traducción va inmediatamente
    // debajo del texto real del verso (beta.57): con la zona reservada
    // de beta.56, un verso corto dejaba hueco y la traducción quedaba
    // muy abajo.
    val slotH = (128f * fontScale).dp
    // Beta.72: la ventana deja ver el verso siguiente COMPLETO (texto +
    // traducción), no solo 0.38 de su ranura: con un verso largo de dos
    // líneas se veía medio cortado por abajo. El ancla del verso actual
    // no se mueve: el alto extra crece hacia abajo desde el mismo sitio
    // (requiredHeight pa que la zona no lo recorte) y el tercer verso
    // entra desvaneciéndose solo al acercarse a su sitio.
    val nextVisible = (124f * fontScale).dp
    val anchorShift = (slotH + nextVisible - slotH * 1.38f) / 2f
    Box(modifier.requiredHeight(slotH + nextVisible).clipToBounds()) {
        val base = kotlin.math.floor(animated.value).toInt()
        for (i in (base - 1)..(base + 2)) {
            val line = lines.getOrNull(i) ?: continue
            // d: 0 = actual, 1 = siguiente abajo, -1 = el que ya salió.
            val d = i - animated.value
            if (d < -1f || d > 2f) continue
            val up = d.coerceIn(0f, 1f)
            // Pausa sin letra (beta.58): en huecos grandes todo se
            // desvanece y regresa solo el verso que viene.
            val gapAlpha = storyLyricGapAlpha(lines, i, positionMs)
            val alpha = when {
                d < 0f -> (1f + d).coerceIn(0f, 1f)
                d <= 1f -> 1f - 0.55f * d
                else -> (0.45f * ((1.25f - d) / 0.25f)).coerceIn(0f, 0.45f)
            } * gapAlpha
            if (alpha <= 0.01f) continue
            val blurDp = if (android.os.Build.VERSION.SDK_INT >= 31)
                (2.6f * up * fontScale).dp else 0.dp
            // Verso COMPLETO, sin «…» (beta.56): el tamaño baja según el
            // largo del verso y envuelve en las líneas que hagan falta
            // dentro de su zona reservada. El tamaño depende SOLO del
            // texto, nunca de la animación: si cambiara al deslizarse, el
            // verso se re-envolvería a mitad de camino y se vería
            // reacomodándose. Solo alpha y borroso animan.
            val size = (when {
                line.text.length <= 44 -> 24f
                line.text.length <= 72 -> 21f
                line.text.length <= 105 -> 18.5f
                else -> 16f
            }) * fontScale
            key(line.timeMs, line.text) {
                Column(
                    Modifier.fillMaxWidth().height(slotH)
                        .offset(y = anchorShift + slotH * d + (14f * fontScale * (1f - gapAlpha)).dp)
                        .padding(horizontal = 24.dp)
                        .alpha(alpha)
                        .then(if (blurDp > 0.1.dp) Modifier.blur(blurDp) else Modifier),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(line.text, textAlign = TextAlign.Center, fontFamily = family,
                        color = Color.White,
                        fontSize = size.sp, lineHeight = (size * 1.18f).sp,
                        fontWeight = FontWeight.ExtraBold,
                        overflow = TextOverflow.Visible)
                    // Traducción completa justo debajo del verso, con el
                    // mismo espacio chico siempre (beta.57).
                    translations.getOrNull(i)?.let { t ->
                        val tSize = (when {
                            t.length <= 50 -> 14f
                            t.length <= 85 -> 12.5f
                            else -> 11f
                        }) * fontScale
                        Spacer(Modifier.height((4f * fontScale).dp))
                        Text(t, textAlign = TextAlign.Center, fontFamily = family,
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = tSize.sp, lineHeight = (tSize * 1.2f).sp,
                            fontWeight = FontWeight.Medium,
                            overflow = TextOverflow.Visible)
                    }
                }
            }
        }
    }
}

/**
 * Letra estática de historia (sin sincronía): misma zona fija y verso
 * completo sin «…», con la traducción abajito. Editor y visor comparten
 * esta pieza pa que se vea igual en los dos.
 */
@Composable
fun StaticStoryLyrics(lyric: String, translation: String?, fontScale: Float = 1f) {
    val family = if (isImmersive()) com.music.spotui.ui.look.ImmersiveDisplay
        else com.music.spotui.ui.theme.AppSans
    val size = (when {
        lyric.length <= 44 -> 24f
        lyric.length <= 72 -> 21f
        lyric.length <= 105 -> 18.5f
        else -> 16f
    }) * fontScale
    Column(horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Text(lyric, color = Color.White, textAlign = TextAlign.Center,
            fontFamily = family, fontWeight = FontWeight.ExtraBold,
            fontSize = size.sp, lineHeight = (size * 1.18f).sp,
            overflow = TextOverflow.Visible)
        translation?.let { t ->
            val tSize = (when {
                t.length <= 50 -> 14f
                t.length <= 85 -> 12.5f
                else -> 11f
            }) * fontScale
            Spacer(Modifier.height((4f * fontScale).dp))
            Text(t, color = Color.White.copy(alpha = 0.65f),
                textAlign = TextAlign.Center, fontFamily = family,
                fontWeight = FontWeight.Medium,
                fontSize = tSize.sp, lineHeight = (tSize * 1.2f).sp,
                overflow = TextOverflow.Visible)
        }
    }
}

/** Anillo IG: línea de progreso alrededor, blanca si no vista, gris si ya vista. */
@Composable
fun StoryRing(stories: List<StoryItem>, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 3.dp.toPx()
            val inset = stroke / 2 + 1.dp.toPx()
            val arcSize = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            if (stories.isEmpty()) {
                drawArc(Color.White, -90f, 360f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            } else {
                val gap = if (stories.size > 1) 6f else 0f
                val sweep = 360f / stories.size - gap
                stories.forEachIndexed { i, st ->
                    drawArc(
                        if (st.seen) Color(0xFF8A8A8A) else storyAccentColor(),
                        -90f + i * (360f / stories.size) + gap / 2, sweep, false, topLeft, arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            }
        }
        Box(Modifier.fillMaxSize().padding(5.dp), contentAlignment = Alignment.Center) { content() }
    }
}

/** Cuenta automática con la sesión de Spotify: sin crear usuario a mano. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalGlideComposeApi::class)
@Composable
fun StoriesRegisterSheet(onDone: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var error by remember { mutableStateOf("") }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        error = ""
        runCatching { StoriesApi.ensureAccount(context, retry = attempt > 0) }
            .onSuccess { onDone() }
            .onFailure { error = it.message ?: "" }
    }
    LookSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tone(0xFF121212)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp)
            .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            val avatar = com.music.spotui.data.api.ProfileCache.imageUrl
            if (!avatar.isNullOrBlank()) {
                GlideImage(model = avatar, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(72.dp).clip(CircleShape))
                Spacer(Modifier.height(12.dp))
            }
            Text(stringResource(R.string.stories_auto_title), color = AppText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.stories_auto_hint), color = AppMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            if (error.isBlank()) CircularProgressIndicator(color = storyAccentColor())
            else {
                Text(error, color = Color(0xFFFF6B6B), fontSize = 13.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                Button(onClick = { attempt++ }, colors = ButtonDefaults.buttonColors(containerColor = storyAccentColor(), contentColor = storyOnAccent(storyAccentColor()))) {
                    Text(stringResource(R.string.stories_retry), color = storyOnAccent(storyAccentColor()), fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun StoryAvatar(user: StoryUser, size: androidx.compose.ui.unit.Dp = 40.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(tone(0xFF2A2A2A)), contentAlignment = Alignment.Center) {
        if (user.avatarUrl.isNotBlank()) GlideImage(model = user.avatarUrl, contentDescription = null,
            contentScale = ContentScale.Crop, transition = CrossFade, modifier = Modifier.fillMaxSize().clip(CircleShape))
        else Text(user.label.take(1).uppercase(), color = AppText, fontWeight = FontWeight.Bold)
    }
}

/** Editar nombre visible + @ de Stories (solo Sonet, no toca Spotify). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoriesNameSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var me by remember { mutableStateOf<StoryUser?>(StoriesStore.user(context)) }
    var name by remember { mutableStateOf(me?.displayName ?: "") }
    var username by remember { mutableStateOf(me?.username ?: "") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val editEpoch = remember { ProfileCache.epoch }
    if (editEpoch != ProfileCache.epoch) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val saved = stringResource(R.string.stories_name_saved)
    LaunchedEffect(Unit) {
        runCatching<Unit> { val u = StoriesApi.ensureAccount(context); me = u
            if (name.isBlank()) name = u.displayName
            if (username.isBlank()) username = u.username }
            .onFailure { error = it.message ?: "" }
    }
    LookSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tone(0xFF121212)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.stories_edit_name), color = AppText,
                fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.stories_edit_name_hint), color = AppMuted, fontSize = 13.sp)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(name, { name = it.take(40) },
                label = { Text(stringResource(R.string.stories_display_name)) },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(username, { username = it.lowercase().filter { c -> c.isLetterOrDigit() || c in "._" } },
                label = { Text(stringResource(R.string.stories_username)) },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            if (error.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(error, color = Color(0xFFFF6B6B), fontSize = 13.sp)
            }
            Spacer(Modifier.height(18.dp))
            Button(onClick = {
                busy = true; error = ""
                scope.launch {
                    runCatching<StoryUser> {
                        val json = StoriesApi.call(context, "PATCH", "/v1/me",
                            JSONObject().put("displayName", name.trim()).put("username", username.trim()))
                        val user = StoriesApi.parseUser(json.getJSONObject("user"))
                        val hash = StoriesStore.currentHash(context)?.takeIf { editEpoch == ProfileCache.epoch }
                            ?: throw StoriesApi.ApiError(context.getString(R.string.stories_identity_error))
                        StoriesStore.setCustomName(context, hash, user.displayName)
                        StoriesStore.saveAccount(context, hash, user, null)
                        StoriesCache.invalidate()
                        user
                    }.onSuccess { toast(context, saved); onDismiss() }
                        .onFailure { error = it.message ?: "" }
                    busy = false
                }
            }, enabled = me != null && !busy && name.isNotBlank() && username.length >= 3,
                colors = ButtonDefaults.buttonColors(containerColor = storyAccentColor(), contentColor = storyOnAccent(storyAccentColor())),
                modifier = Modifier.fillMaxWidth().height(50.dp)) {
                if (busy) CircularProgressIndicator(color = storyOnAccent(storyAccentColor()), modifier = Modifier.size(20.dp))
                else Text(stringResource(R.string.stories_save), color = storyOnAccent(storyAccentColor()), fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

data class StorySearchResult(val user: StoryUser, val relation: String, val hasStories: Boolean)

suspend fun searchStoryUsers(context: Context, q: String): List<StorySearchResult> {
    val json = StoriesApi.call(context, "GET",
        "/v1/users/search?q=" + java.net.URLEncoder.encode(q.trim().removePrefix("@"), "UTF-8"))
    val arr = json.optJSONArray("users") ?: JSONArray()
    return (0 until arr.length()).map {
        val o = arr.getJSONObject(it)
        StorySearchResult(StoriesApi.parseUser(o.getJSONObject("user")),
            o.optString("relation", "none"), o.optBoolean("hasStories"))
    }
}

/** Perfil estilo IG: foto, nombre, @, amigos, agregar y sus historias activas
 *  (aquí sí salen las públicas; en Inicio no). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalGlideComposeApi::class)
@Composable
fun StoriesProfileSheet(username: String, onDismiss: () -> Unit, onChanged: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var user by remember(username) { mutableStateOf<StoryUser?>(null) }
    var relation by remember(username) { mutableStateOf("none") }
    var friendCount by remember(username) { mutableIntStateOf(0) }
    var stories by remember(username) { mutableStateOf<List<StoryItem>>(emptyList()) }
    var error by remember(username) { mutableStateOf("") }
    var tappedAt by remember(username) { mutableStateOf(0L) }
    var viewing by remember(username) { mutableStateOf(false) }
    var reload by remember(username) { mutableIntStateOf(0) }
    var acting by remember(username) { mutableStateOf(false) }
    LaunchedEffect(username, reload) {
        runCatching {
            StoriesApi.ensureAccount(context)
            val json = StoriesApi.call(context, "GET", "/v1/users/by-username/$username/profile")
            user = StoriesApi.parseUser(json.getJSONObject("user"))
            relation = json.optString("relation", "none")
            friendCount = json.optInt("friendCount")
            val arr = json.optJSONArray("stories") ?: JSONArray()
            stories = (0 until arr.length()).map { StoriesApi.parseStory(arr.getJSONObject(it)) }
        }.onFailure { error = it.message ?: "" }
    }
    if (viewing && stories.isNotEmpty()) {
        StoriesViewer(listOf(stories), 0, openedAt = tappedAt, onClose = { viewing = false; reload++ })
    }
    LookSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tone(0xFF121212)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp)
            .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally) {
            val u = user
            if (u == null) {
                if (error.isBlank()) CircularProgressIndicator(color = storyAccentColor())
                else Text(error, color = Color(0xFFFF6B6B), fontSize = 13.sp)
            } else {
                StoryRing(stories, Modifier.size(96.dp).clickable(enabled = stories.isNotEmpty()) {
                    tappedAt = android.os.SystemClock.elapsedRealtime()
                    viewing = true
                }) {
                    if (u.avatarUrl.isNotBlank()) GlideImage(model = u.avatarUrl, contentDescription = null,
                        contentScale = ContentScale.Crop, transition = CrossFade,
                        modifier = Modifier.fillMaxSize().clip(CircleShape))
                    else Box(Modifier.fillMaxSize().clip(CircleShape).background(tone(0xFF2A2A2A)),
                        contentAlignment = Alignment.Center) {
                        Text(u.label.take(1).uppercase(), color = AppText, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(u.label, color = AppText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(u.handle, color = AppMuted, fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.stories_friend_count, friendCount), color = AppMuted, fontSize = 13.sp)
                if (stories.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.stories_active) + " · " + storyRelativeTime(stories.last().createdAt),
                        color = AppMuted, fontSize = 12.sp)
                } else {
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.stories_no_active), color = AppMuted, fontSize = 12.sp)
                }
                Spacer(Modifier.height(16.dp))
                when (relation) {
                    "me" -> {}
                    "friend" -> Button(onClick = {}, enabled = false,
                        colors = ButtonDefaults.buttonColors(containerColor = tone(0xFF2A2A2A),
                            disabledContainerColor = tone(0xFF2A2A2A), disabledContentColor = AppText),
                        modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text(stringResource(R.string.stories_is_friend), fontWeight = FontWeight.Bold)
                    }
                    "outgoing" -> Column(Modifier.fillMaxWidth()) {
                        Button(onClick = {}, enabled = false,
                            colors = ButtonDefaults.buttonColors(containerColor = tone(0xFF2A2A2A),
                                disabledContainerColor = tone(0xFF2A2A2A), disabledContentColor = AppText),
                            modifier = Modifier.fillMaxWidth().height(48.dp)) {
                            Text(stringResource(R.string.stories_request_sent), fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = {
                            if (acting) return@TextButton; acting = true
                            scope.launch { runCatching {
                                StoriesApi.call(context, "DELETE", "/v1/friends/${u.id}")
                                relation = "none"; onChanged()
                            }.onFailure { error = it.message ?: "" }; acting = false }
                        }, enabled = !acting, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                            Text(stringResource(R.string.stories_cancel), color = AppMuted)
                        }
                    }
                    "incoming" -> Button(onClick = {
                        scope.launch { runCatching {
                            StoriesApi.call(context, "POST", "/v1/friends/${u.id}/accept"); StoriesCache.invalidateFeed(); reload++; onChanged()
                        } }
                    }, colors = ButtonDefaults.buttonColors(containerColor = storyAccentColor(), contentColor = storyOnAccent(storyAccentColor())),
                        modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text(stringResource(R.string.stories_accept), color = storyOnAccent(storyAccentColor()), fontWeight = FontWeight.Bold)
                    }
                    else -> Button(onClick = {
                        if (acting) return@Button; acting = true
                        // Al instante pasa a «Solicitud enviada»: no se puede apretar de nuevo.
                        relation = "outgoing"
                        scope.launch { runCatching {
                            StoriesApi.call(context, "POST", "/v1/friends/request",
                                JSONObject().put("userId", u.id)); onChanged()
                        }.onFailure { relation = "none"; error = it.message ?: "" }; acting = false }
                    }, enabled = !acting, colors = ButtonDefaults.buttonColors(containerColor = storyAccentColor(), contentColor = storyOnAccent(storyAccentColor())),
                        modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text(stringResource(R.string.stories_add_friend), color = storyOnAccent(storyAccentColor()), fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

/** Amigos: solo por @usuario (sin código), solicitudes, bloqueados, perfiles. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoriesFriendsSheet(onDismiss: () -> Unit) {
    LookSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tone(0xFF121212)) {
        StoriesFriendsContent(showTitle = true)
    }
}

/** Página de amigos (beta.65): desde el perfil, tipo Actividad de amigos. */
@Composable
fun StoriesFriendsPage(onBack: () -> Unit) {
    // Mismo fondo que perfil/Inicio (beta.68): SIN forzar opaco. Y la causa
    // de fondo (beta.69): perfil/Inicio registran su lista como fuente del
    // cristal con immersiveHazeSource(); esta página no lo hacía, así que
    // al salir del perfil la grabación quedaba desprendida y el cristal
    // (mini-reproductor, barra, regreso) caía al relleno GlassFill gris
    // azulado. El contenido se registra igual que la lista del perfil, a
    // pantalla completa bajo las barras; el encabezado queda fuera de la
    // grabación pa que su botón de cristal refracte la página y no a sí mismo.
    Column(
        Modifier.fillMaxSize()
            .background(if (isImmersive()) com.music.spotui.ui.immersive.Immersive.Page else AppBackground)
            .statusBarsPadding()
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            // Regreso con el tema puesto (beta.66): cristal liquid en
            // inmersivo, círculo de superficie en clásico. Nada de flecha plana.
            val backSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Box(
                Modifier.padding(start = 8.dp).size(44.dp)
                    .then(if (isImmersive())
                        Modifier.immersiveGlassSurface(CircleShape, interactionSource = backSource)
                    else Modifier.clip(CircleShape).background(storyButtonSurface()))
                    .clickable(interactionSource = backSource, indication = null, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, tint = AppText,
                    modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.stories_friends_title), color = AppText,
                fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.weight(1f).fillMaxWidth().immersiveHazeSource()) {
            StoriesFriendsContent(showTitle = false)
        }
    }
}

// Caché de amigos entre visitas (beta.67): la página se pinta armada
// desde el primer fotograma; los datos frescos entran sin mover nada.
// Llaveada por cuenta (beta.77): al cambiar de cuenta nunca se pintan
// los amigos de la anterior.
internal object StoriesFriendsCache {
    class Entry {
        var friends: List<StoryUser> = emptyList()
        var incoming: List<StoryUser> = emptyList()
        var outgoing: List<StoryUser> = emptyList()
        var blocked: List<StoryUser> = emptyList()
        var loaded = false
    }
    private val byAccount = mutableMapOf<String, Entry>()
    @Synchronized fun entry(hash: String?): Entry =
        if (hash.isNullOrBlank()) Entry() else byAccount.getOrPut(hash) { Entry() }
}

/**
 * Solicitudes pendientes de la cuenta activa (beta.77): el contador sobre la
 * píldora «Amigos» del perfil. Lo actualizan la página Amigos y el aviso en
 * segundo plano; 0 = no se ve nada.
 */
object StoriesPendingRequests {
    var count by mutableStateOf(0)
        private set
    private var hash: String? = null
    @Synchronized fun update(accountHash: String?, pending: Int) {
        hash = accountHash
        count = pending.coerceAtLeast(0)
    }
    /** Al cambiar de cuenta el contador anterior no se hereda ni un instante. */
    @Synchronized fun resetIfOther(accountHash: String?) {
        if (accountHash != hash) { hash = accountHash; count = 0 }
    }
    /** Al cambiar de cuenta el contador anterior no se hereda. */
    @Synchronized fun forAccount(accountHash: String?): Int =
        if (accountHash != null && accountHash == hash) count else 0
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoriesFriendsContent(showTitle: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var accountHash by remember { mutableStateOf(StoriesStore.currentHash(context)) }
    var friends by remember { mutableStateOf(StoriesFriendsCache.entry(accountHash).friends) }
    var incoming by remember { mutableStateOf(StoriesFriendsCache.entry(accountHash).incoming) }
    var outgoing by remember { mutableStateOf(StoriesFriendsCache.entry(accountHash).outgoing) }
    var blocked by remember { mutableStateOf(StoriesFriendsCache.entry(accountHash).blocked) }
    var sentTo by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sendingTo by remember { mutableStateOf<Set<String>>(emptySet()) }
    var error by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf(StoriesFriendsCache.entry(accountHash).loaded) }
    var search by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<StorySearchResult>>(emptyList()) }
    var profileOf by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf<StoryUser?>(null) }
    var confirmBlock by remember { mutableStateOf<StoryUser?>(null) }
    LaunchedEffect(search) {
        val q = search.trim().removePrefix("@")
        if (q.length < 2) { results = emptyList(); return@LaunchedEffect }
        kotlinx.coroutines.delay(350)
        runCatching { results = searchStoryUsers(context, q) }
    }
    var me by remember { mutableStateOf(StoriesStore.user(context)) }
    LaunchedEffect(reload) {
        runCatching {
            me = StoriesApi.ensureAccount(context)
            val hash = StoriesStore.currentHash(context)
            if (hash != accountHash) {
                // Otra cuenta: se pinta su caché, nunca la de la anterior.
                accountHash = hash
                val cached = StoriesFriendsCache.entry(hash)
                friends = cached.friends; incoming = cached.incoming
                outgoing = cached.outgoing; blocked = cached.blocked; loaded = cached.loaded
            }
            val json = StoriesApi.call(context, "GET", "/v1/friends")
            fun list(key: String): List<StoryUser> {
                val arr = json.optJSONArray(key) ?: JSONArray()
                return (0 until arr.length()).map { StoriesApi.parseUser(arr.getJSONObject(it).getJSONObject("user")) }
            }
            friends = list("friends"); incoming = list("incoming"); outgoing = list("outgoing")
            val entry = StoriesFriendsCache.entry(accountHash)
            entry.friends = friends; entry.incoming = incoming; entry.outgoing = outgoing
            entry.loaded = true; loaded = true
            StoriesPendingRequests.update(accountHash, incoming.size)
            runCatching {
                val bj = StoriesApi.call(context, "GET", "/v1/blocks")
                val arr = bj.optJSONArray("blocked") ?: JSONArray()
                blocked = (0 until arr.length()).map { StoriesApi.parseUser(arr.getJSONObject(it)) }
                StoriesFriendsCache.entry(accountHash).blocked = blocked
            }
        }.onFailure { error = it.message ?: "" }
    }
    fun act(block: suspend () -> Unit) {
        scope.launch {
            runCatching { block() }
                .onSuccess {
                    // Aceptar/quitar/bloquear cambia el feed de Inicio ya,
                    // sin esperar a volver a primer plano (beta.77).
                    StoriesCache.invalidateFeed()
                    reload++
                }
                .onFailure { error = it.message ?: "" }
        }
    }
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp)
            .verticalScroll(rememberScrollState())
    ) {
            if (showTitle) {
                Text(stringResource(R.string.stories_friends_title), color = AppText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
            }
            // Buscador como el de biblioteca (beta.66): superficie redondeada
            // del tema, lupa y cursor de acento. Sin borde de formulario.
            // La fuente es la del buscador principal (beta.82): Inter en
            // inmersivo, Manrope en clásico, no la del sistema.
            Row(
                Modifier.fillMaxWidth().height(52.dp).clip(storyButtonShape())
                    .background(storyPageSurface()).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, null, tint = AppMuted, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (search.isEmpty()) Text(stringResource(R.string.stories_search_user),
                        color = AppMuted, fontSize = 16.sp, maxLines = 1,
                        fontFamily = storyAppFont())
                    BasicTextField(search, { search = it }, singleLine = true,
                        textStyle = TextStyle(color = AppText, fontSize = 16.sp,
                            fontFamily = storyAppFont()),
                        cursorBrush = SolidColor(storyAccentColor()),
                        modifier = Modifier.fillMaxWidth())
                }
                if (search.isNotEmpty()) Icon(Icons.Outlined.Close, null, tint = AppMuted,
                    modifier = Modifier.size(20.dp).clip(CircleShape).clickable { search = "" })
            }
            if (search.trim().length >= 2 && results.isEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.stories_no_results), color = AppMuted, fontSize = 13.sp)
            }
            results.forEach { r ->
                Row(Modifier.fillMaxWidth().clickable { profileOf = r.user.username }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    StoryAvatar(r.user); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.user.label, color = AppText, fontWeight = FontWeight.Bold)
                        Text(r.user.handle, color = AppMuted, fontSize = 12.sp)
                    }
                    when (if (r.user.id in sentTo) "outgoing" else r.relation) {
                        "friend" -> Text(stringResource(R.string.stories_is_friend), color = AppMuted, fontSize = 13.sp)
                        "outgoing" -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.stories_request_sent), color = AppMuted, fontSize = 13.sp)
                            TextButton(onClick = { act {
                                StoriesApi.call(context, "DELETE", "/v1/friends/${r.user.id}")
                                sentTo = sentTo - r.user.id
                            } }) { Text(stringResource(R.string.stories_cancel), color = AppMuted, fontSize = 13.sp) }
                        }
                        "incoming" -> TextButton(onClick = { act { StoriesApi.call(context, "POST", "/v1/friends/${r.user.id}/accept") } }) {
                            Text(stringResource(R.string.stories_accept), color = storyAccentColor(), fontWeight = FontWeight.Bold)
                        }
                        else -> Button(onClick = {
                            if (r.user.id in sendingTo || r.user.id in sentTo) return@Button
                            sendingTo = sendingTo + r.user.id
                            sentTo = sentTo + r.user.id
                            scope.launch { runCatching {
                                StoriesApi.call(context, "POST", "/v1/friends/request", JSONObject().put("userId", r.user.id))
                            }.onSuccess { reload++ }
                                .onFailure { sentTo = sentTo - r.user.id; error = it.message ?: "" }
                            sendingTo = sendingTo - r.user.id }
                        }, enabled = r.user.id !in sendingTo,
                            colors = ButtonDefaults.buttonColors(containerColor = storyAccentColor(), contentColor = storyOnAccent(storyAccentColor()))) {
                            Text(stringResource(R.string.stories_add_button), color = storyOnAccent(storyAccentColor()), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (error.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(error, color = Color(0xFFFF6B6B), fontSize = 13.sp) }
            if (incoming.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.stories_incoming), color = AppText, fontWeight = FontWeight.Bold)
                incoming.forEach { u ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StoryAvatar(u); Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(u.label, color = AppText)
                            Text(u.handle, color = AppMuted, fontSize = 12.sp)
                        }
                        TextButton(onClick = { act { StoriesApi.call(context, "POST", "/v1/friends/${u.id}/accept") } }) {
                            Text(stringResource(R.string.stories_accept), color = storyAccentColor(), fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { act { StoriesApi.call(context, "DELETE", "/v1/friends/${u.id}") } }) {
                            Text(stringResource(R.string.stories_reject), color = AppMuted)
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.stories_friends_list, friends.size), color = AppText, fontWeight = FontWeight.Bold)
            if (friends.isEmpty()) {
                Spacer(Modifier.height(6.dp))
                if (loaded) Text(stringResource(R.string.stories_no_friends), color = AppMuted, fontSize = 13.sp)
                else Spacer(Modifier.height(52.dp))
            }
            friends.forEach { u ->
                Row(Modifier.fillMaxWidth().clickable { profileOf = u.username }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    StoryAvatar(u); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(u.label, color = AppText)
                        Text(u.handle, color = AppMuted, fontSize = 12.sp)
                    }
                    TextButton(onClick = { confirmRemove = u }) {
                        Text(stringResource(R.string.stories_remove), color = AppMuted)
                    }
                    TextButton(onClick = { confirmBlock = u }) {
                        Text(stringResource(R.string.stories_block), color = Color(0xFFFF6B6B))
                    }
                }
            }
            if (outgoing.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.stories_outgoing), color = AppText, fontWeight = FontWeight.Bold)
                outgoing.forEach { u ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(u.label, color = AppMuted, modifier = Modifier.weight(1f))
                        TextButton(onClick = { act { StoriesApi.call(context, "DELETE", "/v1/friends/${u.id}") } }) {
                            Text(stringResource(R.string.stories_cancel), color = AppMuted)
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.stories_blocked_title), color = AppText, fontWeight = FontWeight.Bold)
            if (blocked.isEmpty()) {
                Spacer(Modifier.height(6.dp))
                if (loaded) Text(stringResource(R.string.stories_no_blocked), color = AppMuted, fontSize = 13.sp)
                else Spacer(Modifier.height(52.dp))
            }
            blocked.forEach { u ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    StoryAvatar(u); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(u.label, color = AppText)
                        Text(u.handle, color = AppMuted, fontSize = 12.sp)
                    }
                    Button(onClick = { act { StoriesApi.call(context, "DELETE", "/v1/blocks/${u.id}") } },
                        colors = ButtonDefaults.buttonColors(containerColor = storyAccentColor(), contentColor = storyOnAccent(storyAccentColor()))) {
                        Text(stringResource(R.string.stories_unblock), color = storyOnAccent(storyAccentColor()), fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
    }
    confirmRemove?.let { u ->
        AlertDialog(onDismissRequest = { confirmRemove = null },
            title = { Text(stringResource(R.string.stories_friends_title)) },
            text = { Text(stringResource(R.string.stories_remove_confirm, u.handle)) },
            confirmButton = { TextButton(onClick = { confirmRemove = null; act { StoriesApi.call(context, "DELETE", "/v1/friends/${u.id}") } }) {
                Text(stringResource(R.string.stories_remove), color = Color(0xFFFF6B6B), fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) {
                Text(stringResource(R.string.stories_cancel), color = AppMuted) } })
    }
    confirmBlock?.let { u ->
        AlertDialog(onDismissRequest = { confirmBlock = null },
            title = { Text(stringResource(R.string.stories_block)) },
            text = { Text(stringResource(R.string.stories_block_confirm, u.handle)) },
            confirmButton = { TextButton(onClick = { confirmBlock = null; act { StoriesApi.call(context, "POST", "/v1/blocks/${u.id}") } }) {
                Text(stringResource(R.string.stories_block), color = Color(0xFFFF6B6B), fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { confirmBlock = null }) {
                Text(stringResource(R.string.stories_cancel), color = AppMuted) } })
    }
    profileOf?.let { uname ->
        StoriesProfileSheet(uname, onDismiss = { profileOf = null }, onChanged = { reload++ })
    }

}

/** Cambiar el @ de Historias: vive en Ajustes (beta.66), no en Amigos. */
@Composable
private fun StoriesUsernameDialog(currentMe: StoryUser, onDismiss: () -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var value by remember(currentMe.username) { mutableStateOf(currentMe.username) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val availableText = stringResource(R.string.stories_username_available)
    val takenText = stringResource(R.string.stories_username_taken)
    val invalidText = stringResource(R.string.stories_username_invalid)
    val changedText = stringResource(R.string.stories_username_changed)
    LaunchedEffect(value) {
        val v = value.trim().removePrefix("@").lowercase()
        if (v == currentMe.username) { status = ""; return@LaunchedEffect }
        if (!v.matches(Regex("[a-z0-9_.]{3,24}"))) { status = invalidText; return@LaunchedEffect }
        kotlinx.coroutines.delay(400)
        runCatching {
            val json = StoriesApi.call(context, "GET", "/v1/username-available?u=$v")
            status = if (json.optBoolean("available")) availableText else takenText
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.stories_username_title)) },
        text = {
            Column {
                OutlinedTextField(value, { value = it.removePrefix("@").lowercase() },
                    label = { Text(stringResource(R.string.stories_username_label)) },
                    prefix = { Text("@") }, singleLine = true)
                if (status.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(status, fontSize = 13.sp,
                        color = if (status == availableText) Color(0xFF4ADE80) else Color(0xFFFF6B6B))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && status == availableText, onClick = {
                busy = true
                scope.launch {
                    runCatching {
                        val json = StoriesApi.call(context, "PATCH", "/v1/me",
                            JSONObject().put("username", value.trim().removePrefix("@").lowercase()))
                        val user = StoriesApi.parseUser(json.getJSONObject("user"))
                        StoriesStore.currentHash(context)?.let { h ->
                            StoriesStore.saveAccount(context, h, user.copy(friendCode = currentMe.friendCode,
                                avatarUrl = user.avatarUrl.ifBlank { currentMe.avatarUrl }), null)
                        }
                        onChanged()
                    }.onSuccess { toast(context, changedText); onDismiss() }
                        .onFailure { status = it.message ?: takenText }
                    busy = false
                }
            }) { Text(stringResource(R.string.stories_save), color = storyAccentColor(), fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.stories_cancel)) }
        },
    )
}

/**
 * Elegir canción pa la historia estilo IG: Buscar + Para ti + Biblioteca
 * (Te gustan). No solo la que suena.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalGlideComposeApi::class)
@Composable
fun StoriesSongPicker(onPick: (ShareTarget) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("foryou") }
    var liked by remember { mutableStateOf<List<com.music.spotui.data.entity.SongsModel>>(emptyList()) }
    var results by remember { mutableStateOf<List<com.music.spotui.data.entity.SongsModel>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        runCatching {
            com.music.spotui.di.Graph.api.getLikedPage().collect { r ->
                if (r is com.music.spotui.data.api.Response.Success) {
                    liked = r.data.tracks; loading = false
                } else if (r is com.music.spotui.data.api.Response.Error) loading = false
            }
        }.onFailure { loading = false }
    }
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) { results = emptyList(); return@LaunchedEffect }
        kotlinx.coroutines.delay(400)
        runCatching {
            com.music.spotui.di.Graph.api.searchTracks(q).collect { r ->
                if (r is com.music.spotui.data.api.Response.Success) results = r.data
            }
        }
    }
    fun pick(s: com.music.spotui.data.entity.SongsModel) {
        val uri = StorySources.trackUri(s.url, s.spotifyTrackId)
        val id = StorySources.trackIdOf(uri)
        android.util.Log.i("StoryVideo", "picker suffix=${'|' in s.url} " +
            "matchesPlayer=${id.isNotEmpty() && id == com.music.spotui.di.SongPlayer.currentTrackId} " +
            "durationKnown=${s.durationMs > 0} cached=${StoryCoverVideos.known(id) != null}")
        // The editor owns the request, including cancellation when dismissed.
        onPick(ShareTarget(uri, s.title, s.singer, s.coverUri, s.durationMs.toLong(), s.album))
    }
    // Fondo opaco del tema activo (AMOLED negro si lo tiene), NO liquid
    // glass (beta.60, igual que el editor beta.55): la hoja de cristal
    // dejaba ver el Inicio borroso detrás de la lista.
    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = storyPageColor()) {
        // Altura fija e IME dentro: buscar no colapsa la hoja ni el
        // teclado tapa la lista; los resultados se actualizan en su sitio
        // (beta.44: la hoja se bajaba buscando y subía al encontrar).
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
            .padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.stories_choose_song), color = AppText,
                fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            // Buscador sobre la superficie opaca del tema (beta.60), la
            // misma de los botones de biblioteca: nada de cristal.
            Row(
                Modifier.fillMaxWidth().height(46.dp).clip(storyButtonShape())
                    .background(storyButtonSurface())
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, null, tint = AppMuted,
                    modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(
                        stringResource(R.string.stories_search_song),
                        color = AppMuted, fontSize = 16.sp, maxLines = 1,
                        fontFamily = storyAppFont())
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = AppText, fontSize = 16.sp,
                            fontFamily = storyAppFont()),
                        cursorBrush = SolidColor(storyAccentColor()),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) Icon(
                    Icons.Outlined.Close, null, tint = AppMuted,
                    modifier = Modifier.size(18.dp).clickable { query = "" })
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("foryou" to R.string.stories_for_you,
                    "liked" to R.string.stories_liked_tab,
                    "library" to R.string.stories_library_tab).forEach { (key, label) ->
                    val active = tab == key && query.trim().length < 2
                    Box(Modifier.clip(RoundedCornerShape(50))
                        .background(if (active) storyAccentColor() else storyButtonSurface())
                        .clickable { tab = key; query = "" }
                        .padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(stringResource(label), color = if (active) storyOnAccent(storyAccentColor()) else AppText,
                            fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            val forYou = remember(liked) { liked.shuffled().take(30) }
            val shown = when {
                query.trim().length >= 2 -> results
                tab == "foryou" -> forYou
                else -> liked
            }
            Box(Modifier.fillMaxWidth().height(460.dp)) {
            if (loading && shown.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = storyAccentColor())
                }
            } else {
                androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize()) {
                    items(shown.size) { i ->
                        val s = shown[i]
                        if (isImmersive()) {
                            // La fila de la biblioteca, con su duración.
                            ImmersiveSongRow(
                                song = s,
                                playing = false,
                                onClick = { pick(s) },
                                onMore = null,
                                showDuration = true,
                            )
                        } else Row(Modifier.fillMaxWidth().clickable { pick(s) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (s.coverUri.isNotBlank()) GlideImage(model = s.coverUri,
                                contentDescription = null, contentScale = ContentScale.Crop,
                                transition = CrossFade,
                                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)))
                            else Box(Modifier.size(52.dp).clip(RoundedCornerShape(8.dp))
                                .background(storyButtonSurface()))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.title, color = AppText, fontWeight = FontWeight.Medium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(s.singer, color = AppMuted, fontSize = 13.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (s.durationMs > 0) Text(
                                "%d:%02d".format(s.durationMs / 60000, (s.durationMs / 1000) % 60),
                                color = AppMuted, fontSize = 13.sp)
                        }
                    }
                }
            }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * Superficie del editor (beta.55): fondo del tema activo, NO liquid glass.
 * Si el tema es AMOLED, negro como lo demás; si no, el fondo que toque.
 * Las filas/chips van sobre la superficie elevada del tema, opaca.
 */
@Composable
private fun storyPageColor(): Color =
    (if (isImmersive()) com.music.spotui.ui.immersive.Immersive.Page else AppBackground)
        .copy(alpha = 1f)

/**
 * Superficie de botón del editor (beta.56): la MISMA de «Reproducir» /
 * «Aleatorio» en biblioteca — en inmersivo, Immersive.Raised con la forma
 * Immersive.Button; en clásico, la superficie elevada del tema. Sin borde
 * ni cristal: un solo lenguaje de botón en toda la app.
 */
@Composable
private fun storyButtonShape(): androidx.compose.ui.graphics.Shape =
    if (isImmersive()) com.music.spotui.ui.immersive.Immersive.Button
    else RoundedCornerShape(12.dp)

/**
 * Superficie de la página de amigos (beta.68): la del tema SIN forzar
 * opaca, igual que biblioteca/perfil. La del editor sí va opaca a
 * propósito; aquí forzarla cambiaba el tinte del cristal.
 */
@Composable
private fun storyPageSurface(): Color =
    if (isImmersive()) com.music.spotui.ui.immersive.Immersive.Raised
    else com.music.spotui.data.preferences.ThemePref.color("surface") ?: tone(0xFF282828)

@Composable
private fun storyButtonSurface(): Color =
    if (isImmersive()) com.music.spotui.ui.immersive.Immersive.Raised.copy(alpha = 1f)
    else (com.music.spotui.data.preferences.ThemePref.color("surface")
        ?: tone(0xFF282828)).copy(alpha = 1f)

/**
 * Chip del editor (estilo/audiencia) como botón de biblioteca (beta.56):
 * misma superficie, radio, alto y tipografía que «Reproducir»/«Aleatorio»;
 * el activo va relleno de acento y el resto en superficie con texto en
 * acento, igual que esos botones. Sin escala: nada se mueve al elegir.
 */
@Composable
private fun StoryEditorChip(label: String, active: Boolean,
                            modifier: Modifier = Modifier, onClick: () -> Unit) {
    val accent = storyAccentColor()
    val bg by animateColorAsState(
        if (active) accent else storyButtonSurface(), tween(220), label = "chipBg")
    val fg by animateColorAsState(
        if (active) storyOnAccent(accent) else accent, tween(220), label = "chipFg")
    Box(
        modifier.height(46.dp).clip(storyButtonShape()).background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1,
            fontFamily = if (isImmersive())
                com.music.spotui.ui.look.ImmersiveSans
            else com.music.spotui.ui.theme.AppSans)
    }
}

/**
 * Opción del editor sin toggle (beta.56): botón de icono estilo
 * biblioteca que se prende/apaga. Prendido = relleno de acento con el
 * icono encima (efecto encendido); apagado = superficie de biblioteca
 * con el icono atenuado, como el traductor apagado del reproductor.
 * La etiqueta va como descripción accesible.
 */
@Composable
private fun StoryIconToggleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String, checked: Boolean, enabled: Boolean,
    onDisabledClick: () -> Unit = {},
    onChecked: (Boolean) -> Unit,
) {
    val accent = storyAccentColor()
    val on = checked && enabled
    val bg by animateColorAsState(
        if (on) accent else storyButtonSurface(), tween(220), label = "toggleBg")
    val fg by animateColorAsState(
        when {
            on -> storyOnAccent(accent)
            enabled -> AppMuted
            else -> AppMuted.copy(alpha = 0.5f)
        }, tween(220), label = "toggleFg")
    Box(
        Modifier.width(72.dp).height(46.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(storyButtonShape()).background(bg)
            .clickable { if (enabled) onChecked(!checked) else onDisabledClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(22.dp))
    }
}

/**
 * Audiencia por defecto de las historias, elegida en Ajustes (beta.52):
 * el editor ya no trae selector, solo dice «Pueden verla: …». Se guarda
 * por cuenta de Spotify (hash), pa que las dos cuentas no se mezclen.
 */
object StoryAudiencePref {
    data class Choice(val audience: String, val selected: Set<String>)
    private fun prefs(c: Context) = c.getSharedPreferences("sonet_stories", Context.MODE_PRIVATE)
    fun hash(): String? = ProfileCache.id?.let(StorySession::hash)
    fun load(c: Context, hash: String?): Choice {
        if (hash == null) return Choice("public", emptySet())
        val p = prefs(c)
        val audience = p.getString("audience.$hash", "public")
            ?.takeIf { it in setOf("public", "friends", "selected") } ?: "public"
        val selected = p.getStringSet("audience.$hash.selected", emptySet())?.toSet() ?: emptySet()
        return Choice(audience, selected)
    }
    fun save(c: Context, hash: String, choice: Choice) {
        prefs(c).edit().putString("audience.$hash", choice.audience)
            .putStringSet("audience.$hash.selected", choice.selected).apply()
    }
}

/** Preferencia del switch de traducción de letra en historias. */
object StoryTranslatePref {
    fun load(c: Context): Boolean =
        c.getSharedPreferences("sonet_stories", Context.MODE_PRIVATE)
            .getBoolean("translate_lyric", false)
    fun save(c: Context, value: Boolean) {
        c.getSharedPreferences("sonet_stories", Context.MODE_PRIVATE)
            .edit().putBoolean("translate_lyric", value).apply()
    }
}

/**
 * Letra de historia traducida al idioma de la app, reusando la traducción
 * y caché de beta.51. Null si ya está en ese idioma o si falla: la letra
 * se queda como está, nunca bloquea. Las líneas traducidas pierden el
 * tiempo por palabra (no existe en el otro idioma) y conservan el de línea.
 */
/**
 * Traducciones alineadas por verso (beta.54): la letra original se queda
 * y la traducción va abajito de cada verso, como en el reproductor.
 * Null si ya está en el idioma de la app o si falla: nunca bloquea.
 */
internal suspend fun storyLyricTranslations(
    context: Context,
    lines: List<com.music.spotui.data.entity.LyricLine>,
): List<String?>? {
    if (lines.isEmpty()) return null
    val target = com.music.spotui.data.preferences.getLyricTranslateLang(context)
        .ifBlank { java.util.Locale.getDefault().language.ifBlank { "en" } }
    val result = withContext(Dispatchers.IO) {
        com.music.spotui.data.api.LyricTranslate.translateLines(lines.map { it.text }, target)
    } ?: return null
    val source = result.sourceLanguage
    if (source != null && source.substringBefore('-')
            .equals(target.substringBefore('-'), ignoreCase = true)) return null
    val out = lines.mapIndexed { i, line ->
        result.lines.getOrNull(i)?.takeIf { it.isNotBlank() && it != line.text }
    }
    return if (out.none { it != null }) null else out
}

/**
 * Ajustes → Historias (ambos looks): audiencia por defecto y, si es
 * seleccionadas, las personas. En Pruebas no toca el servidor.
 */
@Composable
fun StoriesAudienceSettings() {
    val context = LocalContext.current
    if (app.myspoti.engine.BuildConfig.PRUEBAS) {
        Text(stringResource(R.string.lab_stories_disabled), color = AppMuted, fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        return
    }
    LaunchedEffect(Unit) { ProfileCache.ensure(context) }
    val hash = StoryAudiencePref.hash()
    var choice by remember(hash) { mutableStateOf(StoryAudiencePref.load(context, hash)) }
    var friends by remember(hash) { mutableStateOf<List<StoryUser>>(emptyList()) }
    var error by remember(hash) { mutableStateOf("") }
    var me by remember(hash) { mutableStateOf(StoriesStore.user(context)) }
    var editUsername by remember(hash) { mutableStateOf(false) }
    var meReload by remember(hash) { mutableIntStateOf(0) }
    LaunchedEffect(hash, meReload) {
        if (hash == null) return@LaunchedEffect
        runCatching { me = StoriesApi.ensureAccount(context) }
    }
    LaunchedEffect(hash) {
        if (hash == null) return@LaunchedEffect
        runCatching {
            StoriesApi.ensureAccount(context)
            val json = StoriesApi.call(context, "GET", "/v1/friends")
            val arr = json.optJSONArray("friends") ?: JSONArray()
            (0 until arr.length()).map {
                StoriesApi.parseUser(arr.getJSONObject(it).getJSONObject("user")) }
        }.onSuccess { friends = it }
            .onFailure { error = it.message ?: "" }
    }
    fun update(next: StoryAudiencePref.Choice) {
        choice = next
        hash?.let { StoryAudiencePref.save(context, it, next) }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        // Tu @ se cambia aquí, en Ajustes (beta.66).
        me?.let { meUser ->
            Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { editUsername = true }.padding(vertical = 4.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(meUser.label, color = AppText, fontWeight = FontWeight.Bold)
                    Text(meUser.handle, color = storyAccentColor(), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Icon(Icons.Outlined.Edit, null, tint = storyAccentColor(), modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(10.dp))
        }
        Text(stringResource(R.string.stories_settings_detail), color = AppMuted, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("public" to R.string.stories_audience_public,
                "friends" to R.string.stories_audience_friends,
                "selected" to R.string.stories_audience_selected).forEach { (key, label) ->
                StoryEditorChip(stringResource(label), choice.audience == key) {
                    update(choice.copy(audience = key))
                }
            }
        }
        if (choice.audience == "selected") {
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.stories_selected_max), color = AppMuted, fontSize = 12.sp)
            if (friends.isEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.stories_no_friends), color = AppMuted, fontSize = 13.sp)
            }
            friends.forEach { u ->
                Row(Modifier.fillMaxWidth().clickable {
                    val next = when {
                        u.id in choice.selected -> choice.selected - u.id
                        choice.selected.size >= 100 -> choice.selected
                        else -> choice.selected + u.id
                    }
                    update(choice.copy(selected = next))
                }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = u.id in choice.selected, colors = CheckboxDefaults.colors(
                        checkedColor = storyAccentColor(),
                        checkmarkColor = storyOnAccent(storyAccentColor())), onCheckedChange = {
                        val next = when {
                            !it -> choice.selected - u.id
                            choice.selected.size >= 100 -> choice.selected
                            else -> choice.selected + u.id
                        }
                        update(choice.copy(selected = next))
                    })
                    StoryAvatar(u, 34.dp); Spacer(Modifier.width(10.dp))
                    Column {
                        Text(u.label, color = AppText)
                        Text(u.handle, color = AppMuted, fontSize = 12.sp)
                    }
                }
            }
        }
        if (error.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(error, color = Color(0xFFFF6B6B), fontSize = 13.sp)
        }
    }
    val currentMe = me
    if (editUsername && currentMe != null) {
        StoriesUsernameDialog(currentMe,
            onDismiss = { editUsername = false },
            onChanged = { me = StoriesStore.user(context); meReload++ })
    }
}

/**
 * Editor de historia: preview 9:16 con el estilo de tarjeta elegido
 * (Cristal/Letra/Minimal/Portada), fragmento con waveform y letra ANIMADA
 * sincronizada. Sin editor de texto (beta.33). Publicar sube con progreso
 * en el anillo; identidad siempre la cuenta actual (sin fallback a la anterior).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalGlideComposeApi::class)
@Composable
fun StoriesPublishSheet(target: ShareTarget, styleKey: String, lyric: String, onDone: () -> Unit, onDismiss: () -> Unit) {
    val target = target.copy(uri = StorySources.trackUri(target.uri))
    // El laboratorio se mantiene local y no registra ni publica historias.
    val downloadMode = app.myspoti.engine.BuildConfig.PRUEBAS
    val context = LocalContext.current
    var accountReady by remember { mutableStateOf(false) }
    var accountError by remember { mutableStateOf("") }
    // El editor queda fijado al perfil que lo abrió: si la cuenta cambia, se
    // descarta entero y nunca publica como la otra.
    val editorEpoch = remember { ProfileCache.epoch }
    if (editorEpoch != ProfileCache.epoch) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val profileAtOpen = remember { ProfileCache.id }
    val profileNow = com.music.spotui.data.api.ProfileCache.id
    var pinnedHash by remember { mutableStateOf<String?>(null) }
    var accountRetry by remember { mutableIntStateOf(0) }
    LaunchedEffect(accountRetry) {
        // Descargar no necesita cuenta de Historias ni toca el servidor.
        if (downloadMode) { accountReady = true; return@LaunchedEffect }
        accountError = ""
        // Con tope (beta.63): si la cuenta no contesta, el editor sigue
        // respondiendo y Publicar muestra el error con reintento, en vez
        // de quedar muerto sin decir nada.
        runCatching {
            kotlinx.coroutines.withTimeoutOrNull(10_000) {
                StoriesApi.ensureAccount(context, retry = accountRetry > 0)
            } ?: throw StoriesApi.ApiError(context.getString(R.string.stories_identity_error))
        }
            .onSuccess {
                pinnedHash = StoriesStore.currentHash(context)
                accountReady = pinnedHash != null
                if (!accountReady) accountError = context.getString(R.string.stories_identity_error)
            }
            .onFailure { accountError = it.message ?: "" }
    }
    LaunchedEffect(profileNow) {
        if (profileAtOpen != null && profileNow != profileAtOpen) onDismiss()
    }
    // Audiencia guardada en Ajustes, leída de una vez al abrir: el editor
    // no trae selector, solo la línea «Pueden verla: …» (beta.52).
    val audienceChoice = remember { StoryAudiencePref.load(context, StoryAudiencePref.hash()) }
    val audience = audienceChoice.audience
    val selected = audienceChoice.selected
    val editorScope = rememberCoroutineScope()
    val exportFonts = storyExportFonts()
    var exporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableStateOf(0f) }
    var exportJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var error by remember { mutableStateOf("") }
    // Estilo de tarjeta: el que traía (ShareCardSheet o último usado desde el
    // picker) y editable aquí mismo; se guarda como último estilo.
    var cardStyleKey by remember(styleKey) { mutableStateOf(styleKey) }
    // Tarjetas pre-renderizadas por estilo+letra: cambiar de modo es al
    // instante, sin esperar el bitmap ni ver la letra del estilo anterior
    // encima de la tarjeta nueva (beta.39).
    var previewCards by remember {
        mutableStateOf<Map<String, android.graphics.Bitmap>>(emptyMap())
    }
    // Duración real: la del destino, si no la de la descarga local, si no la
    // del catálogo. Sin una fiable no se inventa escala pa la onda.
    var downloadedMs by remember(target.uri) { mutableStateOf(0L) }
    var catalogMs by remember { mutableStateOf(0L) }
    LaunchedEffect(target.uri) {
        if (target.durationMs > 0) return@LaunchedEffect
        downloadedMs = withContext(Dispatchers.IO) { StorySources.downloadedDurationMs(target.uri) }
        if (downloadedMs > 0) return@LaunchedEffect
        runCatching {
            kotlinx.coroutines.withTimeoutOrNull(6_000) {
                com.music.spotui.di.Graph.api.searchTracks("${target.title} ${target.subtitle}")
                    .collect { r ->
                        if (r is com.music.spotui.data.api.Response.Success) {
                            val id = StorySources.trackIdOf(target.uri)
                            r.data.firstOrNull {
                                it.spotifyTrackId == id || it.url == target.uri
                            }?.let { if (it.durationMs > 0) catalogMs = it.durationMs.toLong() }
                        }
                    }
            }
        }
    }
    val totalMs = when {
        target.durationMs > 0 -> target.durationMs
        downloadedMs > 0 -> downloadedMs
        else -> catalogMs
    }
    var window by remember {
        mutableStateOf(StoryTimeline.clamp(
            if (target.durationMs > 0) target.durationMs else downloadedMs,
            target.positionMs, 15_000L))
    }
    val snippetStartMs = window.startMs
    val snippetLenMs = window.lenMs
    LaunchedEffect(totalMs) {
        if (totalMs > 0) window = StoryTimeline.clamp(totalMs, window.startMs, window.lenMs)
    }
    // Letra por estilo: Letra siempre, Portada solo si se enciende
    // (switch visible solo ahí, encendido por defecto), Cristal/Minimal nunca.
    var showLyricPortada by remember { mutableStateOf(true) }
    // Traducción de la letra (beta.52): switch con icono, preferencia guardada.
    var translateLyric by remember { mutableStateOf(StoryTranslatePref.load(context)) }
    var lyricTranslations by remember { mutableStateOf<List<String?>?>(null) }
    // Sin selector de fuente/animación (beta.55): la letra va con la
    // fuente del reproductor y el deslizamiento fijo de versos.
    var translationUnavailable by remember { mutableStateOf(false) }
    var translatedStatic by remember { mutableStateOf<String?>(null) }
    var lyricLines by remember { mutableStateOf<List<com.music.spotui.data.entity.LyricLine>>(emptyList()) }
    // null = aún cargando: Letra y el switch no salen hasta confirmar que
    // hay letra sincronizada; si no hay, no salen nunca (beta.39).
    var hasLyrics by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(target.uri, totalMs) {
        // Con tope (beta.63): hasLyrics SIEMPRE se resuelve; si la búsqueda
        // se cuelga, Letra/traducción no quedan atenuados pa siempre sin
        // explicación. En segundo plano: el editor responde mientras tanto.
        val lines = kotlinx.coroutines.withContext(Dispatchers.IO) {
            kotlinx.coroutines.withTimeoutOrNull(12_000) {
                StoriesApi.syncedLyrics(target.uri, target.title, target.subtitle,
                    target.album, totalMs, target.coverUri)
            }
        } ?: emptyList()
        lyricLines = lines
        hasLyrics = lines.isNotEmpty() || lyric.isNotBlank()
        // Si después llega la respuesta buena (la misma que actualiza al
        // reproductor), la letra se cambia por esa, no se queda la parcial.
        val trackId = StorySources.trackIdOf(target.uri)
        com.music.spotui.data.api.LyricsApi.early.collect { early ->
            if (early != null && early.first == trackId) {
                val better = StoriesApi.reliableLines(early.second, totalMs)
                if (better.isNotEmpty() && better != lyricLines) {
                    lyricLines = better
                    hasLyrics = true
                }
            }
        }
    }
    val lyricsAvailable = hasLyrics == true
    // Traducir en cuanto hay letra y el switch está encendido; si ya está
    // en el idioma de la app, el switch se apaga solo y no estorba.
    LaunchedEffect(lyricLines, translateLyric) {
        if (!translateLyric || lyricLines.isEmpty()) return@LaunchedEffect
        val out = storyLyricTranslations(context, lyricLines)
        if (out == null) {
            translationUnavailable = true
            translateLyric = false
            StoryTranslatePref.save(context, false)
        } else {
            lyricTranslations = out
            translationUnavailable = false
        }
    }
    val shownTranslations = if (translateLyric) lyricTranslations.orEmpty() else emptyList()
    // Letra estática sin sincronizar: también se traduce si el switch va encendido.
    LaunchedEffect(lyric, translateLyric) {
        if (!translateLyric || lyric.isBlank()) return@LaunchedEffect
        val out = storyLyricTranslations(context,
            listOf(com.music.spotui.data.entity.LyricLine(0L, lyric)))
        translatedStatic = out?.firstOrNull()
    }
    val shownStaticTranslation = if (translateLyric) translatedStatic else null
    var previewing by remember(target.uri) { mutableStateOf(false) }
    var previewElapsed by remember(target.uri) { mutableStateOf(0L) }
    var movingWindow by remember(target.uri) { mutableStateOf(false) }
    val editorLifecycle = storyHostLifecycle()
    var editorResumed by remember(editorLifecycle) {
        mutableStateOf(editorLifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    val windowNow = rememberUpdatedState(window)
    val latestTotalMs by rememberUpdatedState(totalMs)
    val preview = remember(target.uri, editorEpoch, editorLifecycle) {
        StoryPlayback(context, editorScope, editor = true,
            window = { windowNow.value },
            permitted = { previewing && !movingWindow && editorResumed && !exporting }
        ) { fresh, timing ->
            StorySources.resolve(context, ProfileCache.id.orEmpty(), target.uri, target.title,
                target.subtitle, target.album, latestTotalMs, target.coverUri,
                forceRemote = fresh, fresh = fresh, timing = timing)
        }
    }
    DisposableEffect(preview) { onDispose { preview.release() } }
    DisposableEffect(editorLifecycle, preview) {
        val observer = LifecycleEventObserver { _, _ ->
            editorResumed = editorLifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (editorResumed) preview.playIfAllowed() else preview.yieldWindow()
        }
        editorLifecycle.addObserver(observer)
        onDispose { editorLifecycle.removeObserver(observer) }
    }
    // Sin puerta de foco de ventana (beta.85): una ventana flotante o el
    // propio sheet podían dejar editorFocused en falso pa siempre y la
    // preview quedaba muda con la barra quieta, sin que el watchdog
    // pudiera reintentar. Basta el ciclo de vida reanudado.
    LaunchedEffect(preview, totalMs > 0, editorResumed) {
        if (totalMs > 0 && editorResumed) preview.warm()
    }
    val videoId = StorySources.trackIdOf(target.uri)
    var storyVideo by remember(videoId) { mutableStateOf(StoryCoverVideos.known(videoId)) }
    var showVideoCover by remember(videoId) { mutableStateOf(true) }
    var videoStage by remember(videoId) { mutableStateOf<String?>(null) }
    // Un Canvas tardío también cuenta, incluso después del último intento de red.
    LaunchedEffect(videoId, storyVideo != null) {
        if (storyVideo != null || videoId.isEmpty()) return@LaunchedEffect
        val found = combine(CanvasPlayer.canvasChanges,
            snapshotFlow { com.music.spotui.video.MusicVideoController.state.value }
        ) { _, _ -> StoryCoverVideos.known(videoId) }.first { it != null }
        if (storyVideo == null) {
            storyVideo = found
            videoStage = null
        }
    }
    LaunchedEffect(videoId, storyVideo != null) {
        if (storyVideo != null) return@LaunchedEffect
        // Audio primero (beta.61): la búsqueda de video (y el clip, que
        // descarga audio pa alinear) no compite con resolver/cargar el
        // fragmento. Espera a que la preview esté lista, con tope pa
        // que una canción sin audio no bloquee el video pa siempre.
        kotlinx.coroutines.withTimeoutOrNull(4_000L) {
            snapshotFlow { preview.prepared || preview.exhausted }.first { it }
        }
        if (storyVideo != null) return@LaunchedEffect
        // El plazo de la interfaz incluye las consultas, aunque un decodificador
        // bloqueante tarde en atender la cancelación en el hilo de trabajo.
        val search = launch {
            val delays = listOf(0L, 1_000L, 2_000L)
            for ((index, wait) in delays.withIndex()) {
                kotlinx.coroutines.delay(wait)
                if (storyVideo != null) break
                videoStage = "buscando"
                val lookup = try {
                    kotlinx.coroutines.withTimeoutOrNull(35_000L) {
                        StoryCoverVideos.lookup(videoId, target.title, target.subtitle,
                            latestTotalMs, freshCanvas = true, ignoreNoneCache = index == 0,
                            beforeClip = {
                                android.util.Log.i("StoryVideo", "beforeClip durationKnown=${latestTotalMs > 0} audioPrepared=${preview.prepared}")
                                if (latestTotalMs <= 0L) kotlinx.coroutines.withTimeoutOrNull(7_000L) {
                                    snapshotFlow { latestTotalMs }.first { it > 0L }
                                }
                                latestTotalMs
                            })
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    coroutineContext.ensureActive()
                    null
                }
                coroutineContext.ensureActive()
                if (storyVideo != null) break
                val stage = lookup?.stage ?: "timeout"
                val retry = lookup?.retryable != false && stage != "ahorro-datos" && index < delays.lastIndex
                android.util.Log.i("StoryVideo", "attempt=${index + 1} stage=$stage retry=$retry")
                if (lookup?.video != null) {
                    storyVideo = lookup.video
                    videoStage = null
                    break
                }
                if (lookup?.retryable == false || stage == "ahorro-datos") {
                    videoStage = stage
                    break
                }
                videoStage = if (retry) "error" else "agotado"
            }
        }
        if (kotlinx.coroutines.withTimeoutOrNull(90_000L) { search.join() } == null) {
            search.cancel()
            if (storyVideo == null) videoStage = "agotado"
            android.util.Log.i("StoryVideo", "deadline=90s")
        }
    }
    LaunchedEffect(storyVideo) {
        (storyVideo as? StoryCoverVideo.Canvas)?.let { CanvasPlayer.warm(context, it.url) }
    }
    val showVideo = storyVideo != null && showVideoCover
    // In the local export editor a pending/failed lookup is not a choice of still art.
    val videoPending = downloadMode && showVideoCover && storyVideo == null &&
        videoStage != "sin-clip" && videoStage != "sin-id"
    // Sin letra, Letra no existe: cae a Cristal en cuanto se confirma.
    LaunchedEffect(hasLyrics) {
        if (hasLyrics == false && cardStyleKey == "letra") cardStyleKey = "cristal"
    }
    val effectiveStyleKey = if (cardStyleKey == "letra" && !lyricsAvailable) "cristal" else cardStyleKey
    val showLyric = lyricsAvailable &&
        (effectiveStyleKey == "letra" || (effectiveStyleKey == "portada" && showLyricPortada))
    fun cardCacheKey(style: String, withLyric: Boolean) = "$style|$withLyric"
    val previewCard = previewCards[cardCacheKey(effectiveStyleKey, showLyric)]
    // La preview ES la tarjeta del estilo elegido (misma que verá el visor),
    // sin letra horneada: la animada va en su zona reservada. Se renderizan
    // las variantes de una en una y se entrega cada una en cuanto está.
    LaunchedEffect(target.uri, totalMs, lyricsAvailable) {
        val variants = buildList {
            add("cristal" to false); add("minimal" to false)
            add("portada" to false)
            if (lyricsAvailable) { add("letra" to true); add("portada" to true) }
        }
        // Secuencial y la visible primero (beta.63): renderizar las 5
        // variantes 1080×1920 en paralelo saturaba la CPU al abrir y el
        // editor no respondía a los toques. En IO, una por una.
        val ordered = variants.sortedByDescending { it.first == effectiveStyleKey && it.second == showLyric }
        for ((style, withLyric) in ordered) {
            val key = cardCacheKey(style, withLyric)
            ShareCard.render(context,
                target.copy(lyric = "", positionMs = snippetStartMs,
                    durationMs = if (totalMs > 0) totalMs else target.durationMs),
                ShareCardStyle.fromKey(style), reserveLyricZone = withLyric, liveProgress = true,
                    hideCoverTitle = style == "portada")
                ?.let { previewCards = previewCards + (key to it) }
        }
    }
    // Mover el fragmento mueve la barra de la tarjeta: re-render solo de la
    // variante visible, con debounce, sin tocar las demás del caché.
    LaunchedEffect(snippetStartMs) {
        if (previewCards.isEmpty()) return@LaunchedEffect
        kotlinx.coroutines.delay(300)
        val key = cardCacheKey(effectiveStyleKey, showLyric)
        ShareCard.render(context,
            target.copy(lyric = "", positionMs = snippetStartMs,
                durationMs = if (totalMs > 0) totalMs else target.durationMs),
            ShareCardStyle.fromKey(effectiveStyleKey), reserveLyricZone = showLyric, liveProgress = true,
                hideCoverTitle = effectiveStyleKey == "portada")
            ?.let { previewCards = previewCards + (key to it) }
    }
    LaunchedEffect(preview, window) {
        previewElapsed = 0L
        if (preview.prepared) {
            movingWindow = true
            preview.pause()
            kotlinx.coroutines.delay(85)
        }
        // Also reset the pending offset if a new selection arrives during recovery.
        preview.seek(0L)
        movingWindow = false
        preview.playIfAllowed()
    }
    LaunchedEffect(preview, previewing) {
        while (previewing) {
            kotlinx.coroutines.delay(50)
            if (!previewing) break
            val position = preview.tick()
            if (position != null) previewElapsed = position
            if (preview.exhausted || previewElapsed >= windowNow.value.lenMs) {
                previewing = false
                preview.pause(manual = true)
            }
        }
    }
    val published = stringResource(R.string.stories_published)
    val downloadedText = stringResource(R.string.stories_video_downloaded)
    val downloadFailedText = stringResource(R.string.stories_download_failed)
    val uploadFailed = stringResource(R.string.stories_upload_failed)
    val selectedMax = stringResource(R.string.stories_selected_max)
    // Fondo del tema activo (AMOLED negro si lo tiene), NO liquid glass
    // (beta.55): hoja plana como lo demás de la app.
    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = storyPageColor()) {
        // ── Editor beta.55: preview GRANDE siempre visible arriba y todas
        // las opciones en un mismo apartado abajo, bien distribuidas, sin
        // pestañas ni scroll vacío. Nada se reordena al cargar.
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.97f).navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(if (downloadMode) R.string.stories_download_video else R.string.stories_publish_title),
                        color = AppText, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("${target.title} · ${target.subtitle}", color = AppMuted, fontSize = 13.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!downloadMode) Text(
                    stringResource(R.string.stories_can_see, when (audience) {
                        "friends" -> stringResource(R.string.stories_audience_friends)
                        "selected" -> stringResource(
                            R.string.stories_audience_selected_count, selected.size)
                        else -> stringResource(R.string.stories_audience_public)
                    }),
                    color = AppMuted, fontSize = 12.sp, maxLines = 1)
            }
            if (app.myspoti.engine.BuildConfig.PRUEBAS) {
                Text(stringResource(R.string.lab_stories_disabled), color = AppMuted, fontSize = 12.sp)
            }
            if (!downloadMode && accountError.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(accountError, color = Color(0xFFFF6B6B), fontSize = 13.sp,
                        modifier = Modifier.weight(1f))
                    Box(Modifier.clip(RoundedCornerShape(50)).background(storyAccentColor())
                        .clickable { accountRetry++ }
                        .padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(stringResource(R.string.stories_retry), color = storyOnAccent(storyAccentColor()),
                            fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.TopCenter) {
                val previewH = (maxHeight - 8.dp).coerceIn(300.dp, 600.dp)
                val previewW = minOf(maxWidth, previewH * 9f / 16f, 340.dp)
                Box(Modifier.width(previewW).aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(20.dp)).background(Color(0xFF141414))) {
                    val bmp = previewCard
                    if (bmp != null) {
                        Image(bmp.asImageBitmap(), null, contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize())
                    } else if (target.coverUri.isNotBlank()) {
                        GlideImage(model = target.coverUri,
                            contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize())
                    }
                    if (showVideo) storyVideo?.let { video ->
                        StoryCardVideoOverlay(video, effectiveStyleKey, target.title,
                            target.subtitle, if (totalMs > 0) totalMs else target.durationMs,
                            songPositionMs = snippetStartMs + previewElapsed,
                            playing = previewing && preview.advancing && editorResumed)
                    }
                    if (effectiveStyleKey == "portada")
                        StoryCardTitleOverlay(target.title, target.subtitle)
                    if (previewCard != null) StoryCardProgressOverlay(
                        effectiveStyleKey, target.title, target.subtitle,
                        if (totalMs > 0) totalMs else target.durationMs,
                        snippetStartMs + previewElapsed,
                    )
                    if (showLyric) key(effectiveStyleKey) {
                        val zoneTop = if (effectiveStyleKey == "portada")
                            ShareCard.COVER_ZONE_TOP else ShareCard.LYRICS_ZONE_TOP
                        val zoneHeight = if (effectiveStyleKey == "portada")
                            ShareCard.COVER_ZONE_HEIGHT else ShareCard.LYRICS_ZONE_HEIGHT
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            Box(Modifier.align(Alignment.TopCenter)
                                .padding(top = maxHeight * zoneTop)
                                .height(maxHeight * zoneHeight).fillMaxWidth(),
                                contentAlignment = Alignment.Center) {
                                if (lyricLines.isNotEmpty()) {
                                    AnimatedStoryLyrics(lyricLines, snippetStartMs + previewElapsed,
                                        fontScale = (previewW / 360.dp).coerceIn(0.75f, 1.15f),
                                        translations = shownTranslations)
                                } else if (lyric.isNotBlank()) {
                                    StaticStoryLyrics(lyric, shownStaticTranslation,
                                        fontScale = (previewW / 360.dp).coerceIn(0.75f, 1.15f))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            // ── Todas las opciones en un mismo apartado (beta.55), filas
            // limpias con aire sobre el fondo del tema: estilos, toggles
            // con icono (letra / traducción / video solo si hay) y el
            // fragmento. Sin pestañas, sin amontonar.
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "cristal" to R.string.share_card_style_glass,
                    "letra" to R.string.share_card_style_lyrics,
                    "minimal" to R.string.share_card_style_minimal,
                    "portada" to R.string.share_card_style_cover,
                ).forEach { (key, label) ->
                    val enabled = key != "letra" || lyricsAvailable
                    Box(Modifier.weight(1f).alpha(if (enabled) 1f else 0.35f),
                        contentAlignment = Alignment.Center) {
                        StoryEditorChip(stringResource(label), effectiveStyleKey == key,
                            Modifier.fillMaxWidth()) {
                            if (enabled) {
                                cardStyleKey = key
                                context.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE)
                                    .edit().putString("share_card_style", key).apply()
                            } else {
                                // Tocar lo atenuado explica (beta.63): antes
                                // no pasaba nada y parecía congelado.
                                error = context.getString(
                                    if (hasLyrics == null) R.string.stories_searching_lyrics
                                    else R.string.stories_no_synced_lyrics)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Letra: solo aplica en Portada con letra sincronizada.
                val lyricSwitchApplies = effectiveStyleKey == "portada" && lyricsAvailable
                StoryIconToggleButton(Icons.Rounded.Lyrics,
                    stringResource(R.string.stories_show_lyric),
                    checked = showLyricPortada, enabled = lyricSwitchApplies,
                    onDisabledClick = {
                        error = context.getString(
                            if (hasLyrics == null) R.string.stories_searching_lyrics
                            else R.string.stories_no_synced_lyrics)
                    }) {
                    showLyricPortada = it
                }
                val translateApplies = lyricsAvailable && !translationUnavailable
                StoryIconToggleButton(Icons.Rounded.Translate,
                    stringResource(R.string.stories_translate_lyric),
                    checked = translateLyric, enabled = translateApplies,
                    onDisabledClick = {
                        error = context.getString(
                            if (hasLyrics == null) R.string.stories_searching_lyrics
                            else R.string.stories_no_synced_lyrics)
                    }) {
                    translateLyric = it
                    StoryTranslatePref.save(context, it)
                }
                // In local export, only an explicit opt-out can skip a pending video.
                if (storyVideo != null || (downloadMode && videoStage != "sin-clip")) {
                    StoryIconToggleButton(Icons.Outlined.Videocam,
                        stringResource(R.string.stories_show_video),
                        checked = showVideoCover, enabled = true) {
                        showVideoCover = it
                    }
                } else {
                    Spacer(Modifier.width(72.dp).height(46.dp))
                }
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(46.dp).clip(CircleShape).background(storyAccentColor())
                    .clickable(enabled = totalMs > 0 && !exporting) {
                        if (previewing) {
                            previewing = false
                            preview.pause(manual = true)
                        } else {
                            val timing = PlaybackTiming("editor")
                            if (previewElapsed >= window.lenMs) {
                                previewElapsed = 0L
                                preview.seek(0L)
                            }
                            previewing = true
                            preview.begin(timing, previewElapsed)
                        }
                    }, contentAlignment = Alignment.Center) {
                    Icon(if (previewing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        stringResource(if (previewing) R.string.stories_pause_snippet
                            else R.string.stories_play_snippet),
                        tint = storyOnAccent(storyAccentColor()), modifier = Modifier.size(26.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.stories_drag_hint),
                    color = AppMuted, fontSize = 12.sp, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("%d:%02d".format(snippetStartMs / 60000, (snippetStartMs / 1000) % 60) + " · " +
                    stringResource(R.string.stories_snippet_seconds_decimal,
                        java.lang.String.format(java.util.Locale.getDefault(), "%.1f", snippetLenMs / 1000f)),
                    color = AppMuted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(6.dp))
            if (totalMs > 0) {
                StoryWaveform(target.uri + target.title, totalMs, window,
                    snippetStartMs + previewElapsed,
                    onWindow = { window = it })
            } else {
                Text(stringResource(R.string.stories_duration_unknown),
                    color = AppMuted, fontSize = 13.sp)
            }
            if (error.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(error, color = Color(0xFFFF6B6B), fontSize = 13.sp, maxLines = 2)
            }
            Spacer(Modifier.height(10.dp))
            if (downloadMode) {
                if (exporting) {
                    LinearProgressIndicator(
                        progress = { exportProgress },
                        color = storyAccentColor(),
                        trackColor = Color.White.copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth().height(6.dp)
                            .clip(RoundedCornerShape(50)),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.stories_downloading) + " " +
                            "${(exportProgress * 100).toInt()}%",
                            color = AppMuted, fontSize = 13.sp,
                            modifier = Modifier.weight(1f))
                        TextButton(onClick = { exportJob?.cancel() }) {
                            Text(stringResource(R.string.stories_cancel),
                                color = storyAccentColor(), fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Button(onClick = {
                    if (exporting || totalMs <= 0 || videoPending || editorEpoch != ProfileCache.epoch) return@Button
                    previewing = false
                    preview.pause(manual = true)
                    exporting = true
                    exportProgress = 0f
                    error = ""
                    exportJob = editorScope.launch {
                        try {
                            StoryVideoExport.export(context, StoryVideoExport.Request(
                                target = target,
                                styleKey = effectiveStyleKey,
                                card = previewCard,
                                showLyric = showLyric,
                                lyricLines = if (showLyric) lyricLines else emptyList(),
                                staticLyric = if (showLyric) lyric else "",
                                translations = if (showLyric) shownTranslations else emptyList(),
                                staticTranslation = if (showLyric) shownStaticTranslation else null,
                                snippetStartMs = snippetStartMs,
                                snippetLenMs = snippetLenMs,
                                totalMs = totalMs,
                                video = if (showVideo) checkNotNull(storyVideo) else null,
                                audioSource = preview.source?.takeUnless { preview.engine?.failed == true },
                                accentArgb = storyAccentColor().toArgb(),
                                lyricFace = exportFonts.first, translationFace = exportFonts.second,
                            )) { p -> exportProgress = p }
                            toast(context, downloadedText)
                            onDone()
                        } catch (_: kotlinx.coroutines.CancellationException) {
                            // Cancelado: sin archivo en la galería.
                        } catch (_: Exception) {
                            error = downloadFailedText
                        } finally {
                            exporting = false
                        }
                    }
                }, enabled = !exporting && totalMs > 0 && !videoPending,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = storyAccentColor(), contentColor = storyOnAccent(storyAccentColor())),
                    modifier = Modifier.fillMaxWidth().height(50.dp)) {
                    Text(stringResource(when {
                        !videoPending -> R.string.stories_download_button
                        videoStage == "ahorro-datos" -> R.string.stories_video_data_saver
                        videoStage == "agotado" -> R.string.stories_video_unavailable
                        else -> R.string.stories_video_searching
                    }),
                        color = storyOnAccent(storyAccentColor()),
                        fontWeight = FontWeight.Bold)
                }
            } else {
                Button(onClick = {
                    if (!accountReady) { error = accountError; return@Button }
                    if (audience == "selected" && selected.size > 100) { error = selectedMax; return@Button }
                    val body = JSONObject().put("audience", audience)
                        .put("song", JSONObject()
                            .put("id", target.uri).put("title", target.title)
                            .put("artist", target.subtitle).put("album", target.album)
                            // Solo portada HTTPS: una ruta local nunca se envía.
                            .put("coverUrl", target.coverUri.takeIf { it.startsWith("https://") } ?: "")
                            .put("durationMs", totalMs))
                        .put("cardStyle", effectiveStyleKey)
                        .put("snippetStartMs", snippetStartMs)
                        .put("snippetDurationMs", snippetLenMs)
                        .put("showLyric", showLyric)
                        .put("showVideo", showVideo)
                        .put("showTranslated", showLyric && translateLyric)
                    if (showLyric) {
                        val line = lyricLines.lastOrNull { it.timeMs <= snippetStartMs }?.text
                            ?: lyric.takeIf { it.isNotBlank() }
                        if (!line.isNullOrBlank()) body.put("lyric", line)
                    }
                    if (audience == "selected") body.put("selectedUserIds", JSONArray(selected.toList()))
                    // Sube con progreso en el anillo (encolada si ya hay otra: no se
                    // pierde); el editor se cierra ya.
                    val publishHash = pinnedHash ?: return@Button
                    if (editorEpoch != ProfileCache.epoch) return@Button
                    // Fuente ya resuelta del editor, capturada YA: al cerrar
                    // el editor release() la pone en null. Sirve pa recortar
                    // el fragmento que se sube con la historia (beta.81); si
                    // aún no hay, el bloque resuelve con tope o publica sin
                    // fragmento. Publicar nunca espera al audio.
                    val publishSource = preview.source?.takeUnless { preview.engine?.failed == true }
                    StoriesUpload.start(
                        block = {
                            fun checkOwner() {
                                if (editorEpoch != ProfileCache.epoch || ProfileCache.id?.let(StorySession::hash) != publishHash)
                                    throw StoriesApi.ApiError(context.getString(R.string.stories_identity_error))
                            }
                            suspend fun send(): JSONObject {
                                checkOwner()
                                if (StoriesStore.currentHash(context) != publishHash)
                                    StoriesApi.ensureAccount(context)
                                checkOwner()
                                val token = StoriesStore.tokenFor(context, publishHash)?.takeIf { it.isNotBlank() }
                                    ?: throw StoriesApi.ApiError(context.getString(R.string.stories_session_error))
                                return StoriesApi.call(context, "POST", "/v1/stories", body, tokenOverride = token)
                            }
                            val created = try { send() }
                            catch (e: StoriesApi.ApiError) {
                                if (e.status != 401 || e.code != "unauthorized") throw e
                                checkOwner()
                                StoriesApi.ensureAccount(context, force = true)
                                send()
                            }
                            StoriesCache.invalidateFeed()
                            // Fragmento AAC recortado (beta.81): quien la vea
                            // suena directo sin resolver la canción. Va tras
                            // el POST, dentro de la cola con su progreso, con
                            // tope pa no colgarla; cualquier fallo (sin
                            // fuente, recorte, subida, cambio de cuenta) se
                            // traga en silencio y la historia queda publicada
                            // igual, resolviendo al ver como antes.
                            try {
                                kotlinx.coroutines.withTimeoutOrNull(60_000L) {
                                    val storyId = StoriesApi.createdStoryId(created)
                                        ?: return@withTimeoutOrNull
                                    checkOwner()
                                    val tmp = java.io.File(context.cacheDir,
                                        "story-fragment-${System.nanoTime()}.m4a")
                                    try {
                                        StoryVideoExport.exportFragmentAudio(context, target,
                                            snippetStartMs, snippetLenMs, totalMs,
                                            publishSource, tmp)
                                        checkOwner()
                                        StoriesApi.uploadFragment(context, storyId, tmp, publishHash)
                                    } finally {
                                        runCatching { tmp.delete() }
                                    }
                                }
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                // Solo se propaga si la cola entera se canceló;
                                // el tope del fragmento no tumba la publicación.
                                val job = kotlinx.coroutines.currentCoroutineContext()[
                                    kotlinx.coroutines.Job]
                                if (job?.isActive != true) throw e
                            } catch (_: Exception) {
                                // Sin fragmento: el visor resuelve la canción.
                            }
                        },
                        onDone = { toast(context, published) },
                        onError = { msg -> StoryNotice.show(msg.lineSequence().take(2).joinToString(" ").ifBlank { uploadFailed }, error = true) },
                    )
                    onDone()
                }, enabled = accountReady && (audience != "selected" || selected.isNotEmpty()),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = storyAccentColor(), contentColor = storyOnAccent(storyAccentColor()),
                        disabledContainerColor = storyButtonSurface(),
                        disabledContentColor = AppMuted),
                    modifier = Modifier.fillMaxWidth().height(50.dp)) {
                    Text(stringResource(R.string.stories_publish_button),
                        fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

/** Fuente de la app en Historias (nombres bajo las burbujas y buscadores):
 * la misma de Inicio y del buscador principal (Inter en inmersivo, Manrope
 * en clásico; la del sistema solo si así está en Ajustes). */
@Composable
private fun storyAppFont() = if (isImmersive())
    com.music.spotui.ui.look.ImmersiveSans else com.music.spotui.ui.theme.AppSans

/** Ring row for Home (both looks): solo yo + amigos (públicas de desconocidos
 *  solo en su perfil). Caché en memoria: scroll/recomposición no recarga ni parpadea. */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun StoriesRow() {
    // Sonet Pruebas: no Historias feed/account at all (editor stays local).
    if (app.myspoti.engine.BuildConfig.PRUEBAS) return
    val id = ProfileCache.id
    val epoch = ProfileCache.epoch
    key(epoch, id) { ProfileStoriesRow(id.orEmpty(), epoch) }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun ProfileStoriesRow(profileKey: String, epoch: Long) {
    val context = LocalContext.current
    val cached = StoriesCache.matches(profileKey) && StoriesStore.currentHash(context) != null
    // Beta.80: pintura inmediata desde disco (cuenta + feed de ESTA cuenta)
    // mientras la sesión se confirma y el feed fresco llega en segundo plano.
    val diskHash = profileKey.takeIf { it.isNotBlank() }?.let { StorySession.hash(it) }
    var account by remember { mutableStateOf(
        if (cached) StoriesCache.account
        else StoriesStore.user(context) ?: diskHash?.let { StoriesStore.account(context, it) }) }
    var stories by remember { mutableStateOf(
        if (cached) StoriesCache.stories
        else diskHash?.let { StoriesStore.loadFeed(context, it) } ?: emptyList()) }
    val photo = StorySession.avatar(profileKey, ProfileCache.imageUrl,
        profileKey.takeIf { account != null }, account?.avatarUrl)
    val uploading = StoriesUpload.uploading && StoriesUpload.ownerEpoch == epoch
    var showRegister by remember { mutableStateOf(false) }
    var tappedAt by remember { mutableStateOf(0L) }
    var viewing by remember { mutableStateOf<Pair<List<List<StoryItem>>, Int>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    // Al volver a primer plano la fila se refresca sola (beta.77): aceptar una
    // solicitud o publicar desde otra cuenta se ve sin refresco manual. Con
    // guarda de 10 s y una sola petición en vuelo pa no martillar el servidor;
    // la lista vieja se queda pintada hasta que llega la nueva (sin parpadeo).
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, profileKey) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && profileKey.isNotBlank() && !loading &&
                System.currentTimeMillis() - StoriesCache.loadedAt > 10_000)
                reload++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    var showPicker by remember { mutableStateOf(false) }
    var publishTarget by remember { mutableStateOf<ShareTarget?>(null) }
    fun addStory() { showPicker = true }
    // Al terminar de subir, la fila se recarga sola y el anillo deja de girar.
    var wasUploading by remember { mutableStateOf(false) }
    LaunchedEffect(uploading) {
        if (uploading) wasUploading = true
        else if (wasUploading) { wasUploading = false; reload++ }
    }
    LaunchedEffect(profileKey, reload) {
        if (profileKey.isBlank()) {
            ProfileCache.ensure(context)
            return@LaunchedEffect
        }
        if (reload == 0 && cached && StoriesCache.fresh(profileKey)) return@LaunchedEffect
        val generation = reload
        loading = true
        try {
            account = StoriesApi.ensureAccount(context)
            app.myspoti.host.android.Logbook.log("stories audio: feed_account_ready")
            val fresh = try { StoriesApi.feed(context) } catch (e: StoriesApi.ApiError) {
                if (e.status != 401 || e.code != "unauthorized") throw e
                app.myspoti.host.android.Logbook.log("stories audio: feed_401")
                account = StoriesApi.ensureAccount(context, force = true)
                StoriesApi.feed(context)
            }
            if (!StorySession.usable(profileKey, ProfileCache.id, epoch, ProfileCache.epoch)) return@LaunchedEffect
            stories = fresh
            diskHash?.let { StoriesStore.saveFeed(context, it, fresh) }
            StoriesCache.account = account; StoriesCache.stories = fresh
            StoriesCache.loadedAt = System.currentTimeMillis(); StoriesCache.profileKey = profileKey
            StoriesCache.epoch = epoch
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) {
            // Beta.80: si aún no hay sesión verificada, lo pintado de disco
            // se queda; solo se limpia cuando la cuenta asegurada no existe.
            if (StoriesStore.currentHash(context) == null &&
                ProfileCache.verifiedId == profileKey && account == null) {
                stories = emptyList()
            }
        } finally { if (generation == reload) loading = false }
    }
    if (showRegister) StoriesRegisterSheet(
        onDone = { account = StoriesStore.user(context); showRegister = false; reload++ },
        onDismiss = { showRegister = false },
    )
    if (showPicker) StoriesSongPicker(
        onPick = { showPicker = false; publishTarget = it },
        onDismiss = { showPicker = false })
    publishTarget?.let { target ->
        StoriesPublishSheet(target,
            context.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE)
                .getString("share_card_style", "cristal") ?: "cristal", "",
            onDone = { publishTarget = null },
            onDismiss = { publishTarget = null })
    }
    viewing?.let { (groups, start) ->
        StoriesViewer(groups, start, openedAt = tappedAt, onClose = { viewing = null; reload++ })
    }
    val mine = stories.filter { it.mine }.sortedBy { it.createdAt }
    val otherGroups: List<List<StoryItem>> = remember(stories) {
        stories.filter { !it.mine }.groupBy { it.author.id }.values
            .map { g -> g.sortedBy { it.createdAt } }
            .sortedWith(compareByDescending<List<StoryItem>> { g -> g.any { !it.seen } })
    }
    // Precarga de audio al cargar/refrescar el feed (beta.79): de una en una
    // en orden de la fila, pa que al tocar suene al instante. Cede ante lo
    // urgente (StorySources.preload), una pasada por feed, sin UI ni
    // reintentos; con ahorro de datos activo no precarga.
    val binding by StoriesStore.binding.collectAsState()
    val sessionReady = diskHash != null && binding == (epoch to diskHash)
    val preloadIds = remember(stories) { stories.map { it.id to it.hasAudio } }
    val savingData = com.music.spotui.data.DataSaver.active
    LaunchedEffect(profileKey, preloadIds, sessionReady, savingData) {
        if (profileKey.isBlank() || stories.isEmpty() || savingData) return@LaunchedEffect
        // Fragmentos del servidor (beta.84): precachear el audio completo
        // en segundo plano, de una en una en orden de la fila, pa que al
        // abrir la historia suene al instante sin depender de la red.
        val fragments = (mine + otherGroups.flatten()).filter { it.hasAudio }
            .distinctBy { it.id }.take(24)
        if (fragments.isNotEmpty() && !sessionReady) return@LaunchedEffect
        for (story in fragments) {
            // Antes de crear el writer, incluso en la primera pasada. Al
            // reintentar, volver a leer el token de la sesión vigente.
            var attempts = 0
            do {
                while (true) {
                    if (com.music.spotui.data.DataSaver.active ||
                        !StorySession.usable(profileKey, ProfileCache.id, epoch, ProfileCache.epoch))
                        return@LaunchedEffect
                    if (!StorySources.urgentActive() && !StorySources.isViewing(story.id)) break
                    kotlinx.coroutines.delay(150)
                }
                val source = withContext(Dispatchers.IO) {
                    StoriesApi.fragmentSource(context, profileKey, story)
                } ?: break
                if (StorySources.precacheFragment(context, source, story.id)) break
            } while (++attempts < 4)
        }
        // Sin fragmento no hay atajo: resolver la oferta como en beta.79.
        val ordered = (mine + otherGroups.flatten()).filter { !it.hasAudio }
            .distinctBy { it.songId }.take(12)
        for (story in ordered) {
            if (com.music.spotui.data.DataSaver.active) return@LaunchedEffect
            if (!StorySession.usable(profileKey, ProfileCache.id, epoch, ProfileCache.epoch))
                return@LaunchedEffect
            StorySources.preload(context, profileKey, story.songId, story.title,
                story.artist, story.album, story.durationMs, story.coverUrl)
        }
    }
    if (StoriesUpload.ownerEpoch == epoch && StoriesUpload.failure.isNotBlank()) {
        Text(StoriesUpload.failure, color = Color(0xFFFF6B6B), fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 16.dp))
    }
    val allGroups: List<List<StoryItem>> = (if (mine.isNotEmpty()) listOf(mine) else emptyList()) + otherGroups
    LazyRow(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
    ) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp)) {
                // Caja fija con centro común: anillo, foto e indicador de
                // subida concéntricos en todos los estados (beta.40: el
                // indicador de 68 dp descentraba la burbuja de 64 dp).
                Box(Modifier.size(68.dp), contentAlignment = Alignment.Center) {
                    StoryRing(mine, Modifier.size(64.dp).clickable {
                        when {
                            account == null -> showRegister = true
                            mine.isNotEmpty() -> {
                                tappedAt = android.os.SystemClock.elapsedRealtime()
                                viewing = allGroups to 0
                            }
                            else -> addStory()
                        }
                    }) {
                        if (photo != null) GlideImage(model = photo,
                            contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape))
                        else if (account == null) Box(Modifier.fillMaxSize().clip(CircleShape)
                            .background(tone(0xFF2A2A2A)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Add, null, tint = storyAccentColor(), modifier = Modifier.size(28.dp))
                        }
                        else Box(Modifier.fillMaxSize().clip(CircleShape).background(tone(0xFF2A2A2A)),
                            contentAlignment = Alignment.Center) {
                            Text(account!!.label.take(1).uppercase(), color = AppText,
                                fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (uploading) {
                        CircularProgressIndicator(
                            progress = { StoriesUpload.progress },
                            color = if (StoriesUpload.failed) Color(0xFFFF6B6B) else storyAccentColor(),
                            trackColor = Color.White.copy(alpha = 0.25f),
                            strokeWidth = 4.dp,
                            modifier = Modifier.size(68.dp))
                    }
                    if ((account != null || photo != null) && !uploading) {
                        Box(Modifier.align(Alignment.BottomEnd).size(22.dp).clip(CircleShape)
                            .background(storyAccentColor()).border(2.dp, Color.Black, CircleShape)
                            .clickable { if (account == null) showRegister = true else addStory() }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Add, stringResource(R.string.stories_add_story),
                                tint = storyOnAccent(storyAccentColor()), modifier = Modifier.size(15.dp))
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    when {
                        uploading && StoriesUpload.failed ->
                            stringResource(R.string.stories_upload_failed)
                        uploading -> stringResource(R.string.stories_uploading)
                        account == null -> stringResource(R.string.stories_yours)
                        else -> account!!.label
                    },
                    color = AppMuted, fontSize = 11.sp, maxLines = 1,
                    fontFamily = storyAppFont(), fontWeight = FontWeight.Medium,
                    overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        items(otherGroups, key = { it.first().author.id }) { group ->
            val first = group.first()
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(72.dp).clickable {
                    tappedAt = android.os.SystemClock.elapsedRealtime()
                    viewing = allGroups to allGroups.indexOf(group).coerceAtLeast(0)
                }) {
                StoryRing(group, Modifier.size(64.dp)) {
                    if (first.author.avatarUrl.isNotBlank() || first.coverUrl.isNotBlank()) {
                        GlideImage(model = first.author.avatarUrl.ifBlank { first.coverUrl }, contentDescription = null,
                            contentScale = ContentScale.Crop, transition = CrossFade,
                            modifier = Modifier.fillMaxSize().clip(CircleShape))
                    } else {
                        Box(Modifier.fillMaxSize().clip(CircleShape).background(tone(0xFF2A2A2A)),
                            contentAlignment = Alignment.Center) {
                            Text(first.author.label.take(1).uppercase(), color = AppText, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(first.author.label, color = AppMuted, fontSize = 11.sp,
                    fontFamily = storyAppFont(), fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/** Visor IG pantalla completa: barra que se desliza sola, pausa al mantener,
 *  tap izq/der, siguiente story y siguiente usuario automático, audio fragmento,
 *  ojo de vistas con lista IG y píldora Escuchar. */
@OptIn(ExperimentalGlideComposeApi::class, ExperimentalMaterial3Api::class)
@Composable
fun StoriesViewer(groups: List<List<StoryItem>>, startGroup: Int,
                  openedAt: Long = android.os.SystemClock.elapsedRealtime(), onClose: () -> Unit) {
    val viewerEpoch = remember { ProfileCache.epoch }
    val viewerOwner = remember { ProfileCache.id }
    if (viewerEpoch != ProfileCache.epoch || viewerOwner != ProfileCache.id) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    var visitAt by remember { mutableStateOf(openedAt) }
    var visitKind by remember { mutableStateOf("viewer_open") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var groupIndex by remember { mutableIntStateOf(startGroup.coerceIn(0, (groups.size - 1).coerceAtLeast(0))) }
    var index by remember { mutableIntStateOf(0) }
    var deleted by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showViewers by remember { mutableStateOf(false) }
    var viewers by remember { mutableStateOf<List<StoryUser>>(emptyList()) }
    var profileOf by remember { mutableStateOf<String?>(null) }
    var paused by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val viewerLifecycle = storyHostLifecycle()
    var viewerResumed by remember(viewerLifecycle) {
        mutableStateOf(viewerLifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    // Sin puerta de foco de ventana (beta.87, igual que el editor en
    // beta.85): al abrir la historia luego luego de entrar a la app, el
    // Dialog podía no recibir foco y el visor quedaba mudo pa siempre,
    // sin que el watchdog pudiera reintentar; cerrar y reabrir lo
    // arreglaba. Basta el ciclo de vida reanudado.
    fun backgroundPaused() = !viewerResumed
    // Un solo avance monotónico pa barra y letra (StoryTimeline.step).
    var frame by remember { mutableStateOf(StoryTimeline.Frame()) }
    var exportingSlot by remember { mutableStateOf<StorySlot?>(null) }
    fun manuallyPaused() = exportingSlot != null || paused || showViewers || confirmDelete || profileOf != null || menuOpen
    val uiPaused = manuallyPaused() || backgroundPaused()
    var localViews by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    val list = remember(groups, groupIndex, deleted) {
        groups.getOrNull(groupIndex)?.filter { it.id !in deleted }.orEmpty()
    }
    val story = list.getOrNull(index)
    val totalMs = story?.snippetDurationMs?.coerceIn(1_000L, 60_000L) ?: 15_000L
    val elapsedMs = frame.elapsedMs
    val progress = (elapsedMs.toFloat() / totalMs).coerceIn(0f, 1f)
    val deletedText = stringResource(R.string.stories_deleted)
    val reportedText = stringResource(R.string.stories_reported)
    val blockedText = stringResource(R.string.stories_blocked)
    val profileKey = com.music.spotui.data.api.ProfileCache.id ?: ""

    // Only the visible story owns network work and a player.
    val slots = remember { mutableMapOf<String, StorySlot>() }
    // Una sola story audible: cada cambio avanza la generación y calla las demás.
    val audioGate = remember { StoryAudioGate() }
    var slotTick by remember { mutableIntStateOf(0) }
    slotTick // recomponer cuando se crean/descartan slots
    val slot = story?.let { slots[it.id] }
    var transferred by remember { mutableStateOf(false) }

    fun releaseSlots() {
        slots.values.forEach { it.release() }
        slots.clear()
    }
    fun silenceOthers(visibleId: String?) {
        slots.forEach { (id, slot) -> slot.setActive(id == visibleId) }
    }
    fun closeViewer() {
        story?.let { audioGate.deactivate(it.id) } ?: audioGate.advance()
        releaseSlots()
        onClose()
    }
    DisposableEffect(Unit) {
        onDispose { releaseSlots() }
    }

    fun next(automatic: Boolean = false) {
        if (transferred) return
        visitAt = android.os.SystemClock.elapsedRealtime()
        visitKind = if (automatic) "viewer_auto" else "viewer_next"
        // Reloj a cero ANTES de cambiar: la primera composición de la
        // historia nueva no debe heredar barra/letra de la anterior.
        frame = StoryTimeline.Frame()
        silenceOthers(null)
        when {
            index < list.lastIndex -> index++
            groupIndex < groups.lastIndex -> { groupIndex++; index = 0 }
            else -> closeViewer()
        }
    }
    fun prev() {
        if (transferred) return
        visitAt = android.os.SystemClock.elapsedRealtime()
        visitKind = "viewer_prev"
        frame = StoryTimeline.Frame()
        silenceOthers(null)
        when {
            index > 0 -> index--
            groupIndex > 0 -> { groupIndex--; index = (groups[groupIndex].size - 1).coerceAtLeast(0) }
            else -> closeViewer()
        }
    }

    // Abrir una historia y su bucle en UN solo efecto: activar, preparar y
    // reproducir en secuencia, sin depender del orden en que Compose lance
    // dos efectos con la misma clave (beta.37: el bucle podía capturar la
    // generación vieja, morir al primer tick y dejar la story muda).
    val visibleNow = androidx.compose.runtime.rememberUpdatedState(story?.id)
    LaunchedEffect(story?.id) {
        val current = story ?: return@LaunchedEffect
        val trace = PlaybackTiming(visitKind, visitAt)
        trace.mark(when {
            !current.hasAudio -> "open_no_clip"
            profileKey.isBlank() -> "open_blank"
            ProfileCache.verifiedId != profileKey -> "open_unverified"
            StoriesStore.currentHash(context) == null -> "open_unbound"
            else -> "open_bound"
        })
        val gen = audioGate.activate(current.id)
        silenceOthers(current.id)
        frame = StoryTimeline.Frame()
        slots.keys.filter { it != current.id }.forEach { slots.remove(it)?.release() }
        val selected = slots.getOrPut(current.id) { StorySlot(current) }
        selected.activate(context, scope, profileKey, backgroundPaused(), trace, viewerEpoch) {
            StoryTimeline.viewerAllows(audioGate.isCurrent(gen, current.id, visibleNow.value),
                manuallyPaused(), backgroundPaused(), audioGate.suspended)
        }
        slotTick++
        val audio = selected.playback ?: return@LaunchedEffect
        scope.launch {
            runCatching {
                StoriesApi.call(context, "POST", "/v1/stories/${current.id}/view")
                if (current.mine) {
                    val json = StoriesApi.call(context, "GET", "/v1/stories/${current.id}/viewers")
                    val arr = json.optJSONArray("viewers") ?: JSONArray()
                    localViews = localViews + (current.id to
                        if (json.isNull("total")) arr.length() else json.optInt("total", arr.length()))
                }
            }
        }
        // Barra, letra y audio de la misma posición real, sin regresos ni
        // doble carga: sonando manda el motor; cargando/pausado se congela;
        // solo tras agotar el vigilante se permite el reloj silencioso.
        val total = current.snippetDurationMs.coerceIn(1_000L, 60_000L)
        var lastTick = android.os.SystemClock.uptimeMillis()
        var lastBlock = ""
        while (true) {
            kotlinx.coroutines.delay(50)
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastTick >= 300L) trace.mark("tick_gap_300")
            val delta = (now - lastTick).coerceIn(0L, 250L)
            lastTick = now
            // Bucle de una story que ya no se ve: calla y muere, no arranca nada.
            if (!audioGate.isCurrent(gen, current.id, visibleNow.value)) {
                trace.mark("gate_stale_exit")
                slots[current.id]?.silence()
                break
            }
            val block = when {
                manuallyPaused() -> "gate_manual"
                backgroundPaused() -> "gate_background"
                audioGate.suspended -> "gate_suspended"
                else -> ""
            }
            if (block != lastBlock) {
                trace.mark(block.ifEmpty { "gate_resumed" })
                lastBlock = block
            }
            if (block.isNotEmpty()) {
                selected.silence()
                continue
            }
            val audioElapsed = if (audio.exhausted) null else audio.tick()
            frame = StoryTimeline.step(
                frame = frame,
                totalMs = total,
                paused = false,
                audioElapsedMs = audioElapsed,
                audioEnded = audio.engine?.ended == true,
                silentDeltaMs = delta,
                waitedMs = if (audio.exhausted) StoryTimeline.SILENT_AFTER_MS else 0L,
            )
            if (frame.finished) {
                next(automatic = true)
                break
            }
        }
    }

    LaunchedEffect(uiPaused) {
        if (uiPaused) slots.values.forEach { it.silence() }
        else audioGate.visibleId?.let { slots[it]?.playIfAllowed() }
    }

    fun syncViewerPause() {
        val blocked = backgroundPaused()
        audioGate.setSuspended(blocked)
        slots.values.forEach {
            it.setSuspended(blocked)
            if (blocked) it.playback?.yieldWindow()
        }
        if (!blocked) audioGate.visibleId?.let { slots[it]?.playIfAllowed() }
    }
    DisposableEffect(viewerLifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            viewerResumed = viewerLifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            syncViewerPause()
        }
        viewerLifecycle.addObserver(observer)
        onDispose { viewerLifecycle.removeObserver(observer) }
    }

    // El cristal de las hojas que salen del visor (perfil, etc.) debe
    // reflejar la historia, no la página de atrás (el menú): el visor se
    // graba a sí mismo y esa grabación sustituye a la de la página, igual
    // que hace el reproductor con sus hojas.
    val outerGlass = LocalImmersiveBackdrop.current
    val outerFrost = LocalImmersiveFrostPage.current
    val viewerPage = if (outerGlass != null || outerFrost != null) rememberLayerBackdrop() else null
    Dialog(onDismissRequest = { closeViewer() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // Fondo del visor (beta.76): sigue el tema activo y el AMOLED
        // (storyPageColor: negro puro con AMOLED, fondo del look sin él).
        Box(Modifier.fillMaxSize().background(storyPageColor())
            .then(if (viewerPage != null) Modifier.layerBackdrop(viewerPage) else Modifier)) {
            // Fondo difuminado de la propia tarjeta: rellena sin zoom-crop;
            // la tarjeta en primer plano conserva el encuadre de la preview.
            slot?.card?.let { bg ->
                Image(bg.asImageBitmap(), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                        .blur(28.dp))
                Box(Modifier.fillMaxSize().background(storyPageColor().copy(alpha = 0.55f)))
            }
            if (story == null) {
                LaunchedEffect(Unit) { closeViewer() }
            } else {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        list.forEachIndexed { i, segment ->
                            // Línea de avance animada (beta.40): el segmento
                            // activo interpola suave entre ticks del reloj
                            // real del audio, sin saltos; al pausar se queda
                            // exacto y al cambiar de historia no parpadea
                            // (cada segmento nace con su historia).
                            val segmentModifier = Modifier.weight(1f).height(3.dp)
                            key(segment.id) {
                                val fill = when { i < index -> 1f; i == index -> progress; else -> 0f }
                                val animated = remember { Animatable(fill) }
                                LaunchedEffect(fill) {
                                    if (fill == 0f || fill == 1f) animated.snapTo(fill)
                                    else animated.animateTo(fill, tween(90, easing = LinearEasing))
                                }
                                Canvas(segmentModifier) {
                                    val radius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
                                    drawRoundRect(Color.White.copy(alpha = 0.35f),
                                        size = size, cornerRadius = radius)
                                    val shown = animated.value
                                    if (shown > 0f) drawRoundRect(Color.White,
                                        size = androidx.compose.ui.geometry.Size(
                                            maxOf(size.width * shown, size.height), size.height),
                                        cornerRadius = radius)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clickable { profileOf = story.author.username }) {
                            StoryAvatar(story.author, 38.dp)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(story.author.label, color = Color.White,
                                    fontWeight = FontWeight.Bold, fontSize = 15.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable { profileOf = story.author.username })
                                Spacer(Modifier.width(8.dp))
                                Text(storyRelativeTime(story.createdAt),
                                    color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
                            }
                            Text(story.title + " · " + story.artist,
                                color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Outlined.MoreVert, null, tint = Color.White)
                        }
                        if (menuOpen) StoryOptionsSheet(
                            mine = story.mine,
                            canSave = slot != null && exportingSlot == null,
                            onDismiss = { menuOpen = false },
                            onSave = {
                                menuOpen = false
                                if (slot != null && slot.story.mine && slot.active && exportingSlot == null) {
                                    slot.silence()
                                    exportingSlot = slot
                                }
                            },
                            onDelete = { menuOpen = false; confirmDelete = true },
                            onReport = {
                                menuOpen = false
                                scope.launch {
                                    runCatching {
                                        StoriesApi.call(context, "POST", "/v1/reports",
                                            JSONObject().put("storyId", story.id).put("reason", "inappropriate"))
                                    }.onSuccess { toast(context, reportedText) }
                                }
                            },
                            onBlock = {
                                menuOpen = false
                                scope.launch {
                                    runCatching {
                                        StoriesApi.call(context, "POST", "/v1/blocks/${story.author.id}")
                                    }.onSuccess { toast(context, blockedText); closeViewer() }
                                }
                            },
                        )
                        IconButton(onClick = { closeViewer() }) { Icon(Icons.Outlined.Close, null, tint = Color.White) }
                    }
                    // Tarjeta 9:16 en su zona, sin recorte: cabecera arriba,
                    // letra solo en su zona, video en el rect de portada.
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()
                        .padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        val cardW = minOf(maxWidth, maxHeight * 9f / 16f)
                        Box(Modifier.width(cardW).aspectRatio(9f / 16f)
                            .clip(RoundedCornerShape(18.dp)).background(Color(0xFF141414))) {
                            val bmp = slot?.card
                            key("card-" + story.id) {
                            if (bmp != null) {
                                Image(bmp.asImageBitmap(), null,
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize().zIndex(1f))
                            } else {
                                Column(Modifier.align(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = storyAccentColor())
                                    Spacer(Modifier.height(12.dp))
                                    Text(stringResource(R.string.stories_loading),
                                        color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                                }
                            }
                            }
                            // Con video pedido y aún sin resolver, cubierta
                            // oscura sobre la portada (beta.53): jamás se
                            // ve la imagen estática ni un fotograma.
                            if (story.showVideo && slot?.storyVideo == null &&
                                slot?.videoUnavailable != true) {
                                Box(Modifier.fillMaxSize().zIndex(2f)) {
                                    StoryVideoPlaceholder(story.cardStyle, story.title,
                                        story.artist, story.durationMs)
                                }
                            }
                            if (story.showVideo) slot?.storyVideo?.let { video ->
                                key("video-" + story.id) {
                                    Box(Modifier.fillMaxSize().zIndex(3f)) {
                                        StoryCardVideoOverlay(video, story.cardStyle,
                                            story.title, story.artist, story.durationMs,
                                            songPositionMs = story.snippetStartMs + elapsedMs,
                                            playing = !uiPaused && (slot?.playback?.advancing == true || frame.silent))
                                    }
                                }
                            }
                            key("text-" + story.id) {
                            Box(Modifier.fillMaxSize().zIndex(4f)) {
                            if (story.cardStyle == "portada")
                                StoryCardTitleOverlay(story.title, story.artist)
                            // Barra de la canción en vivo, misma posición
                            // real que la letra y el audio (beta.41).
                            if (bmp != null) StoryCardProgressOverlay(
                                story.cardStyle, story.title, story.artist,
                                if (story.durationMs > 0) story.durationMs
                                else story.snippetStartMs + totalMs,
                                story.snippetStartMs + elapsedMs,
                            )
                            val showsLyrics = story.cardStyle == "letra" ||
                                (story.cardStyle == "portada" && story.showLyric)
                            if (showsLyrics) {
                                val zoneTop = if (story.cardStyle == "portada")
                                    ShareCard.COVER_ZONE_TOP else ShareCard.LYRICS_ZONE_TOP
                                val zoneHeight = if (story.cardStyle == "portada")
                                    ShareCard.COVER_ZONE_HEIGHT else ShareCard.LYRICS_ZONE_HEIGHT
                                BoxWithConstraints(Modifier.fillMaxSize()) {
                                    Box(Modifier.align(Alignment.TopCenter)
                                        .padding(top = maxHeight * zoneTop)
                                        .height(maxHeight * zoneHeight).fillMaxWidth(),
                                        contentAlignment = Alignment.Center) {
                                        val lyricLines = slot?.lyrics.orEmpty()
                                        if (lyricLines.isNotEmpty()) {
                                            AnimatedStoryLyrics(lyricLines,
                                                story.snippetStartMs + elapsedMs,
                                                fontScale = (cardW / 360.dp).coerceIn(0.75f, 1.15f),
                                                translations = slot?.translations.orEmpty())
                                        } else if (story.lyric.isNotBlank()) {
                                            StaticStoryLyrics(story.lyric,
                                                slot?.staticTranslation,
                                                fontScale = (cardW / 360.dp).coerceIn(0.75f, 1.15f))
                                        }
                                    }
                                }
                            }
                            }
                            }
                        }
                    }
                    // Abajo: ojo + vistas (mía) y botón Escuchar. Sin reacciones (beta.40).
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (story.mine) {
                            Row(Modifier.clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.5f))
                                .clickable {
                                    scope.launch {
                                        runCatching {
                                            val json = StoriesApi.call(context, "GET", "/v1/stories/${story.id}/viewers")
                                            val arr = json.optJSONArray("viewers") ?: JSONArray()
                                            viewers = (0 until arr.length()).map {
                                                StoriesApi.parseUser(
                                                    arr.getJSONObject(it).getJSONObject("user"))
                                            }
                                            localViews = localViews + (story.id to
                                                if (json.isNull("total")) viewers.size
                                                else json.optInt("total", viewers.size))
                                        }
                                        showViewers = true
                                    }
                                }.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Visibility, null, tint = Color.White,
                                    modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("${localViews[story.id] ?: story.viewCount}", color = Color.White,
                                    fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                            Spacer(Modifier.width(10.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        if (story.songId.isNotBlank()) {
                            // Escuchar limpio: botón circular del tema, nada tapado ni cortado.
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(46.dp).clip(CircleShape).background(storyAccentColor())
                                    .clickable {
                                        // Única transferencia al reproductor principal:
                                        // primero se cierran los motores de Stories y
                                        // el bloqueo evita el doble toque.
                                        if (transferred) return@clickable
                                        transferred = true
                                        val atMs = story.snippetStartMs + elapsedMs
                                        releaseSlots()
                                        com.music.spotui.di.SongPlayer.playSong(story.songId,
                                            alone = true, positionMs = atMs)
                                        onClose()
                                    }, contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.PlayArrow,
                                        stringResource(R.string.stories_listen),
                                        tint = storyOnAccent(storyAccentColor()), modifier = Modifier.size(24.dp))
                                }
                                Text(stringResource(R.string.stories_listen),
                                    color = Color.White, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
            // Tap izq/der + mantener pausado, ENCIMA de la tarjeta y del
            // video (beta.48): antes iba debajo de la columna y la
            // superficie del video se quedaba con los toques; solo
            // navegaba tocando el fondo borroso. El relleno deja libres
            // cabecera (tres puntos, X) y la fila de abajo (ojo, Escuchar).
            if (story != null) {
                Row(Modifier.fillMaxSize().padding(top = 110.dp, bottom = 110.dp)) {
                    Box(Modifier.weight(1f).fillMaxHeight().pointerInput(story.id) {
                        detectTapGestures(onTap = { prev() }, onLongPress = {},
                            onPress = { paused = true; try { tryAwaitRelease() } finally { paused = false } })
                    })
                    Box(Modifier.weight(2f).fillMaxHeight().pointerInput(story.id) {
                        detectTapGestures(onTap = { next() }, onLongPress = {},
                            onPress = { paused = true; try { tryAwaitRelease() } finally { paused = false } })
                    })
                }
            }
            StoryNoticeHost()
        }
    }
    exportingSlot?.let { selected ->
        if (selected === slot && selected.story.mine) {
            PublishedStoryDownload(selected, onClose = { exportingSlot = null })
        } else LaunchedEffect(selected) { exportingSlot = null }
    }
    profileOf?.let { uname ->
        androidx.compose.runtime.CompositionLocalProvider(
            LocalImmersiveBackdrop provides outerGlass?.let { viewerPage },
            LocalImmersiveFrostPage provides outerFrost?.let { viewerPage },
        ) {
            StoriesProfileSheet(uname, onDismiss = { profileOf = null })
        }
    }
    if (confirmDelete && story != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.stories_delete_title)) },
            text = { Text(stringResource(R.string.stories_delete_hint)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        runCatching { StoriesApi.call(context, "DELETE", "/v1/stories/${story.id}") }
                            .onSuccess {
                                toast(context, deletedText)
                                deleted = deleted + story.id
                                if (list.size <= 1) {
                                    if (groupIndex < groups.lastIndex) { groupIndex++; index = 0; silenceOthers(null) } else closeViewer()
                                } else index = index.coerceAtMost(list.size - 2)
                            }
                    }
                }) { Text(stringResource(R.string.stories_delete), color = Color(0xFFFF6B6B), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.stories_cancel)) }
            },
        )
    }
    if (showViewers && story != null) {
        // Lista estilo IG: foto, nombre y @; scroll pa muchas personas.
        // Beta.72: hoja modal como las demás de la app (sube al abrir,
        // baja al cerrar y se arrastra), no el diálogo fijo de antes.
        // La pausa junta ya la da showViewers en manuallyPaused y al
        // cerrar reanuda sola si estaba sonando.
        ModalBottomSheet(onDismissRequest = { showViewers = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = storyPageColor()) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(0.72f)
                .navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Visibility, null, tint = AppText, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.stories_viewers) + " · " +
                        (localViews[story.id] ?: viewers.size),
                        color = AppText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                if (viewers.isEmpty()) {
                    Text(stringResource(R.string.stories_no_viewers), color = AppMuted, fontSize = 14.sp)
                } else {
                    LazyColumn(Modifier.fillMaxWidth()) {
                        items(viewers) { u ->
                            Row(Modifier.fillMaxWidth()
                                .clickable { showViewers = false; profileOf = u.username }
                                .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                StoryAvatar(u, 46.dp); Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(u.label, color = AppText, fontWeight = FontWeight.Bold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(u.handle, color = AppMuted, fontSize = 13.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Resolver las mismas fuentes que usa el visor antes de entrar en el hilo de GL. */
@Composable
private fun storyExportFonts(): Pair<android.graphics.Typeface?, android.graphics.Typeface?> {
    val family = if (isImmersive()) com.music.spotui.ui.look.ImmersiveDisplay
        else com.music.spotui.ui.theme.AppSans
    val resolver = androidx.compose.ui.platform.LocalFontFamilyResolver.current
    val main = resolver.resolve(family, FontWeight.ExtraBold).value as? android.graphics.Typeface
    val translation = resolver.resolve(family, FontWeight.Medium).value as? android.graphics.Typeface
    return main to translation
}

/** El diálogo mantiene en pausa el visor y conserva el fragmento publicado completo. */
@Composable
private fun PublishedStoryDownload(slot: StorySlot, onClose: () -> Unit) {
    val context = LocalContext.current
    val epoch = remember(slot) { ProfileCache.epoch }
    var progress by remember(slot) { mutableStateOf(0f) }
    var saving by remember(slot) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val fonts = storyExportFonts()
    LaunchedEffect(slot, ProfileCache.epoch) {
        saving = coroutineContext[kotlinx.coroutines.Job]
        if (epoch != ProfileCache.epoch || !slot.story.mine) {
            onClose()
            return@LaunchedEffect
        }
        try {
            val request = exportStage("published-request") {
                val item = slot.story
                val visibleVideo = slot.storyVideo
                val base = slot.exportRequest(storyAccentColor().toArgb())
                val video = if (!item.showVideo) null else {
                    visibleVideo ?: slot.storyVideo ?: base.video ?: StoryCoverVideos.lookup(
                        StorySources.trackIdOf(item.songId), item.title, item.artist,
                        item.durationMs, freshCanvas = true,
                    ).video ?: throw java.io.IOException("published cover unavailable")
                }
                check(epoch == ProfileCache.epoch)
                base.copy(
                    video = video,
                    totalMs = item.durationMs.takeIf { it > 0L } ?: (base.snippetStartMs + base.snippetLenMs),
                    lyricFace = fonts.first, translationFace = fonts.second,
                )
            }
            // Fragmento del servidor a calidad de guardado (beta.83): si está,
            // guardar se salta resolver/decodificar/codificar. Si algo falla
            // con él, se reintenta una vez por el camino completo.
            val fragment = kotlinx.coroutines.withTimeoutOrNull(30_000L) {
                StoriesApi.downloadFragment(context, slot.story)
            }
            try {
                try {
                    StoryVideoExport.export(context,
                        if (fragment != null) request.copy(fragmentFile = fragment)
                        else request) { progress = it }
                } catch (e: Exception) {
                    if (fragment == null) throw e
                    coroutineContext.ensureActive()
                    logStoryFailure("published-save-fragment", e)
                    progress = 0f
                    StoryVideoExport.export(context, request) { progress = it }
                }
            } finally {
                fragment?.let { runCatching { it.delete() } }
            }
            StoryNotice.show(context.getString(R.string.stories_video_downloaded))
        } catch (e: Exception) {
            // Cancelar el diálogo sí retira esta tarea. Un timeout interno de una
            // fuente no debe dejar la ventana abierta indefinidamente.
            coroutineContext.ensureActive()
            logStoryFailure("published-save", e)
            StoryNotice.show(context.getString(R.string.stories_download_failed), error = true)
        }
        onClose()
    }
    StorySaveDialog(progress) {
        saving?.cancel()
        onClose()
    }
}

/**
 * Ventanita «Guardar historia» (beta.61): diseño propio con el tema
 * activo (AMOLED negro si lo tiene), barra redondeada con el acento,
 * porcentaje y Cancelar como botón de biblioteca. Nada del diálogo
 * gris de Android viejo.
 */
@Composable
private fun StorySaveDialog(progress: Float, onCancel: () -> Unit) {
    val accent = storyAccentColor()
    val shown by androidx.compose.animation.core.animateFloatAsState(
        progress.coerceIn(0f, 1f), tween(100, easing = LinearEasing), label = "saveProgress")
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(storyPageColor())
                .padding(horizontal = 22.dp, vertical = 20.dp),
        ) {
            Text(stringResource(R.string.stories_download_video), color = AppText,
                fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.stories_downloading), color = AppMuted,
                    fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("${(progress.coerceIn(0f, 1f) * 100).toInt()}%", color = accent,
                    fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { shown },
                color = accent,
                trackColor = storyButtonSurface(),
                modifier = Modifier.fillMaxWidth().height(8.dp)
                    .clip(RoundedCornerShape(50)),
            )
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier.fillMaxWidth().height(46.dp).clip(storyButtonShape())
                    .background(storyButtonSurface())
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.stories_cancel), color = accent,
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
