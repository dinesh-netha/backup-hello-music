package com.music.hellomusic.island

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Provides a [android.view.WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY]
 * window token so the Dynamic Island around the front camera sits above Android's
 * status bar and receives direct taps.
 *
 * Receives no accessibility events and cannot inspect window content
 * (`accessibilityEventTypes=""`, `canRetrieveWindowContent="false"`).
 */
class IslandAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        _service.value = this
        IslandPermission.refresh(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        if (_service.value === this) _service.value = null
        IslandPermission.refresh(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (_service.value === this) _service.value = null
        super.onDestroy()
    }

    companion object {
        private val _service = MutableStateFlow<IslandAccessibilityService?>(null)
        internal val service: StateFlow<IslandAccessibilityService?> = _service.asStateFlow()
    }
}
