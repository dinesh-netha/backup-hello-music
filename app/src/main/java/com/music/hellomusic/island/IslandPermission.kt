package com.music.hellomusic.island

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.music.hellomusic.data.settings.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * "Display over other apps", which Android lets only the listener switch on.
 *
 * The island is on by default but draws nothing until this is allowed. It is
 * asked for once, the first time music plays with the app open, and after that
 * only from Settings.
 */
object IslandPermission {

    private val _granted = MutableStateFlow(false)
    val granted: StateFlow<Boolean> = _granted.asStateFlow()

    private val _offer = MutableStateFlow(false)

    /** Whether the app should be asking the listener right now. */
    val offer: StateFlow<Boolean> = _offer.asStateFlow()

    /** Asks Android again. Cheap enough to call whenever the answer might have changed. */
    fun refresh(context: Context): Boolean {
        val allowed = Settings.canDrawOverlays(context)
        _granted.value = allowed
        if (allowed) _offer.value = false
        return allowed
    }

    /** Music is playing and only the permission is missing. Asks, if it hasn't been asked before. */
    internal fun offerOnce() {
        if (!AppSettings.dynamicIslandOffered.value) _offer.value = true
    }

    /** Offers "Display over other apps" on app launch when Dynamic Island is enabled but permission is missing. */
    internal fun offerOnLaunch(context: Context) {
        if (AppSettings.dynamicIsland.value && !refresh(context)) {
            _offer.value = true
        }
    }

    fun accept(context: Context) {
        AppSettings.setDynamicIslandOffered()
        _offer.value = false
        request(context)
    }

    fun decline() {
        AppSettings.setDynamicIslandOffered()
        AppSettings.setDynamicIsland(false)
        _offer.value = false
    }

    /** Opens the system page with the switch on it. */
    fun request(context: Context) {
        val page = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Some builds leave the per-app page out; the list of every app is always there.
        runCatching { context.startActivity(page) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
}
