package com.music.spotui.data.preferences

/*
 * Fondo de Sonet: una foto o un video silencioso en loop detrás de las
 * pantallas (Ajustes > Fondo), elegido del teléfono o de un link https,
 * con oscurecimiento ajustable. El archivo elegido se copia a la app pa
 * que siga ahí aunque se borre el original.
 */

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

object WallpaperPref {
    private const val PREF = "settings_prefs"
    private const val KEY_URI = "wallpaper_uri"
    private const val KEY_VIDEO = "wallpaper_video"
    private const val KEY_DIM = "wallpaper_dim"
    private const val MAX_BYTES = 64L * 1024 * 1024

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    /** Uri del fondo (archivo copiado o link https), null = sin fondo. */
    var uri by mutableStateOf<String?>(null)
        private set

    /** El fondo es video (loop silencioso) y no foto. */
    var video by mutableStateOf(false)
        private set

    /** Oscurecimiento sobre el fondo, 0..0.9. */
    var dim by mutableStateOf(0.55f)
        private set

    val active: Boolean get() = uri != null

    private var loaded = false

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        uri = prefs(c).getString(KEY_URI, null)
        video = prefs(c).getBoolean(KEY_VIDEO, false)
        dim = prefs(c).getFloat(KEY_DIM, 0.55f).coerceIn(0f, 0.9f)
    }

    private fun save(c: Context) {
        prefs(c).edit().apply {
            if (uri == null) { remove(KEY_URI); remove(KEY_VIDEO) }
            else { putString(KEY_URI, uri); putBoolean(KEY_VIDEO, video) }
            putFloat(KEY_DIM, dim)
        }.apply()
    }

    fun setDim(c: Context, value: Float) {
        dim = value.coerceIn(0f, 0.9f)
        save(c)
    }

    /** Quita el fondo en un toque; vuelve el aspecto de siempre. */
    fun clear(c: Context) {
        uri?.let { if (it.startsWith("file:")) runCatching { File(Uri.parse(it).path!!).delete() } }
        uri = null
        video = false
        save(c)
    }

    /**
     * Fondo desde un archivo del teléfono: se copia a la app. Lanza
     * [IllegalArgumentException] con el motivo en español si no sirve.
     */
    fun setFile(c: Context, picked: Uri) {
        val type = c.contentResolver.getType(picked).orEmpty()
        val isVideo = type.startsWith("video/")
        if (!isVideo && !type.startsWith("image/"))
            throw IllegalArgumentException("Elige una foto o un video.")
        val ext = if (isVideo) "mp4" else "img"
        val dest = File(c.filesDir, "wallpaper.$ext")
        val tmp = File(c.filesDir, "wallpaper.tmp")
        val input = c.contentResolver.openInputStream(picked)
            ?: throw IllegalArgumentException("No se pudo leer el archivo.")
        input.use { ins ->
            tmp.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = ins.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_BYTES) {
                        tmp.delete()
                        throw IllegalArgumentException("El archivo es demasiado grande (máximo 64 MB).")
                    }
                    out.write(buf, 0, n)
                }
            }
        }
        // Fuera el fondo anterior de otro tipo, pa no dejar basura.
        File(c.filesDir, if (isVideo) "wallpaper.img" else "wallpaper.mp4").delete()
        if (!tmp.renameTo(dest)) { tmp.copyTo(dest, overwrite = true); tmp.delete() }
        uri = Uri.fromFile(dest).toString()
        video = isVideo
        save(c)
    }

    /** Fondo desde un link https (foto o video según la extensión). */
    fun setLink(c: Context, link: String) {
        val clean = link.trim()
        val parsed = runCatching { Uri.parse(clean) }.getOrNull()
        if (parsed == null || parsed.scheme != "https" || parsed.host.isNullOrBlank())
            throw IllegalArgumentException("Solo se aceptan links https.")
        val path = parsed.path.orEmpty().lowercase()
        val isVideo = listOf(".mp4", ".webm", ".m3u8", ".mov").any { path.endsWith(it) }
        val isImage = listOf(".jpg", ".jpeg", ".png", ".webp", ".gif").any { path.endsWith(it) }
        if (!isVideo && !isImage)
            throw IllegalArgumentException("El link debe terminar en foto (.jpg, .png, .webp) o video (.mp4, .webm).")
        uri = clean
        video = isVideo
        save(c)
    }
}
