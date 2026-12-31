/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.myspoti.engine.R
import app.myspoti.host.android.Logbook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray

/**
 * Aviso de solicitudes de amistad de Historias (beta.77): sin push ni FCM, la
 * app revisa `/v1/friends` al abrir, al volver a primer plano y cada
 * [GAP_MS] mientras el proceso vive, pa TODAS las cuentas Stories guardadas
 * en el teléfono (cada una con su token, sin mezclar identidades). Una
 * notificación por solicitud nueva: lo ya visto se recuerda por cuenta y la
 * primera revisión de cada cuenta solo siembra, no avisa lo viejo. Sin
 * permiso de notificaciones no se insiste: el contador del perfil sigue.
 */
object StoryRequestNotifier {
    private const val PREFS = "story_requests"
    private const val CHANNEL = "story_requests"
    private const val GROUP = "app.sonet.story_requests"
    private const val GAP_MS = 15 * 60_000L
    private const val RESUME_GAP_MS = 10_000L
    private const val MAX_SHOWN = 5

    /** Toque en la notificación: abrir Amigos/Solicitudes (lo consume App). */
    val openFriends = MutableStateFlow(false)

    @Volatile private var started = false
    @Volatile private var lastCheckAt = 0L

    fun start(context: Context) {
        if (started || app.myspoti.engine.BuildConfig.PRUEBAS) return
        started = true
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            // Beta.80: la primera revisión espera a que Inicio pinte y el
            // feed cargue; no compite con el arranque en frío.
            delay(20_000)
            while (true) {
                runCatching { checkAll(app) }
                    .onFailure { Logbook.log("stories requests: not read (${it.javaClass.simpleName})") }
                delay(GAP_MS)
            }
        }
    }

    /** Al volver a la app: revisión pronta, sin martillar el servidor. */
    fun checkSoon(context: Context) {
        if (app.myspoti.engine.BuildConfig.PRUEBAS) return
        if (System.currentTimeMillis() - lastCheckAt < RESUME_GAP_MS) return
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { checkAll(app) }
        }
    }

    /** Al abrir el perfil: contador fresco de la cuenta activa. */
    suspend fun refreshActive(context: Context) {
        if (app.myspoti.engine.BuildConfig.PRUEBAS) return
        runCatching {
            StoriesApi.ensureAccount(context)
            val hash = StoriesStore.currentHash(context) ?: return
            StoriesPendingRequests.resetIfOther(hash)
            checkAccount(context.applicationContext, hash)
        }.onFailure { Logbook.log("stories requests: profile refresh failed (${it.javaClass.simpleName})") }
    }

    private suspend fun checkAll(context: Context) {
        lastCheckAt = System.currentTimeMillis()
        for (hash in StoriesStore.hashes(context)) {
            runCatching { checkAccount(context, hash) }
                .onFailure { Logbook.log("stories requests: account not read (${it.javaClass.simpleName})") }
        }
    }

    private suspend fun checkAccount(context: Context, hash: String) {
        val me = StoriesStore.account(context, hash) ?: return
        if (StoriesStore.tokenFor(context, hash).isNullOrBlank()) return
        val json = StoriesApi.callForAccount(context, hash, "/v1/friends")
        fun list(key: String): List<StoryUser> {
            val arr = json.optJSONArray(key) ?: JSONArray()
            return (0 until arr.length()).map {
                StoriesApi.parseUser(arr.getJSONObject(it).getJSONObject("user"))
            }
        }
        val incoming = list("incoming")
        // Caché y contador de ESA cuenta; el contador visible solo si es la activa.
        val entry = StoriesFriendsCache.entry(hash)
        entry.friends = list("friends"); entry.incoming = incoming
        entry.outgoing = list("outgoing"); entry.loaded = true
        if (hash == StoriesStore.currentHash(context))
            StoriesPendingRequests.update(hash, incoming.size)

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seeded = prefs.getBoolean("seeded.$hash", false)
        val seen = prefs.getString("seen.$hash", null)
            ?.split('\n')?.filter { it.isNotBlank() }?.toSet().orEmpty()
        val fresh = if (!seeded) emptyList() else incoming.filter { it.id !in seen }
        // Lo visto es lo pendiente de ahora: si la rechazan y vuelve a mandar,
        // es solicitud nueva y avisa otra vez.
        prefs.edit()
            .putBoolean("seeded.$hash", true)
            .putString("seen.$hash", incoming.joinToString("\n") { it.id })
            .apply()
        Logbook.log("stories requests: ${incoming.size} pending, ${fresh.size} new" +
            if (!seeded) " (first read, nothing said)" else "")
        if (fresh.isNotEmpty()) show(context, me, fresh.take(MAX_SHOWN))
    }

    private fun show(context: Context, me: StoryUser, fresh: List<StoryUser>) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL) == null)
            manager.createNotificationChannel(NotificationChannel(
                CHANNEL, context.getString(R.string.stories_request_channel),
                NotificationManager.IMPORTANCE_DEFAULT))
        val compat = NotificationManagerCompat.from(context)
        val account = me.handle.ifBlank { me.label }
        fresh.forEach { sender ->
            val who = if (sender.handle.isNotBlank() && sender.label != sender.username)
                "${sender.label} (${sender.handle})" else sender.handle.ifBlank { sender.label }
            val open = Intent().setClassName(context, "app.myspoti.MainActivity")
                .putExtra(EXTRA_OPEN_FRIENDS, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val key = "${me.id}:${sender.id}"
            val tap = PendingIntent.getActivity(context, key.hashCode(), open,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.msp_ic_notification)
                .setContentTitle(context.getString(R.string.stories_request_title, who))
                .setContentText(context.getString(R.string.stories_request_text, account))
                .setContentIntent(tap).setAutoCancel(true).setGroup(GROUP)
                .build()
            runCatching { compat.notify(key.hashCode(), n) }
        }
    }

    const val EXTRA_OPEN_FRIENDS = "open_story_friends"
}
