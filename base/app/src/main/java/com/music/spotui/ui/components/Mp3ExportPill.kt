package com.music.spotui.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myspoti.engine.R
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.integration.compose.placeholder
import com.music.spotui.data.offline.Mp3Export
import com.music.spotui.ui.immersive.Immersive
import com.music.spotui.ui.immersive.shell.immersiveGlassSurface
import com.music.spotui.ui.navigation.isImmersive
import com.music.spotui.ui.theme.AppAccent
import com.music.spotui.ui.theme.AppMuted
import com.music.spotui.ui.theme.AppText
import com.music.spotui.ui.theme.tone

/**
 * "Guardando MP3…": the export progress, dropping from the top like the
 * downloaded pill, in the active look. One pill per export in flight.
 */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun Mp3ExportPill() {
    val immersive = isImmersive()
    val job = Mp3Export.jobs.values.firstOrNull()
    Box(
        Modifier.fillMaxSize().statusBarsPadding()
            .padding(top = 64.dp, start = 16.dp, end = 16.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedVisibility(
            visible = job != null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
        ) {
            if (job != null) {
                val style = com.music.spotui.data.preferences.StylePref.params
                val shape = if (style.pillPlayer) CircleShape else RoundedCornerShape(style.corner.dp)
                val surface = if (immersive) Modifier.immersiveGlassSurface(shape)
                else Modifier.clip(shape).background(tone(0xFF282828)).border(1.dp, tone(0xFF3A3A3A), shape)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().then(surface)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Box(
                        Modifier.size(42.dp).clip(RoundedCornerShape(style.coverCorner.dp)).background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        GlideImage(
                            model = job.coverUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            loading = placeholder(R.drawable.sonet_symbol),
                            failure = placeholder(R.drawable.sonet_symbol),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(
                            job.title,
                            color = if (immersive) Immersive.Text else AppText,
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            stringResource(
                                when (job.phase) {
                                    Mp3Export.Phase.DOWNLOADING -> R.string.mp3_downloading_pill
                                    Mp3Export.Phase.EXPORTING -> R.string.mp3_exporting_pill
                                    Mp3Export.Phase.DONE -> R.string.mp3_done_pill
                                    Mp3Export.Phase.FAILED -> R.string.mp3_failed_pill
                                },
                            ),
                            color = if (immersive) Immersive.TextSecondary else AppMuted,
                            fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (job.phase == Mp3Export.Phase.DOWNLOADING || job.phase == Mp3Export.Phase.EXPORTING) {
                            val bar = Modifier.fillMaxWidth().padding(top = 6.dp)
                            if (job.progress >= 0f) {
                                LinearProgressIndicator(
                                    progress = { job.progress },
                                    modifier = bar, color = AppAccent,
                                )
                            } else {
                                LinearProgressIndicator(modifier = bar, color = AppAccent)
                            }
                        }
                    }
                }
            }
        }
    }
}
