package com.music.spotui.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import app.myspoti.engine.R
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.integration.compose.placeholder
import com.music.spotui.data.offline.OfflineStore
import com.music.spotui.data.offline.OfflineTrack
import com.music.spotui.ui.immersive.Immersive
import com.music.spotui.ui.immersive.shell.immersiveGlassSurface
import com.music.spotui.ui.navigation.isImmersive
import com.music.spotui.ui.theme.AppMuted
import com.music.spotui.ui.theme.AppText
import com.music.spotui.ui.theme.tone
import kotlinx.coroutines.delay

/**
 * "Descargada · lista sin conexión": a pill dropping from the top, like a message notification, when a download finishes, in the
 * active look's own language — Liquid Glass (immersiveGlassSurface, the mini player's capsule)
 * in Immersive, the Classic look's dark card in Classic. It watches [OfflineStore.tracks], the
 * state every download lands in when it succeeds (a failure never adds a track, so it never
 * shows); the downloads already there at launch are the baseline, not news. Downloads finishing
 * while it is up fold into the same pill as a count instead of stacking, and it leaves by
 * itself after a few seconds.
 */
@Composable
fun DownloadDonePill() {
    val immersive = isImmersive()
    var known by remember { mutableStateOf<Set<String>?>(null) }
    var latest by remember { mutableStateOf<OfflineTrack?>(null) }
    var count by remember { mutableIntStateOf(0) }
    var showKey by remember { mutableIntStateOf(0) }
    val ids = OfflineStore.tracks.keys.toSet()
    LaunchedEffect(ids) {
        val before = known
        known = ids
        if (before == null) return@LaunchedEffect
        val fresh = ids - before
        if (fresh.isEmpty()) return@LaunchedEffect
        latest = fresh.mapNotNull { OfflineStore.tracks[it] }.maxByOrNull { it.addedAt } ?: return@LaunchedEffect
        count = if (showKey > 0 && count > 0) count + fresh.size else fresh.size
        showKey++
    }
    LaunchedEffect(showKey) {
        if (showKey == 0) return@LaunchedEffect
        delay(3_600)
        count = 0
        latest = null
    }
    val track = latest
    // Like a message notification: it drops in from the top edge and leaves back up.
    Box(
        Modifier.fillMaxSize().statusBarsPadding()
            .padding(top = 10.dp, start = 16.dp, end = 16.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedVisibility(
            visible = track != null && count > 0,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
        ) {
            if (track != null) Pill(track, count, immersive)
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun Pill(track: OfflineTrack, count: Int, immersive: Boolean) {
    val style = com.music.spotui.data.preferences.StylePref.params
    val shape = if (style.pillPlayer) CircleShape else RoundedCornerShape(style.corner.dp)
    val surface = if (immersive) Modifier.immersiveGlassSurface(shape)
    else Modifier.clip(shape).background(tone(0xFF282828)).border(1.dp, tone(0xFF3A3A3A), shape)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().then(surface)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        // The song's own cover; the Sonet symbol only while it loads or if there is none.
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(style.coverCorner.dp)).background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            if (track.coverUrl.isNotBlank()) {
                GlideImage(
                    model = track.coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    loading = placeholder(R.drawable.sonet_symbol),
                    failure = placeholder(R.drawable.sonet_symbol),
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Image(
                    painterResource(R.drawable.sonet_symbol), contentDescription = null,
                    modifier = Modifier.fillMaxSize().padding(7.dp),
                )
            }
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(
                if (count > 1) stringResource(R.string.download_done_pill_count, count) else track.title,
                color = if (immersive) Immersive.Text else AppText,
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (count > 1) stringResource(R.string.download_done_pill_latest, track.title)
                else stringResource(R.string.download_done_pill),
                color = if (immersive) Immersive.TextSecondary else AppMuted,
                fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
