package com.example.localpilot

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

/** Everything the app may ask for, with the reason shown in our own popup first. */
enum class AppPermission(val title: String, val reason: String, val systemName: String?) {
    MICROPHONE(
        "Microphone", "So LocalPilot can hear what you ask.", Manifest.permission.RECORD_AUDIO
    ),
    CONTACTS(
        "Contacts", "To find the person you want to call or message.", Manifest.permission.READ_CONTACTS
    ),
    PHONE(
        "Phone", "To start a call after you confirm it.", Manifest.permission.CALL_PHONE
    ),

    /** Granted on a Settings page rather than in a system popup. */
    OVERLAY(
        "Show over other apps", "To keep the listening bubble on screen while you use other apps.", null
    );

    fun isGranted(context: Context): Boolean = when {
        systemName != null -> ContextCompat.checkSelfPermission(context, systemName) ==
            PackageManager.PERMISSION_GRANTED
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> Settings.canDrawOverlays(context)
        else -> true
    }
}
