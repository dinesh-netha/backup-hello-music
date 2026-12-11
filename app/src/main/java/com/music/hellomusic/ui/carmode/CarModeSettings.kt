package com.music.hellomusic.ui.carmode

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How much the Car Mode backdrop moves.
 *
 * All three draw the same artwork-derived mesh the player uses
 * ([com.music.hellomusic.ui.player.MeshGradientBackground]); they differ only
 * in how much it drifts.
 */
enum class CarBackgroundMotion {
    /** The player's own drift, orbiting continuously. For a parked car. */
    CINEMATIC,

    /** The same mesh, drifting a few times slower. */
    SUBTLE,

    /** The artwork's colours, crossfading on a track change and otherwise still. */
    STATIC,
}

/**
 * Car Mode's own preferences and its on-screen state.
 *
 * Kept apart from AppSettings because none of it is part of a backup or
 * export: which car this phone pairs with is a fact about this phone.
 */
object CarModeSettings {
    private const val PREFS = "hellomusic_car_mode"
    private const val KEY_MOTION = "background_motion"
    private const val KEY_AUTO_LAUNCH = "auto_launch"
    private const val KEY_VEHICLES = "known_vehicles"

    private var prefs: SharedPreferences? = null

    private val _motion = MutableStateFlow(CarBackgroundMotion.CINEMATIC)

    /** The backdrop the driver picked. What is drawn is [effectiveMotion] of it. */
    val motion: StateFlow<CarBackgroundMotion> = _motion.asStateFlow()

    private val _autoLaunch = MutableStateFlow(false)

    /** Open Car Mode when a recognised vehicle connects over Bluetooth. */
    val autoLaunch: StateFlow<Boolean> = _autoLaunch.asStateFlow()

    private val _knownVehicles = MutableStateFlow<Set<String>>(emptySet())

    /** Bluetooth addresses the driver has marked as their car. */
    val knownVehicles: StateFlow<Set<String>> = _knownVehicles.asStateFlow()

    private val _open = MutableStateFlow(false)

    /** Whether Car Mode is on screen. Process-wide so a vehicle connecting can raise it. */
    val open: StateFlow<Boolean> = _open.asStateFlow()

    private val _parked = MutableStateFlow(false)

    /**
     * The driver has said the car is parked, for this Car Mode session only.
     *
     * A phone has no reliable way to know whether the car it is in is moving,
     * so this is the only thing that unlocks a moving backdrop: until it is
     * set, and again every time Car Mode opens, the backdrop is [STATIC].
     */
    val parked: StateFlow<Boolean> = _parked.asStateFlow()

    /** Set when the last open came from a vehicle connecting rather than a tap. */
    var openedAutomatically: Boolean = false
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        _motion.value = p.getString(KEY_MOTION, null)
            ?.let { name -> CarBackgroundMotion.entries.firstOrNull { it.name == name } }
            ?: CarBackgroundMotion.CINEMATIC
        _autoLaunch.value = p.getBoolean(KEY_AUTO_LAUNCH, false)
        _knownVehicles.value = p.getStringSet(KEY_VEHICLES, emptySet()).orEmpty().toSet()
    }

    fun setMotion(motion: CarBackgroundMotion) {
        _motion.value = motion
        prefs?.edit()?.putString(KEY_MOTION, motion.name)?.apply()
    }

    fun setAutoLaunch(on: Boolean) {
        _autoLaunch.value = on
        prefs?.edit()?.putBoolean(KEY_AUTO_LAUNCH, on)?.apply()
    }

    fun rememberVehicle(address: String) {
        if (address.isBlank() || address in _knownVehicles.value) return
        val next = _knownVehicles.value + address
        _knownVehicles.value = next
        prefs?.edit()?.putStringSet(KEY_VEHICLES, next)?.apply()
    }

    fun forgetVehicles() {
        _knownVehicles.value = emptySet()
        prefs?.edit()?.remove(KEY_VEHICLES)?.apply()
    }

    fun setParked(parked: Boolean) {
        _parked.value = parked
    }

    fun openCarMode(automatically: Boolean = false) {
        if (_open.value) return
        openedAutomatically = automatically
        _parked.value = false
        _open.value = true
    }

    fun closeCarMode() {
        _open.value = false
        _parked.value = false
        openedAutomatically = false
    }

    /**
     * What is actually drawn: [STATIC] unless the driver has said the car is
     * parked, and [CINEMATIC] eased to [SUBTLE] on hardware that would struggle.
     */
    fun effectiveMotion(chosen: CarBackgroundMotion, parked: Boolean, lowPower: Boolean): CarBackgroundMotion = when {
        !parked -> CarBackgroundMotion.STATIC
        lowPower && chosen == CarBackgroundMotion.CINEMATIC -> CarBackgroundMotion.SUBTLE
        else -> chosen
    }
}
