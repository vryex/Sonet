/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class StoryFramePlanTest {
    @Test fun exactSixtyFpsNeverSkipsTheMatchingTick() {
        val pts = List(240) { it * 1_000_000L / 30 + 800_000L }
        val ticks = StoryFramePlan.build(pts, 60_000_000L, 8_000_000L, null)
        assertEquals(3600, ticks.size)
        ticks.forEachIndexed { i, tick ->
            assertEquals(i / 480, tick.pass)
            assertEquals(pts[(i / 2) % 240], tick.sourceUs)
        }
        assertEquals(59_983_333L, StoryFramePlan.timeUs(3599))
        assertEquals(60_000_000L, StoryFramePlan.timeUs(3600))
    }

    @Test fun fractionalDurationExcludesEndpoint() {
        assertEquals(60, StoryFramePlan.count(1_000_000L))
        assertEquals(61, StoryFramePlan.count(1_001_000L))
        assertEquals(1, StoryFramePlan.count(1_000L))
    }

    @Test fun acceptsReorderedAndDuplicatePtsWithoutDeclaredDuration() {
        val pts = listOf(100_000L, 200_000L, 150_000L, 150_000L, 250_000L)
        val ticks = StoryFramePlan.build(pts, 400_000L, 0L, null)
        assertEquals(24, ticks.size)
        assertEquals(listOf(100_000L, 100_000L, 100_000L, 150_000L, 150_000L, 150_000L),
            ticks.take(6).map { it.sourceUs })
        assertEquals(StoryFramePlan.Tick(1, 100_000L), ticks[12])
    }

    @Test fun roundsWebmTimestampsAndHandlesClipCutsInBothDirections() {
        val pts = List(600) { (it * 1000L + 30) / 60 * 1000L }
        val targets = LongArray(180) { i ->
            val base = listOf(3_000_000L, 7_000_000L, 2_000_000L)[i / 60]
            base + StoryFramePlan.timeUs(i % 60)
        }
        val ticks = StoryFramePlan.build(pts, 3_000_000L, 10_000_000L, targets)
        ticks.forEachIndexed { i, tick ->
            assertEquals(if (i < 120) 0 else 1, tick.pass)
            assertTrue(kotlin.math.abs(targets[i] - tick.sourceUs) <= 500L)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsFrozenCover() {
        StoryFramePlan.build(listOf(0L, 0L), 1_000_000L, 0L, null)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTruncatedOfficialClipInsteadOfHoldingLastFrame() {
        StoryFramePlan.build(List(60) { StoryFramePlan.timeUs(it) }, 2_000_000L,
            0L, LongArray(120) { StoryFramePlan.timeUs(it) })
    }

    @Test fun diagnosticKeepsFailureButRedactsSourceAndHeaders() {
        val msg = StoryExportLog.message(IOException(
            "HTTP 403 https://media.invalid/v?sig=private\nAuthorization: Bearer abc123"))
        assertTrue(msg.contains("403"))
        for (secret in listOf("media.invalid", "https", "private", "Bearer", "abc123", "\n")) {
            assertFalse(msg.contains(secret))
        }
    }
}
