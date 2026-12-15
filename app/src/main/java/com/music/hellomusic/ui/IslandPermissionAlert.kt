package com.music.hellomusic.ui

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.hellomusic.R
import com.music.hellomusic.island.IslandPermission
import com.music.hellomusic.ui.components.AlertAction
import com.music.hellomusic.ui.components.AlertRule
import com.music.hellomusic.ui.components.AlertScaffold
import com.music.hellomusic.ui.components.ConfirmationAlert
import dev.chrisbanes.haze.HazeState

/**
 * Offers the Dynamic Island permissions when music plays:
 * - [IslandPermission.OfferKind.OVERLAY] when "Display over other apps" is missing.
 * - [IslandPermission.OfferKind.TOUCH] when the island wraps a status-bar camera cutout
 *   and needs [com.music.hellomusic.island.IslandAccessibilityService] so Android's
 *   status bar does not block taps directly on the pill.
 */
@Composable
fun IslandPermissionAlert(hazeState: HazeState) {
    val kind by IslandPermission.offerKind.collectAsStateWithLifecycle()
    val current = kind ?: return
    val context = LocalContext.current

    when (current) {
        IslandPermission.OfferKind.OVERLAY -> {
            ConfirmationAlert(
                hazeState = hazeState,
                title = stringResource(R.string.dynamic_island_offer_title),
                description = stringResource(R.string.dynamic_island_offer_message),
                confirmLabel = stringResource(R.string.enable),
                onConfirm = { IslandPermission.accept(context) },
                onDismiss = IslandPermission::decline,
            )
        }

        IslandPermission.OfferKind.TOUCH -> {
            AlertScaffold(
                hazeState = hazeState,
                onDismiss = IslandPermission::dismissTouchOffer,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 19.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.dynamic_island_touch_offer_title),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.W600,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.dynamic_island_touch_offer_message),
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                }
                AlertRule()
                AlertAction(
                    label = stringResource(R.string.dynamic_island_open_accessibility),
                    emphasised = true,
                    onClick = { IslandPermission.acceptTouch(context) },
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    AlertRule()
                    AlertAction(
                        label = stringResource(R.string.dynamic_island_unlock_restricted),
                        emphasised = false,
                        onClick = { IslandPermission.openAppInfo(context) },
                    )
                }
                AlertRule()
                AlertAction(
                    label = stringResource(R.string.dynamic_island_use_below_bar),
                    emphasised = false,
                    onClick = IslandPermission::placeBelowStatusBarInstead,
                )
                AlertRule()
                AlertAction(
                    label = stringResource(R.string.cancel),
                    emphasised = false,
                    onClick = IslandPermission::dismissTouchOffer,
                )
            }
        }
    }
}
