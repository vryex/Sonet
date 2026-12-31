package com.music.spotui.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StylePrefTest {
    @Test fun parsesStyleObject() {
        val spec = StylePref.parse(
            """{"name":"Mi Look","author":"Alguien","detail":"Suave","style":{"corner":28,"spacing":1.25,"pillPlayer":false,"hideExtras":true}}""",
            builtin = false,
        )
        assertEquals("mi-look", spec.id)
        assertEquals(28f, spec.params.corner)
        assertEquals(1.25f, spec.params.spacing)
        assertFalse(spec.params.pillPlayer)
        assertTrue(spec.params.hideExtras)
        // Lo no declarado queda como Sonet por defecto.
        assertEquals(StyleParams().glassAlpha, spec.params.glassAlpha)
    }

    @Test fun parsesFlatParams() {
        val spec = StylePref.parse("""{"name":"Plano","corner":2,"textScale":0.94}""", false)
        assertEquals(2f, spec.params.corner)
        assertEquals(0.94f, spec.params.textScale)
    }

    @Test fun rejectsBadLooks() {
        // Sin nombre.
        assertTrue(runCatching { StylePref.parse("""{"style":{"corner":9}}""", false) }.isFailure)
        // Fuera de rango.
        assertTrue(runCatching { StylePref.parse("""{"name":"X","corner":99}""", false) }.isFailure)
        assertTrue(runCatching { StylePref.parse("""{"name":"X","surfaceAlpha":0.1}""", false) }.isFailure)
        // Tipo equivocado.
        assertTrue(runCatching { StylePref.parse("""{"name":"X","pillPlayer":"sí"}""", false) }.isFailure)
        assertTrue(runCatching { StylePref.parse("""{"name":"X","corner":"mucho"}""", false) }.isFailure)
        // No cambia nada.
        assertTrue(runCatching { StylePref.parse("""{"name":"X"}""", false) }.isFailure)
        assertTrue(runCatching { StylePref.parse("no json", false) }.isFailure)
    }

    @Test fun builtinPackChangesShape() {
        val names = StylePref.BUILTIN.map { it.name }
        assertEquals(listOf("Comfy", "Hazy", "Fluent", "Throwback", "Minimal"), names)
        // Cada estilo del pack toca la forma de verdad, no solo el nombre.
        StylePref.BUILTIN.forEach { assertTrue(it.name, it.params != StyleParams()) }
        val minimal = StylePref.BUILTIN.last()
        assertTrue(minimal.params.hideExtras)
    }
}
