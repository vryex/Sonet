package com.music.spotui.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * The page: a chosen theme's background, else black with the AMOLED setting (an extension's
 * look never undoes it), else a look's background or #121212.
 */
val AppBackground: Color get() =
    (com.music.spotui.data.preferences.ThemePref.color("background")
        ?: if (app.myspoti.power.EnergySettings.oledBlack) Color.Black
        else com.music.spotui.extensions.ExtensionLook.color(app.myspoti.extensions.UiStyle.BACKGROUND) ?: Color(0xFF121212))
        // Con fondo foto/video puesto, la página se vuelve translúcida pa que se vea.
        .let { if (com.music.spotui.data.preferences.WallpaperPref.active) it.copy(alpha = 0.45f) else it }
val GridBackground: Color get() = com.music.spotui.extensions.ExtensionLook.color(app.myspoti.extensions.UiStyle.SURFACE)
    ?: com.music.spotui.data.preferences.ThemePref.color("surface") ?: tone(0xFF2A2A2A)
/** The accent (an extension's look, a chosen theme, the wallpaper's: see DynamicColorPref, or the colour chosen in the settings). */
val AppPalette: Color get() = AppAccent
val AppAccent: Color get() =
    com.music.spotui.extensions.ExtensionLook.color(app.myspoti.extensions.UiStyle.ACCENT)
        ?: com.music.spotui.data.preferences.ThemePref.color("accent")
        ?: com.music.spotui.data.preferences.DynamicColorPref.accent() ?: com.music.spotui.data.api.SupportReminder.accentColor

/** Primary text and icons. */
val AppText: Color get() = com.music.spotui.data.preferences.ThemePref.color("text") ?: Color.White
/** Secondary text and icons. */
val AppMuted: Color get() = com.music.spotui.data.preferences.ThemePref.color("muted") ?: Color(0xFFB3B3B3)
/** Destructive actions (delete, leave, block) and failures shown as text. */
val AppDestructive = Color(0xFFF15E6C)
/** What a tint is mixed with to make a header. */
val AppShade: Color = Color.Black

/** One of the palette's raised greys (#181818 ... #3E3E3E): "a bit raised from the page". */
fun tone(argb: Long): Color = Color(argb)

/** The cover's colour as a page header: darkened toward black, so the title stays readable. */
fun headerTint(tint: Color, amount: Float): Color = lerp(tint, Color.Black, amount)
