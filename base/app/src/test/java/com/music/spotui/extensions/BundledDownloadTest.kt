package com.music.spotui.extensions

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bundled download extension updates itself with Sonet, but never resurrects an uninstall. */
class BundledDownloadTest {
    @Test fun newerBundledCopyReplacesInstalled() {
        assertTrue(Extensions.bundledUpdateNeeded(installedVersionCode = 15, bundledVersionCode = 16))
    }

    @Test fun sameOrOlderBundledCopyDoesNothing() {
        assertFalse(Extensions.bundledUpdateNeeded(installedVersionCode = 16, bundledVersionCode = 16))
        assertFalse(Extensions.bundledUpdateNeeded(installedVersionCode = 17, bundledVersionCode = 16))
    }

    @Test fun uninstalledIsNeverResurrected() {
        assertFalse(Extensions.bundledUpdateNeeded(installedVersionCode = null, bundledVersionCode = 16))
    }
}
