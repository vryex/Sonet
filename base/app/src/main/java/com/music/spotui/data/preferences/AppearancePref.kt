package com.music.spotui.data.preferences

/*
 * Appearance choices on top of the look: the wallpaper's colours (Material You) for the Classic
 * look, and the font of both looks. Compose state, so every screen redraws when one changes.
 */

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

private const val PREF = "settings_prefs"

private fun prefs(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

/**
 * «Colores según mi fondo»: acento, fondo y tarjetas sacados del wallpaper
 * del teléfono (colores del sistema, Material You, Android 12+) en los dos
 * looks. Manda sobre el tema elegido mientras esté encendido; al apagarlo
 * vuelve ese tema. Apagado por defecto.
 */
object DynamicColorPref {
    private const val KEY = "dynamic_color"

    /** The phone has wallpaper colours to give (Android 12 and later). */
    val available: Boolean get() = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S

    var on by mutableStateOf(prefs(com.music.spotui.di.Graph.app).getBoolean(KEY, false))
        private set

    /** On, and the phone can give the colours. */
    val active: Boolean get() = on && available

    fun set(c: Context, value: Boolean) {
        on = value
        cached = null
        cachedPalette = null
        prefs(c).edit().putBoolean(KEY, value).apply()
        runCatching { com.music.spotui.widget.NowPlayingWidget.refresh(c) }
    }

    // The wallpaper's colours, read once per configuration (see [refresh]): asked at every draw.
    @Volatile private var cached: Color? = null
    @Volatile private var cachedPalette: ThemeColors? = null

    /** The configuration changed (a new wallpaper recreates the activity): the colours are read again. */
    fun refresh() { cached = null; cachedPalette = null }

    /**
     * La paleta completa según el wallpaper del teléfono, o null si está
     * apagado o Android es anterior al 12. Tonos oscuros del sistema:
     * acento system_accent1_200, fondo neutral1_900 oscurecido hacia negro
     * (Sonet es oscuro), tarjetas neutral2_800.
     */
    fun palette(): ThemeColors? {
        if (!active) return null
        cachedPalette?.let { return it }
        val app = com.music.spotui.di.Graph.app
        fun sys(id: Int) = runCatching { app.getColor(id) }.getOrNull()
        val accent = sys(android.R.color.system_accent1_200) ?: return null
        fun darken(argb: Int, f: Float): Int {
            fun ch(s: Int) = (((argb shr s) and 0xFF) * f).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
        val bg = sys(android.R.color.system_neutral1_900)?.let { darken(it, 0.55f) }
        val surface = sys(android.R.color.system_neutral2_800)?.let { darken(it, 0.8f) }
        val muted = sys(android.R.color.system_neutral2_200)
        return ThemeColors(accent, bg, surface, 0xFFFFFFFF.toInt(), muted).also { cachedPalette = it }
    }

    /** The wallpaper's accent, or null (off or before Android 12). */
    fun accent(): Color? {
        if (!active) return null
        cached?.let { return it }
        return palette()?.let { Color(it.accent) }?.also { cached = it }
    }
}

/**
 * "App font": Myspoti's own fonts (Manrope in the Classic look, Inter in the Immersive one, the
 * default) or the phone's system font. No font is bundled for it: the system one is the phone's.
 */
object AppFontPref {
    private const val KEY = "system_font"

    /** True: the phone's system font everywhere in the app. */
    var system by mutableStateOf(prefs(com.music.spotui.di.Graph.app).getBoolean(KEY, false))
        private set

    fun set(c: Context, value: Boolean) {
        system = value
        prefs(c).edit().putBoolean(KEY, value).apply()
    }
}

/**
 * "Download lyrics with songs": a downloaded song's lyrics are looked up and kept with it, so the
 * lyrics show without a connection. On by default.
 */
object LyricsOfflinePref {
    private const val KEY = "download_lyrics"

    var on by mutableStateOf(prefs(com.music.spotui.di.Graph.app).getBoolean(KEY, true))
        private set

    fun set(c: Context, value: Boolean) {
        on = value
        prefs(c).edit().putBoolean(KEY, value).apply()
    }
}
