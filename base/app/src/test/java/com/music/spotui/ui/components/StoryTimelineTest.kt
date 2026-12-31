package com.music.spotui.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ventana, arrastre 1:1, asas, reloj monotónico y promoción de Stories. */
class StoryTimelineTest {
    private val total = 200_000L
    private val base = StoryTimeline.Window(40_000L, 15_000L)

    @Test fun bodyDragFollowsFingerAndReturns() {
        // Desplazamiento completo desde el inicio del gesto, no deltas parciales.
        assertEquals(55_000L, StoryTimeline.drag(total, base, StoryTimeline.Grab.BODY, 15_000L).startMs)
        assertEquals(40_000L, StoryTimeline.drag(total, base, StoryTimeline.Grab.BODY, 0L).startMs)
        assertEquals(25_000L, StoryTimeline.drag(total, base, StoryTimeline.Grab.BODY, -15_000L).startMs)
        assertEquals(15_000L, StoryTimeline.drag(total, base, StoryTimeline.Grab.BODY, 15_000L).lenMs)
    }

    @Test fun bodyDragClampsAtBothEnds() {
        assertEquals(0L, StoryTimeline.drag(total, base, StoryTimeline.Grab.BODY, -999_000L).startMs)
        val atEnd = StoryTimeline.drag(total, base, StoryTimeline.Grab.BODY, 999_000L)
        assertEquals(total, atEnd.endMs)
    }

    @Test fun startHandleFixesEndAndResizesContinuously() {
        val wider = StoryTimeline.drag(total, base, StoryTimeline.Grab.START, -10_123L)
        assertEquals(29_877L, wider.startMs)
        assertEquals(base.endMs, wider.endMs)
        assertEquals(25_123L, wider.lenMs)
        // Mínimo 3 s, máximo 60 s, sin pasar del principio.
        assertEquals(3_000L, StoryTimeline.drag(total, base, StoryTimeline.Grab.START, 999_000L).lenMs)
        assertEquals(55_000L, StoryTimeline.drag(total, base, StoryTimeline.Grab.START, -999_000L).lenMs) // fin fijo en 55 s
    }

    @Test fun endHandleFixesStartAndResizesContinuously() {
        val wider = StoryTimeline.drag(total, base, StoryTimeline.Grab.END, 7_777L)
        assertEquals(base.startMs, wider.startMs)
        assertEquals(22_777L, wider.lenMs)
        assertEquals(3_000L, StoryTimeline.drag(total, base, StoryTimeline.Grab.END, -999_000L).lenMs)
        assertEquals(60_000L, StoryTimeline.drag(total, base, StoryTimeline.Grab.END, 999_000L).lenMs)
        // Nunca rebasa la canción.
        val nearEnd = StoryTimeline.Window(190_000L, 5_000L)
        assertEquals(total, StoryTimeline.drag(total, nearEnd, StoryTimeline.Grab.END, 999_000L).endMs)
    }

    @Test fun shortTrackIsUsedWhole() {
        assertEquals(StoryTimeline.Window(0L, 1_900L), StoryTimeline.clamp(1_900L, 500L, 15_000L))
        assertEquals(1_900L, StoryTimeline.clampLen(1_900L, 60_000L))
    }

    @Test fun unknownDurationKeepsLengthBoundedOnly() {
        assertEquals(15_000L, StoryTimeline.clamp(0L, 40_000L, 15_000L).lenMs)
        assertEquals(60_000L, StoryTimeline.clamp(0L, 0L, 999_000L).lenMs)
        assertEquals(3_000L, StoryTimeline.clamp(0L, 0L, 1L).lenMs)
    }

    @Test fun chipKeepsStartWhenItFits() {
        assertEquals(StoryTimeline.Window(40_000L, 30_000L), StoryTimeline.chip(total, base, 30_000L))
        val late = StoryTimeline.Window(190_000L, 5_000L)
        assertEquals(StoryTimeline.Window(170_000L, 30_000L), StoryTimeline.chip(total, late, 30_000L))
    }

    @Test fun fractionsAreExactWithoutArtificialMinimum() {
        val (start, end) = StoryTimeline.fractions(total, StoryTimeline.Window(100_000L, 3_000L))
        assertEquals(0.5f, start, 0.0001f)
        assertEquals(0.515f, end, 0.0001f)
    }

    @Test fun grabZonesAreHandlesAtEdgesBodyInside() {
        // Ventana 40-55 s de 200 s en 1000 px: 200-275 px, asas de 48 px hacia afuera.
        assertEquals(StoryTimeline.Grab.START, StoryTimeline.grabAt(180f, 1000f, total, base, 48f))
        assertEquals(StoryTimeline.Grab.END, StoryTimeline.grabAt(300f, 1000f, total, base, 48f))
        // El cuerpo (dentro) siempre mueve, aunque la ventana sea angosta.
        assertEquals(StoryTimeline.Grab.BODY, StoryTimeline.grabAt(237f, 1000f, total, base, 48f))
        assertEquals(StoryTimeline.Grab.BODY, StoryTimeline.grabAt(500f, 1000f, total, base, 48f))
    }

