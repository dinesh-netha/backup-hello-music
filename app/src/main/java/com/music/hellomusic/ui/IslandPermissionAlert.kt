package com.music.hellomusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.hellomusic.R
import com.music.hellomusic.island.IslandPermission
import com.music.hellomusic.ui.components.ConfirmationAlert
import dev.chrisbanes.haze.HazeState

/**
 * Offers the Dynamic Island the first time music plays, and never again: saying
 * no turns the setting off, where it can be turned back on. The question comes
 * before the system page rather than sending anyone there unannounced, since
 * that page says only "Display over other apps" and not what for.
 */
@Composable
fun IslandPermissionAlert(hazeState: HazeState) {
    val offered by IslandPermission.offer.collectAsStateWithLifecycle()
    if (!offered) return
    val context = LocalContext.current
    ConfirmationAlert(
        hazeState = hazeState,
        title = stringResource(R.string.dynamic_island_offer_title),
        description = stringResource(R.string.dynamic_island_offer_message),
        confirmLabel = stringResource(R.string.enable),
        onConfirm = { IslandPermission.accept(context) },
        onDismiss = IslandPermission::decline,
    )
}
