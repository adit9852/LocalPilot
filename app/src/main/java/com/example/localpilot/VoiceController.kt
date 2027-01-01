package com.example.localpilot

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

/** Call from the main thread: SpeechRecognizer requires it. */
class VoiceController(context: Context, private var useOnDeviceRecognizer: Boolean = false) {

    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val mainThread = Handler(Looper.getMainLooper())

    var onError: (String) -> Unit = {}
    var onResult: (String) -> Unit = {}
    var onListenChange: (Boolean) -> Unit = {}

    /** The words heard so far. */
    var onPartial: (String) -> Unit = {}

    /** How loud the microphone input is, from 0 to 1. */
    var onLevel: (Float) -> Unit = {}
    var onSpeechDone: () -> Unit = {}

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.getDefault()
                tts?.setOnUtteranceProgressListener(speechProgress)
                ttsReady = true
            }
        }
    }

    fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            fail("Speech recognition isn't available on this phone")
            return
        }

        recognizer?.destroy()
        tts?.stop()

        recognizer = createRecognizer().apply { setRecognitionListener(listener) }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            // Must be a string such as "en-IN", not a Locale object.
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, PREFER_OFFLINE)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }

        onListenChange(true)
        recognizer?.startListening(intent)
    }

    /** Stops recording. Whatever was said so far still arrives through [onResult]. */
    fun stopListening() {
        recognizer?.stopListening()
        onListenChange(false)
    }

    /** Stops at once and drops whatever was heard. */
    fun cancel() {
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
        onListenChange(false)
    }

    /** Returns false if nothing will be spoken. */
    fun speak(text: String): Boolean {
        if (!ttsReady || text.isBlank()) return false
        return tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis") == TextToSpeech.SUCCESS
    }

    fun onDestroy() {
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsReady = false
    }

    private fun createRecognizer(): SpeechRecognizer {
        if (useOnDeviceRecognizer && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        ) {
            return SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
        }
        return SpeechRecognizer.createSpeechRecognizer(appContext)
    }

    private val speechProgress = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {}
        override fun onDone(utteranceId: String?) {
            mainThread.post { onSpeechDone() }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            mainThread.post { onSpeechDone() }
        }
    }

    private fun fail(message: String) {
        onListenChange(false)
        onError(message)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {
            // Recognizers report roughly -2 (quiet) to 10 (loud).
            onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
        }

        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            if (!text.isNullOrBlank()) onPartial(text)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onError(error: Int) {
            Log.w(TAG, "Speech recognition error code: $error")
            if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
            ) {
                useOnDeviceRecognizer = false // use the phone's normal recognizer next time
            }
            fail(messageFor(error))
        }

        override fun onResults(results: Bundle?) {
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()

            if (text.isBlank()) {
                fail(messageFor(SpeechRecognizer.ERROR_NO_MATCH))
            } else {
                onListenChange(false)
                onResult(text)
            }
        }
    }

    private fun messageFor(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that. Tap the mic and try again."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Allow microphone access to use voice."
        SpeechRecognizer.ERROR_AUDIO -> "Couldn't record audio. Another app may be using the mic."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice input is busy. Try again in a moment."
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
        SpeechRecognizer.ERROR_SERVER -> "Voice input couldn't reach the speech service."
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
            "Offline speech for ${Locale.getDefault().displayName} isn't installed on this phone."
        else -> "Voice input stopped (error $error). Try again."
    }

    private companion object {
        const val TAG = "VoiceController"

        // true asks for on-device recognition, which needs the phone's offline language pack.
        // false lets the speech service use the internet.
        const val PREFER_OFFLINE = true
    }
}
