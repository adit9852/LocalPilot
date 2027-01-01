package com.example.localpilot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.localpilot.ui.theme.LocalPilotTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        HandsFree.load(this)
        enableEdgeToEdge()
        setContent {
            LocalPilotTheme {
                ChatScreen() // handles the status bar and keyboard spacing itself
            }
        }
    }

    override fun onStart() {
        super.onStart()
        HandsFree.appVisible.value = true
    }

    override fun onResume() {
        super.onResume()
        HandsFree.sync(this)
    }

    override fun onStop() {
        super.onStop()
        // Turning the phone also stops the activity for a moment. That isn't leaving the app.
        if (!isChangingConfigurations) HandsFree.appVisible.value = false
    }
}
