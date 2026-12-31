package com.music.spotui.data.api

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.myspoti.api.UserProfile
import app.myspoti.api.best
import app.myspoti.host.android.MyspotiRuntime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

/** The signed-in profile (name, avatar, user id), fetched once per session. Compose state. */
object ProfileCache {
    private data class Snapshot(val generation: Long, val id: String? = null,
                                val name: String? = null, val imageUrl: String? = null,
                                val verified: Boolean = false)
    private var state by mutableStateOf(Snapshot(0))
    val id get() = state.id
    val name get() = state.name
    val imageUrl get() = state.imageUrl
    val epoch get() = state.generation
    /** Id confirmado por Spotify en esta sesión (no el restaurado de disco). */
    val verifiedId get() = state.id?.takeIf { state.verified }
    // Perfiles ya vistos (beta.67): al volver al perfil se pinta armado
    // desde el primer fotograma, sin que botones/filas aparezcan después.
    private var profiles by mutableStateOf<Map<String, UserProfile>>(emptyMap())
    fun profile(userId: String): UserProfile? = profiles[userId]
    fun putProfile(userId: String, profile: UserProfile) { profiles = profiles + (userId to profile) }
    private var fetching: Long? = null

    /**
     * The account is no longer known: at sign-out, and when the session is lost without one
     * (SessionActions.sessionLost), when another account may sign in next. A profile still being
     * read is dropped, and read again for the session that follows.
     */
    @Synchronized fun clearSession(context: Context? = null) {
        state = Snapshot(epoch + 1)
        fetching = null
        profiles = emptyMap()
        context?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
    }

    private const val PREFS = "profile_cache"

    /** Pinta al instante el último perfil confirmado (beta.80): avatar,
     *  nombre e historias salen de disco mientras Spotify confirma la
     *  sesión en segundo plano. Solo pintura: [awaitId] y todo lo que
     *  actúa por cuenta sigue esperando el id verificado. Al cerrar
     *  sesión/cambiar de cuenta se borra (clearSession con contexto). */
    @Synchronized private fun restore(context: Context) {
        if (state.id != null) return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = p.getString("id", null)?.takeIf { it.isNotBlank() } ?: return
        state = Snapshot(epoch, id, p.getString("name", null),
            p.getString("image", null), verified = false)
    }

    @Synchronized fun ensure(context: Context) {
        restore(context.applicationContext)
        if (state.verified || fetching != null) return
        val requestGeneration = epoch
        fetching = requestGeneration
        MyspotiRuntime.scope.launch {
            try {
                // Con timeout: si ready/me nunca responden, fetching se
                // resetea en el finally y el próximo ensure reintenta
                // (antes quedaba pegado en true pa siempre).
                val ready = withTimeoutOrNull(20_000) { MyspotiRuntime.api.ready.first { it } }
                if (ready == null) return@launch
                val me = withTimeoutOrNull(15_000) {
                    runCatching { MyspotiRuntime.api.users.me() }.getOrNull()
                }
                // The session was lost meanwhile: this profile may be the account before, the next one's is read.
                if (epoch != requestGeneration) return@launch
                // No account (an anonymous token): nothing is kept, the next session's is read.
                if (me == null || me.username.isBlank()) return@launch
                synchronized(this@ProfileCache) {
                    if (epoch != requestGeneration) return@launch
                    state = Snapshot(requestGeneration, me.username, me.name,
                        me.images.best(160)?.url, verified = true)
                }
                context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString("id", me.username).putString("name", me.name)
                    .putString("image", imageUrl).apply()
                // The accounts kept on the phone: this profile's name and picture, under the opaque key
                // of its downloads (no id, no e-mail). The same account in another profile is one account.
                val key = com.music.spotui.data.offline.OfflineAccounts.keyOf(me.username)
                val host = MyspotiRuntime.host
                val profile = host.profile
                var duplicates = emptyList<String>()
                host.accounts.update { list ->
                    list.signedIn(profile, key, me.name, imageUrl, System.currentTimeMillis()).also { duplicates = it.second }.first
                }
                duplicates.forEach { host.removeProfile(it) }
                // Its listen history and its downloads are the ones shown (see OfflineAccounts).
                com.music.spotui.data.local.ListenHistory.claim(key)
                com.music.spotui.data.offline.OfflineAccounts.claim(context.applicationContext, me.username)
            } finally {
                synchronized(this@ProfileCache) {
                    if (fetching == requestGeneration) fetching = null
                }
            }
        }
    }

    /**
     * The signed-in account's id, read first when it is not known yet ([ensure]): waited for at most
     * [timeoutMs] (offline, Spotify not answering), null then.
     */
    suspend fun awaitId(context: Context, timeoutMs: Long): String? {
        verifiedId?.let { return it }
        // Dos rondas: si la primera lectura falló/colgó, ensure vuelve a pedir.
        // Espera el id VERIFICADO: el restaurado de disco solo pinta (beta.80).
        repeat(2) {
            ensure(context)
            val found = withTimeoutOrNull(timeoutMs / 2) {
                while (verifiedId == null) kotlinx.coroutines.delay(100)
                verifiedId
            }
            if (found != null) return found
        }
        return verifiedId
    }
}
