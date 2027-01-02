package com.music.spotui.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SonetBackupTest {
    @Test fun preferenceValuesKeepTheirType() {
        val prefs = mapOf(
            "settings_prefs" to mapOf<String, Any?>(
                "on" to true, "count" to 3, "when" to 1_700_000_000_000L,
                "gain" to 1.5f, "name" to "Sonet", "ids" to setOf("a", "b"),
            ),
        )
        val restored = SonetBackup.prefsFromJson(SonetBackup.prefsToJson(prefs))
        assertEquals(prefs, restored)
    }

    @Test fun sessionsAndSecretsNeverTravel() {
        assertFalse(SonetBackup.allowedKey("myspoti_prefs", "LoggedIn"))
        assertFalse(SonetBackup.allowedKey("myspoti_prefs", "CurrentAccountName"))
        assertFalse(SonetBackup.allowedKey("settings_prefs", "api_token"))
        assertFalse(SonetBackup.allowedKey("sonet_stories", "acct.abc.token"))
        assertFalse(SonetBackup.allowedKey("sonet_stories", "feed.abc"))
        assertFalse(SonetBackup.allowedKey("offline_crypto", "key"))
        assertTrue(SonetBackup.allowedKey("settings_prefs", "theme_id"))
        assertTrue(SonetBackup.allowedKey("myspoti_prefs", "automix_on_next"))
        assertTrue(SonetBackup.allowedKey("sonet_stories", "audience.abc"))
        assertTrue(SonetBackup.allowedKey("sonet_stories", "acct.abc.customName"))
    }

    @Test fun onlyExportedPathsRestore() {
        assertTrue(SonetBackup.allowedPath("listen_history.jsonl"))
        assertTrue(SonetBackup.allowedPath("themes/mine.json"))
        assertFalse(SonetBackup.allowedPath("../shared_prefs/myspoti_prefs.xml"))
        assertFalse(SonetBackup.allowedPath("themes/../../offline/collections.json"))
        assertFalse(SonetBackup.allowedPath("extensions/evil.zip"))
        assertFalse(SonetBackup.allowedPath("offline/collections.json"))
    }

    @Test fun fileNameCarriesTheDate() {
        assertTrue(SonetBackup.suggestedFileName(0L).startsWith("sonet-respaldo-19"))
        assertTrue(SonetBackup.suggestedFileName(0L).endsWith(".sonetbackup"))
    }
}
