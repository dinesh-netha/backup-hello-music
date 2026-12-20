package com.music.hellomusic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.hellomusic.R
import com.music.hellomusic.auth.GoogleAccountSession
import com.music.hellomusic.auth.YouTubeProfile
import com.music.hellomusic.ui.components.backdrop.Backdrop
import com.music.hellomusic.ui.icons.SfIcons
import dev.chrisbanes.haze.HazeState

/**
 * Liquid Glass account & profile selector morphed directly out of the tapped
 * top-bar Account avatar (or Settings account row).
 *
 * Uses [IosMenuPopover] ("With Peak" physics, liquid metaball neck snap, curved
 * lens rim refraction, 105ms selection-lift on choice, and reverse-morph back
 * into the circular avatar button on outside tap / Back / Escape).
 */
@Composable
fun AccountProfileSelector(
    visible: Boolean,
    anchor: Rect?,
    activeAvatarUrl: String?,
    accounts: List<GoogleAccountSession>,
    activeAccountId: String?,
    activeProfileId: String?,
    backdrop: Backdrop?,
    hazeState: HazeState,
    onSelect: (GoogleAccountSession, YouTubeProfile) -> Unit,
    onAddAccount: () -> Unit,
    onRemoveAccount: (GoogleAccountSession) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    var managing by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (!visible) managing = false
    }

    IosMenuPopover(
        item = Unit.takeIf { visible },
        anchor = anchor,
        onDismiss = onDismiss,
        backdrop = backdrop,
        hazeState = hazeState,
        panelWidth = LIQUID_ACCOUNT_PANEL_WIDTH,
        useNavBarGlass = true,
        hideAnchorWhileOpen = false,
        collapsedTrigger = null,
    ) {
        val baseColors = iosMenuColors()
        val navGlassActive = LocalLiquidGlassEnabled.current && isGlassSupported()
        val navFg = if (navGlassActive) glassContentColor() else baseColors.label
        val colors = if (navGlassActive) {
            baseColors.copy(
                label = navFg,
                secondaryLabel = navFg.copy(alpha = 0.65f),
                separator = navFg.copy(alpha = 0.12f),
                pressed = navFg.copy(alpha = 0.10f),
            )
        } else {
            baseColors
        }
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(scrollState),
        ) {
            Text(
                text = stringResource(
                    if (accounts.isNotEmpty()) R.string.switch_account else R.string.accounts,
                ),
                color = colors.label,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp),
            )

            if (accounts.isEmpty()) {
                IosMenuSeparator(colors)
                AccountActionRow(
                    label = stringResource(R.string.sign_in),
                    icon = SfIcons.Add,
                    colors = colors,
                    onClick = onAddAccount,
                )
                AccountActionRow(
                    label = stringResource(R.string.settings),
                    icon = SfIcons.Settings,
                    colors = colors,
                    onClick = onOpenSettings,
                )
            } else {
                accounts.forEach { account ->
                    val heading = account.email.ifBlank {
                        account.name.ifBlank { stringResource(R.string.accounts) }
                    }
                    Text(
                        text = heading,
                        color = colors.secondaryLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp),
                    )
                    account.profiles.forEach { profile ->
                        LiquidProfileRow(
                            profile = profile,
                            selected = account.accountId == activeAccountId && profile.profileId == activeProfileId,
                            managing = managing,
                            colors = colors,
                            onSelect = {
                                onSelect(account, profile)
                                onDismiss()
                            },
                            onRemove = { onRemoveAccount(account) },
                        )
                    }
                }

                IosMenuSeparator(colors)
                AccountActionRow(
                    label = stringResource(R.string.add_account),
                    icon = SfIcons.Add,
                    colors = colors,
                    onClick = onAddAccount,
                )
                // Toggles inline inside the open Liquid Glass panel without triggering selection-close
                InlineAccountToggleRow(
                    label = stringResource(R.string.manage_accounts),
                    active = managing,
                    colors = colors,
                    onClick = { managing = !managing },
                )
                AccountActionRow(
                    label = stringResource(R.string.settings),
                    icon = SfIcons.Settings,
                    colors = colors,
                    onClick = onOpenSettings,
                )
            }
        }
    }
}

@Composable
private fun AccountActionRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    colors: IosMenuColors,
    onClick: () -> Unit,
) {
    val menuHost = LocalIosMenuInteraction.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    DisposableEffect(pressed, menuHost) {
        if (pressed) menuHost?.setItemPressed(true)
        onDispose { if (pressed) menuHost?.setItemPressed(false) }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed) colors.pressed else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    menuHost?.markItemSelected()
                    onClick()
                },
            )
            .heightIn(min = 44.dp)
            .padding(start = 12.dp, end = 14.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.label,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            color = colors.label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 17.sp,
                lineHeight = 21.sp,
                letterSpacing = (-0.3).sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LiquidProfileRow(
    profile: YouTubeProfile,
    selected: Boolean,
    managing: Boolean,
    colors: IosMenuColors,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    val menuHost = LocalIosMenuInteraction.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    DisposableEffect(pressed, menuHost) {
        if (pressed) menuHost?.setItemPressed(true)
        onDispose { if (pressed) menuHost?.setItemPressed(false) }
    }
    val description = stringResource(if (selected) R.string.selected_account else R.string.switch_account)
    val destructiveRed = Color(0xFFFF453A)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed) colors.pressed else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = {
                    menuHost?.markItemSelected()
                    if (managing) onRemove() else onSelect()
                },
            )
            .semantics { contentDescription = description }
            .heightIn(min = 50.dp)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (profile.avatar != null) {
            AsyncImage(
                model = profile.avatar,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .thumbnailBorder(CircleShape),
            )
        } else {
            Icon(
                imageVector = SfIcons.AccountPlaceholder,
                contentDescription = null,
                modifier = Modifier.size(34.dp),
                tint = colors.secondaryLabel,
            )
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = profile.name,
                color = colors.label,
                fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = profile.handle.ifBlank {
                    stringResource(if (profile.isBrandAccount) R.string.brand_account else R.string.personal)
                },
                color = colors.secondaryLabel,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected && !managing) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = stringResource(R.string.selected_account),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp),
            )
        }
        if (managing) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.sign_out),
                color = destructiveRed,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun InlineAccountToggleRow(
    label: String,
    active: Boolean,
    colors: IosMenuColors,
    onClick: () -> Unit,
) {
    val menuHost = LocalIosMenuInteraction.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    DisposableEffect(pressed, menuHost) {
        if (pressed) menuHost?.setItemPressed(true)
        onDispose { if (pressed) menuHost?.setItemPressed(false) }
    }
    val fg = if (active) MaterialTheme.colorScheme.primary else colors.label

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed) colors.pressed else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .heightIn(min = 44.dp)
            .padding(start = 12.dp, end = 14.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (active) Icons.Rounded.Check else SfIcons.Close,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 17.sp,
                lineHeight = 21.sp,
                letterSpacing = (-0.3).sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
