package com.music.hellomusic.ui.components

import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.music.hellomusic.R
import com.music.hellomusic.data.model.Song
import com.music.hellomusic.ui.components.backdrop.Backdrop
import com.music.hellomusic.ui.player.OfficialSongInfoContent
import dev.chrisbanes.haze.HazeState

/**
 * Allows [SongActionsMenu] to present Song Info in the main window overlay so
 * it samples [Backdrop] / [HazeState] with the exact same white frosted Liquid
 * Glass shader as the 3-dots menu bar.
 */
internal val LocalSongInfoOpener = staticCompositionLocalOf<((Song) -> Unit)?> { null }

@Composable
internal fun ProvideSongInfoOpener(
    onOpen: (Song) -> Unit,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalSongInfoOpener provides onOpen, content = content)
}

/**
 * In-window white frosted Liquid Glass Song Info card using [menuBarWhiteGlass].
 */
@Composable
internal fun SongInfoOverlay(
    song: Song,
    backdrop: Backdrop?,
    hazeState: HazeState?,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.28f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .padding(horizontal = 16.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        val cardShape = RoundedCornerShape(28.dp).continuous()
        val scroll = rememberScrollState()
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .menuBarWhiteGlass(
                    shape = cardShape,
                    backdrop = backdrop,
                    hazeState = hazeState,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(scroll)
                    .padding(horizontal = 18.dp, vertical = 18.dp),
            ) {
                OfficialSongInfoContent(song = song, lightFrost = true)
            }

            HorizontalDivider(color = Color.Black.copy(alpha = 0.08f))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.done),
                    color = Color(0xFF141416),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * Fallback dialog when [SongInfoDialog] is shown outside a backdrop-backed host.
 */
@Composable
internal fun SongInfoDialog(song: Song, onDismiss: () -> Unit) {
    val scroll = rememberScrollState()
    val cardShape = RoundedCornerShape(28.dp)
    val frostBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFFBF9).copy(alpha = 0.88f),
            Color(0xFFF3F3F7).copy(alpha = 0.84f),
        ),
    )

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && window != null) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply {
                    blurBehindRadius = 48
                }
            }
        }

        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = 24.dp,
                    shape = cardShape,
                    ambientColor = Color.Black.copy(alpha = 0.24f),
                    spotColor = Color.Black.copy(alpha = 0.24f),
                )
                .clip(cardShape)
                .background(frostBrush, cardShape)
                .border(0.75.dp, Color.White.copy(alpha = 0.85f), cardShape),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(scroll)
                    .padding(horizontal = 18.dp, vertical = 18.dp),
            ) {
                OfficialSongInfoContent(song = song, lightFrost = true)
            }

            HorizontalDivider(color = Color.Black.copy(alpha = 0.08f))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.done),
                    color = Color(0xFF141416),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
