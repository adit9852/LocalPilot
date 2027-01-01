package com.example.localpilot

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The "listen over other apps" setting, shared by the app and [HandsFreeService]. */
object HandsFree {
    private const val PREFS = "settings"
    private const val KEY_ENABLED = "hands_free"

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    /** True while LocalPilot itself is on screen. The bubble only shows when this is false. */
    val appVisible = MutableStateFlow(true)

    fun load(context: Context) {
        _enabled.value = prefs(context).getBoolean(KEY_ENABLED, false)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        _enabled.value = enabled
    }

    /**
     * Starts or stops the service to match the setting. Call it while the app is on screen:
     * Android doesn't allow a microphone service to start from the background.
     */
    fun sync(context: Context) {
        val service = Intent(context, HandsFreeService::class.java)
        val canRun = AppPermission.MICROPHONE.isGranted(context) &&
            AppPermission.OVERLAY.isGranted(context)
        if (!_enabled.value || !canRun) {
            context.stopService(service)
            return
        }
        try {
            ContextCompat.startForegroundService(context, service)
        } catch (e: IllegalStateException) {
            Log.w("HandsFree", "Couldn't start hands-free", e)
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
