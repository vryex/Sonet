package com.music.spotui.ui.look

import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.myspoti.engine.R
import com.music.spotui.data.preferences.LyricsFontPref

/**
 * The lyrics typeface chosen in Settings > Lyrics ([LyricsFontPref]), shared by both looks.
 * Nothing is downloaded and nothing new is bundled: besides the app's own face (Manrope in the
 * Classic look, Inter in the Immersive one) every choice is a family the phone already ships,
 * asked for by its system name the way `Typeface.create` does. A phone without that exact
 * family falls back to its default sans, so the rounded choice still reads heavy there.
 */
private fun systemFamily(name: String): FontFamily = FontFamily(
    listOf(400, 500, 600, 700, 800, 900).map { Font(DeviceFontFamilyName(name), FontWeight(it)) },
)

/** Thick and rounded, Apple Music style: the system's rounded sans where it has one. */
private val roundedFamily by lazy { systemFamily("sans-serif-rounded") }

/** The system's condensed sans (Roboto Condensed on stock Android). */
private val condensedFamily by lazy { systemFamily("sans-serif-condensed") }

/**
 * The family for [choice]; [app] is the look's own lyric face, kept for
 * [LyricsFontPref.Choice.APP] so each look keeps its identity by default.
 */
fun lyricFontFamily(choice: LyricsFontPref.Choice, app: FontFamily): FontFamily = when (choice) {
    LyricsFontPref.Choice.APP -> app
    LyricsFontPref.Choice.ROUNDED -> roundedFamily
    LyricsFontPref.Choice.SERIF -> FontFamily.Serif
    LyricsFontPref.Choice.MONO -> FontFamily.Monospace
    LyricsFontPref.Choice.CONDENSED -> condensedFamily
}

/**
 * The weight a lyric line takes in [choice]: the rounded face is set extra bold, the way
 * Apple Music sets its lines; every other choice keeps the look's own [base] weight.
 */
fun lyricFontWeight(choice: LyricsFontPref.Choice, base: FontWeight): FontWeight =
    if (choice == LyricsFontPref.Choice.ROUNDED && base.weight >= FontWeight.Bold.weight) FontWeight.ExtraBold else base

/** The settings label of a choice. */
fun LyricsFontPref.Choice.labelRes(): Int = when (this) {
    LyricsFontPref.Choice.APP -> R.string.lyrics_font_app
    LyricsFontPref.Choice.ROUNDED -> R.string.lyrics_font_rounded
    LyricsFontPref.Choice.SERIF -> R.string.lyrics_font_serif
    LyricsFontPref.Choice.MONO -> R.string.lyrics_font_mono
    LyricsFontPref.Choice.CONDENSED -> R.string.lyrics_font_condensed
}
