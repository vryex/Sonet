package com.music.spotui.di

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/**
 * Pure decisions for the play watchdog in [SongPlayer]: a play the Web Player
 * never took (reported after updating the app: nothing played until the app
 * was force-stopped) is recovered once by reloading the page and retrying,
 * and only then shown to the user with a retry button.
 */
object PlaybackRecovery {
    /** También despierta si llega otra orden mientras el Web Player no emite nada. */
    internal suspend fun <T> awaitOrSuperseded(
        state: Flow<T>, generations: StateFlow<Int>, current: () -> Boolean, matches: (T) -> Boolean,
    ) {
        combine(state, generations) { value, _ -> !current() || matches(value) }.first { it }
    }

    /** The page really plays what was asked for (or anything, when no uri is known). */
    fun started(stateUri: String?, paused: Boolean?, wantedUri: String): Boolean {
        if (paused != false) return false
        if (wantedUri.isBlank()) return !stateUri.isNullOrBlank()
        return stateUri == wantedUri
    }

    /** The wanted song is on the page and buffering: slow, not stuck; give it longer. */
    fun bufferingWanted(stateUri: String?, buffering: Boolean?, wantedUri: String): Boolean =
        buffering == true && wantedUri.isNotBlank() && stateUri == wantedUri

    /** The app was updated since the last start (not a first install). */
    fun updated(previousVersionCode: Long, currentVersionCode: Long): Boolean =
        previousVersionCode != 0L && currentVersionCode != 0L && previousVersionCode != currentVersionCode
}
