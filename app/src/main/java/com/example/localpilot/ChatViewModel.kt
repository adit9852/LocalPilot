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

data class Message(val text: String, val isUser: Boolean)

data class ChatState(
    val ready: Boolean = false,
    val busy: Boolean = false,
    val messages: List<Message> = emptyList(),
    val error: String? = null,
    val isListening: Boolean = false
)

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val executor = Executors.newSingleThreadExecutor()
    private val scope = CoroutineScope(SupervisorJob() + executor.asCoroutineDispatcher())
    private val mutex = Mutex()

    private var engine: Engine? = null
    private var conversation: Conversation? = null

    private val _state = MutableStateFlow(ChatState())
    val state: StateFlow<ChatState> = _state.asStateFlow()

    private val voice by lazy { VoiceController(app) }
    private val actions = ActionExecutor(app)

    init {
        voice.onListenChange = { listening ->
            _state.update { it.copy(isListening = listening) }
        }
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
                            systemInstruction = Contents.of("You are a helpful assistant.")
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

    fun send(text: String, speak: Boolean = false) {
        val action = CommandMatcher.match(text)
        if (action != null) {
            runAction(text, action, speak)
            return
        }

        if (!_state.value.ready) {
            _state.update { it.copy(error = "The model isn't ready yet. Try again in a moment.") }
            return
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
    }

    // Uses viewModelScope because `scope` has one thread, which is blocked while the model loads.
    private fun runAction(text: String, action: DeviceAction, speak: Boolean) {
        if (_state.value.busy) return
        _state.update {
            it.copy(busy = true, messages = it.messages + Message(text, true), error = null)
        }
        viewModelScope.launch {
            val reply = withContext(Dispatchers.Default) { actions.run(action) }
            _state.update { it.copy(busy = false, messages = it.messages + Message(reply, false)) }
            if (speak) voice.speak(reply)
        }
    }

    fun startListening() {
        if (_state.value.busy) return
        voice.startListening()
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
}