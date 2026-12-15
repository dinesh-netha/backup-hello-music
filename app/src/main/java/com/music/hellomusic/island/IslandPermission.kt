package com.music.hellomusic.island

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import com.music.hellomusic.data.settings.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Permissions for the Dynamic Island:
 * - [granted]: "Display over other apps" (`SYSTEM_ALERT_WINDOW`), sufficient when placed
 *   below the status bar.
 * - [touchGranted]: [IslandAccessibilityService] (`TYPE_ACCESSIBILITY_OVERLAY`), needed
 *   when wrapping around a front camera inside the status bar so Android's status bar
 *   does not swallow taps directly on the pill.
 */
object IslandPermission {

    enum class OfferKind {
        OVERLAY,
        TOUCH,
    }

    private val _granted = MutableStateFlow(false)
    val granted: StateFlow<Boolean> = _granted.asStateFlow()

    private val _touchGranted = MutableStateFlow(false)
    val touchGranted: StateFlow<Boolean> = _touchGranted.asStateFlow()

    private val _offerKind = MutableStateFlow<OfferKind?>(null)
    val offerKind: StateFlow<OfferKind?> = _offerKind.asStateFlow()

    /** Asks Android again. Cheap enough to call whenever the answer might have changed. */
    fun refresh(context: Context): Boolean {
        val overlayAllowed = Settings.canDrawOverlays(context)
        val a11yAllowed = isAccessibilityEnabled(context)
        _granted.value = overlayAllowed || a11yAllowed
        _touchGranted.value = a11yAllowed
        if (_granted.value && _offerKind.value == OfferKind.OVERLAY) _offerKind.value = null
        if (a11yAllowed && _offerKind.value == OfferKind.TOUCH) _offerKind.value = null
        return _granted.value
    }

    private fun isAccessibilityEnabled(context: Context): Boolean {
        if (IslandAccessibilityService.service.value != null) return true
        val expected = ComponentName(context, IslandAccessibilityService::class.java)
        val enabled = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        }.getOrNull().orEmpty()
        if (enabled.isBlank()) return false
        return enabled.split(':').any { entry ->
            ComponentName.unflattenFromString(entry) == expected
        }
    }

    /** Music is playing and the overlay permission is missing. Asks once. */
    internal fun offerOnce() {
        if (!AppSettings.dynamicIslandOffered.value) _offerKind.value = OfferKind.OVERLAY
    }

    /**
     * The island is drawn around a camera inside the status bar, where Android's
     * status bar eats direct taps unless [IslandAccessibilityService] is active.
     * Offers the one-time Accessibility prompt.
     */
    internal fun offerTouchOnce() {
        if (!AppSettings.dynamicIslandTouchOffered.value && _offerKind.value == null) {
            _offerKind.value = OfferKind.TOUCH
        }
    }

    fun accept(context: Context) {
        AppSettings.setDynamicIslandOffered()
        _offerKind.value = null
        request(context)
    }

    fun decline() {
        AppSettings.setDynamicIslandOffered()
        AppSettings.setDynamicIsland(false)
        _offerKind.value = null
    }

    fun acceptTouch(context: Context) {
        AppSettings.setDynamicIslandTouchOffered()
        _offerKind.value = null
        requestTouch(context)
    }

    /** Fallback for listeners who skip Accessibility: moves the island below the status bar so every tap lands. */
    fun placeBelowStatusBarInstead() {
        AppSettings.setDynamicIslandTouchOffered()
        AppSettings.setDynamicIslandBelowBar(true)
        _offerKind.value = null
    }

    fun dismissTouchOffer() {
        AppSettings.setDynamicIslandTouchOffered()
        _offerKind.value = null
    }

    /** Opens the "Display over other apps" system page. */
    fun request(context: Context) {
        val page = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(page) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    /** Opens Accessibility Settings highlighted on [IslandAccessibilityService]. */
    fun requestTouch(context: Context) {
        val component = ComponentName(context.packageName, IslandAccessibilityService::class.java.name).flattenToString()
        val highlighted = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(EXTRA_FRAGMENT_ARG_KEY, component)
            putExtra(
                EXTRA_SHOW_FRAGMENT_ARGUMENTS,
                Bundle().apply { putString(EXTRA_FRAGMENT_ARG_KEY, component) },
            )
        }
        runCatching { context.startActivity(highlighted) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    /** Opens Hello Music's App info screen (where Android 13+ puts "⋮ → Allow restricted settings"). */
    fun openAppInfo(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    private const val EXTRA_FRAGMENT_ARG_KEY = ":settings:fragment_args_key"
    private const val EXTRA_SHOW_FRAGMENT_ARGUMENTS = ":settings:show_fragment_args"
}