    @Test fun clockNeverGoesBackAndFinishesPastTheEnd() {
        var frame = StoryTimeline.Frame()
        frame = StoryTimeline.step(frame, 15_000L, false, 1_000L, false, 0L, 0L)
        assertEquals(1_000L, frame.elapsedMs)
        assertTrue(frame.started)
        // Lectura regresiva: se ignora.
        frame = StoryTimeline.step(frame, 15_000L, false, 400L, false, 0L, 0L)
        assertEquals(1_000L, frame.elapsedMs)
        // Salto que rebasa el fin (14 980 -> 15 080): termina, no se atora.
        frame = StoryTimeline.step(frame, 15_000L, false, 15_080L, false, 0L, 0L)
        assertEquals(15_000L, frame.elapsedMs)
        assertTrue(frame.finished)
    }

    @Test fun clockFreezesWhilePausedOrLoadingThenRunsSilent() {
        var frame = StoryTimeline.Frame(elapsedMs = 2_000L, started = true)
        frame = StoryTimeline.step(frame, 15_000L, true, 9_000L, false, 500L, 9_000L)
        assertEquals(2_000L, frame.elapsedMs)
        assertFalse(frame.silent)
        // Cargando sin avance: no corre hasta los 5 s.
        frame = StoryTimeline.step(frame, 15_000L, false, null, false, 500L, 4_900L)
        assertEquals(2_000L, frame.elapsedMs)
        // Sin audio: reloj monotónico desde el último avance.
        frame = StoryTimeline.step(frame, 15_000L, false, null, false, 500L, 5_000L)
        assertTrue(frame.silent)
        assertEquals(2_500L, frame.elapsedMs)
        frame = StoryTimeline.step(frame, 15_000L, false, null, false, 12_500L, 6_000L)
        assertEquals(15_000L, frame.elapsedMs)
        assertTrue(frame.finished)
    }

    @Test fun lateAudioResyncsAfterSilentClock() {
        // 5 s sin audio: reloj silencioso adelantado a 6 s.
        var frame = StoryTimeline.Frame(elapsedMs = 5_500L, started = true, silent = true)
        // El audio por fin arranca y va en 800 ms: manda él, no el reloj.
        frame = StoryTimeline.step(frame, 15_000L, false, 800L, false, 16L, 6_000L)
        assertEquals(800L, frame.elapsedMs)
        assertFalse(frame.silent)
        // Y sigue desde ahí con la posición real.
        frame = StoryTimeline.step(frame, 15_000L, false, 1_200L, false, 16L, 6_400L)
        assertEquals(1_200L, frame.elapsedMs)
    }

    @Test fun audioEndFinishesOnceAndPromotionNeedsSameStory() {
        val ended = StoryTimeline.step(
            StoryTimeline.Frame(elapsedMs = 3_000L, started = true),
            15_000L, false, null, true, 0L, 0L)
        assertTrue(ended.finished)
        assertEquals(15_000L, ended.elapsedMs)
        assertTrue(StoryTimeline.promote("a", "a"))
        assertFalse(StoryTimeline.promote("a", "b"))
        assertFalse(StoryTimeline.promote(null, "a"))
    }

    @Test fun deterministicPlaybackChecks() { StoryStartChecks.main(emptyArray()) }

    @Test fun playbackUsesOneRetryAcrossResolutionAndStall() {
        val guard = StoryStartGuard(0)
        assertEquals(StoryStartGuard.WAIT, guard.sample(7_999, false, false, 0))
        assertEquals(StoryStartGuard.RETRY, guard.sample(8_000, false, false, 0))
        guard.prepared(21_900, 0)
        assertEquals(StoryStartGuard.WAIT, guard.sample(25_899, false, true, 0))
        assertEquals(StoryStartGuard.STOP, guard.sample(25_900, false, true, 0))
    }

    @Test fun progressAndPauseProtectAgainstSpuriousRetries() {
        val guard = StoryStartGuard(0)
        guard.prepared(7_500, 0)
        assertEquals(StoryStartGuard.WAIT, guard.sample(7_600, false, true, 100))
        assertTrue(guard.advancing())
        guard.pause(37_600)
        assertFalse(guard.advancing())
        assertEquals(StoryStartGuard.WAIT, guard.sample(37_900, false, false, 100))
        assertTrue(guard.loading(37_900))
        assertEquals(StoryStartGuard.RETRY, guard.sample(41_600, false, true, 100))
        assertEquals(StoryStartGuard.STOP, guard.sample(41_601, true, false, 100))
    }

    @Test fun preparedAtZeroDoesNotSeekButPreviousVisitRewinds() {
        assertFalse(StoryTimeline.needsRewind(false, 0L))
        assertTrue(StoryTimeline.needsRewind(true, 0L))
        assertTrue(StoryTimeline.needsRewind(false, 1L))
    }

    @Test fun previewDoesNotConsumeTheSnippetWhileWaiting() {
        var elapsed = 0L
        repeat(150) { elapsed = StoryTimeline.previewPosition(base, elapsed, null) }
        assertEquals(0L, elapsed)
        assertEquals(350L, StoryTimeline.previewPosition(base, 0, 40_350L))
        assertEquals(350L, StoryTimeline.previewPosition(base, 350L, null))
        assertEquals(0L, StoryTimeline.previewPosition(base, 350L, 39_000L))
        assertEquals(15_000L, StoryTimeline.previewPosition(base, 350L, 60_000L))
    }

    @Test fun lateAttachAndRetryRespectEveryPause() {
        for (bits in 0..15) {
            val allowed = StoryTimeline.viewerAllows(bits and 1 != 0, bits and 2 != 0,
                bits and 4 != 0, bits and 8 != 0)
            assertEquals(bits == 1, allowed)
        }
    }
}
