package com.example.localpilot

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.ai.edge.litertlm.Backend

// Neutral greys with one green accent. Change `primary` to re-colour the screen.
private val LightColors = lightColorScheme(
    primary = Color(0xFF1F5C45),
    onPrimary = Color.White,
    secondaryContainer = Color(0xFFDFEAE4), // your messages
    onSecondaryContainer = Color(0xFF191C1A),
    background = Color(0xFFF7F8F7),
    onBackground = Color(0xFF191C1A),
    surface = Color.White,
    onSurface = Color(0xFF191C1A),
    onSurfaceVariant = Color(0xFF626A65),
    outlineVariant = Color(0xFFE1E5E2),
    error = Color(0xFFB3392F),
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8CC7AB),
    onPrimary = Color(0xFF0E2A1F),
    secondaryContainer = Color(0xFF24382F),
    onSecondaryContainer = Color(0xFFE7EAE8),
    background = Color(0xFF121513),
    onBackground = Color(0xFFE7EAE8),
    surface = Color(0xFF1C201E),
    onSurface = Color(0xFFE7EAE8),
    onSurfaceVariant = Color(0xFF98A19C),
    outlineVariant = Color(0xFF2B312E),
    error = Color(0xFFF0958B),
    onError = Color(0xFF3B0D08)
)

private val MessageStyle = TextStyle(fontSize = 16.sp, lineHeight = 24.sp)

@Composable
fun ChatScreen(modifier: Modifier = Modifier, viewModel: ChatViewModel = viewModel()) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        val path = ModelDownloader.ensureModel(context)
        viewModel.load(path, Backend.CPU())
    }

    // The list is reversed, so index 0 is the newest message.
    LaunchedEffect(state.messages.size) {
        listState.animateScrollToItem(0)
    }

    val messages = state.messages.filter { it.isUser || it.text.isNotBlank() }
    val waitingForReply = state.busy && messages.lastOrNull()?.isUser == true

    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .safeDrawingPadding()
        ) {
            ChatHeader(
                status = when {
                    state.isListening -> "Listening"
                    !state.ready && state.error != null -> "Model unavailable"
                    !state.ready -> "Getting the model ready…"
                    state.busy -> "Replying…"
                    else -> "Running on this phone"
                }
            )

            if (messages.isEmpty()) {
                EmptyChat(Modifier.weight(1f))
            } else {
                LazyColumn(
                    state = listState,
                    reverseLayout = true, // keeps the newest text in view while it streams
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.Top)
                ) {
                    if (waitingForReply) {
                        item {
                            Text(
                                text = "Thinking…",
                                style = MessageStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    items(messages.asReversed()) { message ->
                        MessageRow(text = message.text, isUser = message.isUser)
                    }
                }
            }

            state.error?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }

            MessageInput(
                value = input,
                onValueChange = { input = it },
                placeholder = if (state.isListening) "Listening… release when done" else "Message"
            ) {
                // Mic when the field is empty, send once there is text.
                if (input.isBlank() || state.isListening) {
                    VoiceInputButton(viewModel, state.busy)
                } else {
                    SendButton(
                        enabled = state.ready && !state.busy,
                        onClick = { viewModel.send(input); input = "" }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatHeader(status: String) {
    Column {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(
                text = "LocalPilot",
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = status,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun EmptyChat(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.Bottom
    ) {
        Text(
            text = "What do you want to know?",
            fontSize = 24.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Type a message, or hold the mic to talk.",
            style = MessageStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MessageRow(text: String, isUser: Boolean) {
    if (isUser) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Text(
                text = text,
                style = MessageStyle,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    } else {
        // Replies are plain text across the full width: easier to read when long.
        SelectionContainer {
            Text(
                text = text,
                style = MessageStyle,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun MessageInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    action: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(28.dp)

    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(4.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            textStyle = MessageStyle.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            maxLines = 5,
            decorationBox = { field ->
                Box {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MessageStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    field()
                }
            }
        )
        action()
    }
}

@Composable
private fun SendButton(enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (enabled) colors.primary else colors.outlineVariant)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    ) {
        Icon(
            imageVector = ArrowUpIcon,
            contentDescription = "Send",
            tint = if (enabled) colors.onPrimary else colors.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun VoiceInputButton(viewModel: ChatViewModel, isGenerating: Boolean) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val state by viewModel.state.collectAsState()
    val isListening = state.isListening
    val generating by rememberUpdatedState(isGenerating)
    val micPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* handled on next press */ }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (isListening) colors.error else Color.Transparent)
            .pointerInput(viewModel) {
                detectTapGestures(
                    onPress = {
                        if (generating) return@detectTapGestures
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED

                        if (!granted) {
                            micPermission.launch(Manifest.permission.RECORD_AUDIO)
                            return@detectTapGestures
                        }

                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.startListening()
                        try {
                            tryAwaitRelease()
                        } finally {
                            // Also runs if the gesture is cancelled, so the mic never stays on.
                            viewModel.stopListening()
                        }
                    }
                )
            }
    ) {
        Icon(
            imageVector = MicIcon,
            contentDescription = if (isListening) "Listening" else "Hold to talk",
            tint = when {
                isListening -> colors.onError
                isGenerating -> colors.onSurfaceVariant.copy(alpha = 0.4f)
                else -> colors.onSurface
            },
            modifier = Modifier.size(24.dp)
        )
    }
}

// Defined here so the project doesn't need the material-icons dependency.
private fun icon(name: String, path: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes(path),
        fill = SolidColor(Color.Black)
    ).build()

private val ArrowUpIcon = icon(
    "ArrowUp",
    "M4,12l1.41,1.41L11,7.83V20h2V7.83l5.58,5.59L20,12l-8,-8L4,12z"
)

private val MicIcon = icon(
    "Mic",
    "M12,14c1.66,0 2.99,-1.34 2.99,-3L15,5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3z" +
            "M17.3,11c0,3 -2.54,5.1 -5.3,5.1S6.7,14 6.7,11H5c0,3.41 2.72,6.23 6,6.72V21h2v-3.28" +
            "c3.28,-0.48 6,-3.3 6,-6.72h-1.7z"
)