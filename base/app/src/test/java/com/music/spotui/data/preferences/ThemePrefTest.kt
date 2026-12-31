package com.music.spotui.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePrefTest {
    @Test fun parsesSchemes() {
        val spec = ThemePref.parse(
            """{"name":"Mi Tema","author":"Alguien","schemes":{"Mocha":{"accent":"#CBA6F7","background":"#1E1E2E","surface":"#313244","text":"#CDD6F4","muted":"#A6ADC8"}}}""",
            builtin = false,
        )
        assertEquals("mi-tema", spec.id)
        assertEquals("Alguien", spec.author)
        assertEquals(0xFFCBA6F7.toInt(), spec.schemes.getValue("Mocha").accent)
        assertEquals(0xFF1E1E2E.toInt(), spec.schemes.getValue("Mocha").background)
    }

    @Test fun parsesFlatColorsWithAliases() {
        val spec = ThemePref.parse(
            """{"name":"Plano","colors":{"button":"F8027D","page":"#000000","card":"#1C1016","subtext":"#C9A7B8"}}""",
            builtin = false,
        )
        val c = spec.schemes.values.single()
        assertEquals(0xFFF8027D.toInt(), c.accent)
        assertEquals(0xFF1C1016.toInt(), c.surface)
        assertEquals(0xFFC9A7B8.toInt(), c.muted)
        assertNull(c.text)
    }

    @Test fun rejectsMissingAccentAndLightBackground() {
        assertTrue(runCatching {
            ThemePref.parse("""{"name":"X","colors":{"background":"#000000"}}""", false)
        }.isFailure)
        assertTrue(runCatching {
            ThemePref.parse("""{"name":"X","colors":{"accent":"#FF0000","background":"#FFFFFF"}}""", false)
        }.isFailure)
        assertTrue(runCatching { ThemePref.parse("no json", false) }.isFailure)
        assertTrue(runCatching {
            ThemePref.parse("""{"colors":{"accent":"#FF0000"}}""", false)
        }.isFailure)
    }

    @Test fun builtinPack() {
        val names = ThemePref.BUILTIN.map { it.name }
        assertEquals(
            listOf("Sonet Rosa", "Catppuccin", "Rosé Pine", "Dracula", "Nord", "Gruvbox", "Tokyo Night"),
            names,
        )
        ThemePref.BUILTIN.forEach { spec ->
            assertTrue(spec.builtin)
            assertTrue(spec.schemes.isNotEmpty())
            spec.schemes.values.forEach { assertNotNull(it.background) }
        }
    }
}
