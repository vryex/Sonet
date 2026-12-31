package com.music.spotui.data.offline

import com.music.spotui.data.entity.SongsModel

/**
 * Whether a song counts as "not available" in a list: Spotify marks it unplayable
 * (region, removed) or its download failed / found no recording (the "!" badge).
 * A downloaded song can still be listened to offline, so it never counts.
 */
fun isUnavailable(song: SongsModel, status: OfflineStatus?, downloaded: Boolean): Boolean {
    if (downloaded) return false
    if (!song.playable) return true
    return status == OfflineStatus.Failed || status == OfflineStatus.Unavailable
}

/** [isUnavailable] against the live download state of the phone. */
fun isUnavailable(song: SongsModel): Boolean =
    isUnavailable(song, OfflineStore.status[song.spotifyTrackId], OfflineStore.isDownloaded(song.spotifyTrackId))
