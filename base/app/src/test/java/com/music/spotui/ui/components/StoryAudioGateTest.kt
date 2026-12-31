package com.music.spotui.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StoryAudioGateTest {
    @Test fun onlyVisibleStoryOfCurrentGenerationMayPlay() {
        val gate = StoryAudioGate()
        val first = gate.activate("a")
        assertTrue(gate.isCurrent(first, "a", "a"))
        assertTrue(gate.canPlay("a"))
        // Cambiar a otra story: la generación vieja ya no puede arrancar.
        val second = gate.activate("b")
        assertFalse(gate.isCurrent(first, "a", "b"))
        assertFalse(gate.isCurrent(second, "a", "b"))
        assertTrue(gate.isCurrent(second, "b", "b"))
        assertFalse(gate.canPlay("a"))
        assertTrue(gate.canPlay("b"))
        // Cerrar el visor invalida todo.
        gate.deactivate("b")
        assertFalse(gate.isCurrent(second, "b", "b"))
        assertFalse(gate.canPlay("b"))
        assertEquals(3, gate.generation)
    }

    @Test fun editorVisibleIsActiveAndPreloadNeverIs() {
        val gate = StoryAudioGate()
        // Editor en pantalla: activo y suena.
        gate.activate("editor-track")
        assertTrue(gate.canPlay("editor-track"))
        // La precargada (nunca activada) no suena.
        assertFalse(gate.canPlay("next-story"))
        // Cerrar el editor lo apaga; cerrar otra cosa no toca lo visible.
        gate.deactivate("next-story")
        assertTrue(gate.canPlay("editor-track"))
        gate.deactivate("editor-track")
        assertFalse(gate.canPlay("editor-track"))
    }

    @Test fun switchingBackAndForthOnlyEntrantPlays() {
        val gate = StoryAudioGate()
        gate.activate("a")
        gate.activate("b")
        assertFalse(gate.canPlay("a"))
        assertTrue(gate.canPlay("b"))
        // Volver a la anterior: la entrante suena, la saliente calla.
        gate.activate("a")
        assertTrue(gate.canPlay("a"))
        assertFalse(gate.canPlay("b"))
    }

    @Test fun minimizeSuspendsAndReturnResumes() {
        val gate = StoryAudioGate()
        val gen = gate.activate("a")
        gate.setSuspended(true)
        assertFalse(gate.canPlay("a"))
        // La generación sigue vigente: el bucle no muere, solo espera.
        assertTrue(gate.isCurrent(gen, "a", "a"))
        gate.setSuspended(false)
        assertTrue(gate.canPlay("a"))
    }
}
