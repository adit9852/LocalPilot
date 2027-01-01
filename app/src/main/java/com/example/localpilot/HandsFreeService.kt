package com.example.localpilot

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Shows the bubble and keeps listening while other apps are open.
 * It acts only on phrases [CommandMatcher] recognises. Everything else is ignored.
 */
class HandsFreeService : Service() {

    private val scope = MainScope()
    private lateinit var voice: VoiceController
    private lateinit var actions: ActionExecutor
    private lateinit var overlay: OverlayWindows

    private var active = false // the bubble is on screen
    private var paused = false
    private var pendingCall: Contact? = null
    private var listenJob: Job? = null
    private var cardJob: Job? = null
    private var startedAt = 0L
    private var quickFailures = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        actions = ActionExecutor(this)
        overlay = OverlayWindows(this, onTap = ::togglePause, onLongPress = ::turnOff)
        voice = VoiceController(this, useOnDeviceRecognizer = true).apply {
            onLevel = { overlay.bubble.level = it }
            onResult = ::handle
            onError = ::retryAfter
            onSpeechDone = { if (active) listenIn(300) }
        }
        scope.launch {
            HandsFree.appVisible.collect { visible -> if (visible) deactivate() else activate() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TURN_OFF) {
            turnOff()
            return START_NOT_STICKY
        }
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } catch (e: RuntimeException) {
            // Android refuses if the app left the screen or the mic permission was removed.
            Log.w(TAG, "Couldn't keep listening in the background", e)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        deactivate()
        scope.cancel()
        voice.onDestroy()
        super.onDestroy()
    }

    private fun activate() {
        if (active || !AppPermission.OVERLAY.isGranted(this)) return
        active = true
        overlay.show()
        overlay.bubble.listening = !paused
        listenIn(2_000) // lets the app finish speaking first
    }

    private fun deactivate() {
        active = false
        pendingCall = null
        listenJob?.cancel()
        voice.cancel()
        overlay.hide()
    }

    private fun togglePause() {
        paused = !paused
        overlay.bubble.listening = !paused
        if (paused) {
            listenJob?.cancel()
            voice.cancel()
            showBriefly("Paused. Tap the bubble to listen again.")
        } else {
            showBriefly("Listening")
            listenIn(0)
        }
    }

    private fun turnOff() {
        HandsFree.setEnabled(this, false)
        Toast.makeText(this, "Hands-free is off. Turn it on again in LocalPilot.", Toast.LENGTH_LONG).show()
        stopSelf()
    }

    private fun listenIn(millis: Long) {
        listenJob?.cancel()
        if (!active || paused) return
        listenJob = scope.launch {
            delay(millis)
            // Leave the microphone alone during phone and WhatsApp calls.
            val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            while (audio.mode != AudioManager.MODE_NORMAL) {
                overlay.bubble.listening = false
                delay(3_000)
            }
            overlay.bubble.listening = true
            startedAt = SystemClock.elapsedRealtime()
            voice.startListening()
        }
    }

    /** Silence is normal here. If listening keeps failing straight away, wait longer each time. */
    private fun retryAfter(message: String) {
        val failedFast = SystemClock.elapsedRealtime() - startedAt < 1_500
        quickFailures = if (failedFast) quickFailures + 1 else 0
        if (quickFailures == 5) showBriefly(message)
        listenIn(minOf(300L shl minOf(quickFailures, 7), 30_000L))
    }

    private fun handle(heard: String) {
        quickFailures = 0
        pendingCall?.let { contact ->
            when (CommandMatcher.yesOrNo(heard)) {
                true -> return placeCall(contact)
                false -> return cancelCall()
                null -> Unit
            }
        }

        val action = CommandMatcher.match(heard) ?: return listenIn(250)
        pendingCall = null // a new command replaces an unanswered call
        if (actions.missingPermission(action) != null) {
            return say("Open LocalPilot first so you can allow contacts.")
        }
        scope.launch {
            when (val result = withContext(Dispatchers.Default) { actions.run(action) }) {
                is ActionResult.Done -> say(result.text)
                is ActionResult.ConfirmCall -> askToCall(result.contact)
            }
        }
    }

    private fun askToCall(contact: Contact) {
        pendingCall = contact
        say(
            "Call ${contact.name}?",
            listOf("Call" to { placeCall(contact) }, "Cancel" to { cancelCall() }),
            visibleFor = 12_000
        )
    }

    private fun placeCall(contact: Contact) {
        pendingCall = null
        voice.cancel()
        showBriefly(actions.placeCall(contact))
        listenIn(4_000)
    }

    private fun cancelCall() {
        pendingCall = null
        voice.cancel()
        overlay.hideCard()
        listenIn(300)
    }

    private fun say(
        text: String,
        buttons: List<Pair<String, () -> Unit>> = emptyList(),
        visibleFor: Long = 4_000
    ) {
        if (!active) return
        showBriefly(text, buttons, visibleFor)
        // Don't listen while speaking, or the app would hear itself. onSpeechDone resumes sooner.
        listenIn(if (voice.speak(text)) 8_000 else 300)
    }

    private fun showBriefly(
        text: String,
        buttons: List<Pair<String, () -> Unit>> = emptyList(),
        visibleFor: Long = 4_000
    ) {
        overlay.showCard(text, buttons)
        cardJob?.cancel()
        cardJob = scope.launch {
            delay(visibleFor)
            overlay.hideCard()
            pendingCall = null
        }
    }

    private fun notification() = run {
        NotificationManagerCompat.from(this).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName("Hands-free listening")
                .build()
        )
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val turnOff = PendingIntent.getService(
            this, 1,
            Intent(this, HandsFreeService::class.java).setAction(ACTION_TURN_OFF),
            PendingIntent.FLAG_IMMUTABLE
        )
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle("LocalPilot is listening for commands")
            .setContentIntent(openApp)
            .addAction(0, "Turn off", turnOff)
            .setOngoing(true)
            .build()
    }

    private companion object {
        const val TAG = "HandsFreeService"
        const val CHANNEL = "hands_free"
        const val NOTIFICATION_ID = 1
        const val ACTION_TURN_OFF = "com.example.localpilot.TURN_OFF"
    }
}
