package com.example.localpilot

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** [action] is set on replies to phone commands, so they can show its icon. */
data class Message(val text: String, val isUser: Boolean, val action: DeviceAction? = null)

data class ChatState(
    val ready: Boolean = false,
    val busy: Boolean = false,
    val messages: List<Message> = emptyList(),
    val error: String? = null,
    val isListening: Boolean = false,
    val heardSoFar: String = "",
    val permissionNeeded: AppPermission? = null,
    val callToConfirm: Contact? = null
)

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val executor = Executors.newSingleThreadExecutor()
    private val scope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())
    private val mutex = Mutex()

    private var engine: Engine? = null
    private var conversation: Conversation? = null

    private val _state = MutableStateFlow(ChatState())
    val state: StateFlow<ChatState> = _state.asStateFlow()

    private val _voiceLevel = MutableStateFlow(0f)
    val voiceLevel: StateFlow<Float> = _voiceLevel.asStateFlow()

    private val voice by lazy { VoiceController(app) }
    private val actions = ActionExecutor(app)

    // Waiting for a permission: the action, and whether to speak the reply.
    private var pendingAction: Pair<DeviceAction, Boolean>? = null

    init {
        voice.onListenChange = { listening ->
            _state.update { it.copy(isListening = listening, heardSoFar = "") }
            _voiceLevel.value = 0f
        }
        voice.onPartial = { text -> _state.update { it.copy(heardSoFar = text) } }
        voice.onLevel = { _voiceLevel.value = it }
        voice.onError = { errorText ->
            _state.update { it.copy(error = errorText) }
        }
        voice.onResult = { spokenText ->
            if (spokenText.isNotBlank()) {
                send(spokenText, speak = true)
            }
        }
    }

    fun load(modelPath: String, backend: Backend = Backend.CPU()) {
        scope.launch {
            mutex.withLock {
                if (engine?.engineConfig?.modelPath == modelPath) return@launch
                release()
                try {
                    val config = EngineConfig(
                        modelPath = modelPath,
                        backend = backend,
                        cacheDir = getApplication<Application>().cacheDir.path
                    )
                    engine = Engine(config).also { it.initialize() }
                    conversation = checkNotNull(engine).createConversation(
                        ConversationConfig(
                            systemInstruction = Contents.of(SYSTEM_PROMPT)
                        )
                    )
                    _state.update { it.copy(ready = true, error = null) }
                } catch (e: Exception) {
                    release()
                    _state.update { it.copy(error = e.message) }
                }
            }
        }
    }

    /** Returns false if the message wasn't accepted, so the text can stay in the input. */
    fun send(text: String, speak: Boolean = false): Boolean {
        if (_state.value.busy) return false
        val action = CommandMatcher.match(text)
        if (action != null) {
            runAction(text, action, speak)
            return true
        }

        if (!_state.value.ready) {
            _state.update { it.copy(error = "The model isn't ready yet. Try again in a moment.") }
            return false
        }

        scope.launch {
            if (!_state.value.ready || _state.value.busy) return@launch

            _state.update {
                it.copy(
                    busy = true,
                    messages = it.messages + Message(text, true) + Message("", false),
                    error = null
                )
            }

            var fullReply = ""
            try {
                val replies = checkNotNull(conversation).sendMessageAsync(text)
                replies.collect { chunk ->
                    fullReply += chunk
                    _state.update { currentState ->
                        val updatedMessages = currentState.messages.toMutableList()
                        if (updatedMessages.isNotEmpty()) {
                            val last = updatedMessages.removeAt(updatedMessages.lastIndex)
                            updatedMessages.add(last.copy(text = fullReply))
                        }
                        currentState.copy(messages = updatedMessages)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message) }
            } finally {
                _state.update { it.copy(busy = false) }
                if (speak) {
                    voice.speak(fullReply)
                }
            }
        }
        return true
    }

    // Uses viewModelScope because `scope` has one thread, which is blocked while the model loads.
    private fun runAction(text: String, action: DeviceAction, speak: Boolean) {
        _state.update { it.copy(messages = it.messages + Message(text, true), error = null) }

        val missing = actions.missingPermission(action)
        if (missing != null) {
            pendingAction = action to speak
            _state.update { it.copy(permissionNeeded = missing) }
        } else {
            execute(action, speak)
        }
    }

    private fun execute(action: DeviceAction, speak: Boolean) {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                when (val result = withContext(Dispatchers.Default) { actions.run(action) }) {
                    is ActionResult.Done -> reply(result.text, speak, action)
                    is ActionResult.ConfirmCall -> {
                        _state.update { it.copy(callToConfirm = result.contact) }
                        if (speak) voice.speak("Call ${result.contact.name}?")
                    }
                }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun reply(text: String, speak: Boolean, action: DeviceAction? = null) {
        _state.update { it.copy(messages = it.messages + Message(text, false, action)) }
        if (speak) voice.speak(text)
    }

    fun onCallAnswer(confirmed: Boolean) {
        val contact = _state.value.callToConfirm ?: return
        _state.update { it.copy(callToConfirm = null) }
        val text = if (confirmed) actions.placeCall(contact) else "Okay, I didn't call ${contact.name}."
        reply(text, speak = false, action = DeviceAction.Call(contact.name))
    }

    fun onPermissionResult(permission: AppPermission, granted: Boolean) {
        if (_state.value.permissionNeeded != permission) return
        _state.update { it.copy(permissionNeeded = null) }

        if (permission == AppPermission.MICROPHONE) {
            if (granted) startListening()
            return
        }
        val (action, speak) = pendingAction ?: return
        pendingAction = null
        if (granted) {
            execute(action, speak)
        } else {
            reply("I can't find people without access to your contacts.", speak, action)
        }
    }

    fun startListening() {
        if (_state.value.busy) return
        if (!AppPermission.MICROPHONE.isGranted(getApplication())) {
            _state.update { it.copy(permissionNeeded = AppPermission.MICROPHONE) }
            return
        }
        _state.update { it.copy(error = null) }
        voice.startListening()
    }

    /** When you leave the app, the floating bubble takes over the microphone. */
    fun onAppHidden() {
        if (_state.value.isListening) voice.cancel()
    }

    fun stopListening() {
        _state.update { it.copy(isListening = false) }
        voice.stopListening()
    }

    private suspend fun release() {
        _state.update { it.copy(ready = false) }
        while (_state.value.busy) {
            conversation?.cancelProcess()
            delay(100)
        }
        conversation?.close()
        conversation = null
        engine?.close()
        engine = null
        // Keeps messages: a command may have run before the model finished loading.
        _state.update { it.copy(ready = false, busy = false, error = null) }
    }

    override fun onCleared() {
        scope.launch {
            mutex.withLock { release() }
            executor.shutdown()
        }.invokeOnCompletion { scope.cancel() }
        voice.onDestroy()
        super.onCleared()
    }

    private companion object {
        const val SYSTEM_PROMPT =
            "You are LocalPilot, an assistant running offline on the user's Android phone. " +
                "Keep answers short and in plain text, without Markdown. The app handles phone " +
                "commands itself before you see a message. If the user asks you to control the " +
                "phone, say you didn't catch the command and suggest wording such as " +
                "'call Mum', 'open YouTube and search for songs' or 'turn on the flashlight'."
    }
}
