package com.music.spotui.ui.components

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fragmento guardado en el servidor (beta.81): parseo y ventana del visor. */
class StoryFragmentTest {
    private fun storyJson(extra: String = "") = JSONObject(
        """{"id":"s1","audience":"friends","author":{"id":"u1"},
            "song":{"id":"spotify:track:abc","title":"T","artist":"A"},
            "snippetStartMs":30000,"snippetDurationMs":15000 $extra}""")

    @Test fun hasAudioParsesAndDefaultsFalse() {
        assertTrue(StoriesApi.parseStory(storyJson(""","hasAudio":true""")).hasAudio)
        assertFalse(StoriesApi.parseStory(storyJson(""","hasAudio":false""")).hasAudio)
        // Feed guardado viejo / servidor sin el campo: resolver como antes.
        assertFalse(StoriesApi.parseStory(storyJson()).hasAudio)
    }

    @Test fun createdStoryIdFromPostResponse() {
        assertEquals("s9", StoriesApi.createdStoryId(
            JSONObject("""{"story":{"id":"s9"}}""")))
        assertEquals("s9", StoriesApi.createdStoryId(JSONObject("""{"id":"s9"}""")))
        assertNull(StoriesApi.createdStoryId(JSONObject("""{"ok":true}""")))
        assertNull(StoriesApi.createdStoryId(JSONObject("""{"story":{"id":null}}""")))
    }

    @Test fun viewerWindowStartsAtZeroOnlyForFragment() {
        val range = StoryTimeline.Window(30_000L, 15_000L)
        assertEquals(StoryTimeline.Window(0L, 15_000L),
            StoryTimeline.viewerWindow(range, fragment = true))
        assertEquals(range, StoryTimeline.viewerWindow(range, fragment = false))
    }

    @Test fun fragmentSourceTimingStageIsDistinct() {
        val fragment = StorySources.Source.Remote(
            "https://sonet-stories.pages.dev/v1/stories/s1/audio",
            mapOf("Authorization" to "Bearer x"), "m4a", "story-fragment:s1")
        assertEquals("source_fragment", StorySources.timingStage(fragment))
        assertEquals("source_m4a", StorySources.timingStage(
            fragment.copy(cacheKey = "story:k:m4a:1")))
    }
}
