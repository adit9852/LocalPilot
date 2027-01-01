package com.example.localpilot

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.ai.edge.litertlm.Backend

private val MessageStyle = TextStyle(fontSize = 16.sp, lineHeight = 24.sp)

@Composable
fun ChatScreen(modifier: Modifier = Modifier, viewModel: ChatViewModel = viewModel()) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    var input by rememberSaveable { mutableStateOf("") }
    var showSetup by rememberSaveable { mutableStateOf(isFirstLaunch(context)) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        val path = ModelDownloader.ensureModel(context)
        viewModel.load(path, Backend.CPU())
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onAppHidden() }

    // The list is reversed, so index 0 is the newest message.
    LaunchedEffect(state.messages.size) {
        listState.animateScrollToItem(0)
    }

    val messages = state.messages.filter { it.isUser || it.text.isNotBlank() }
    val waitingForReply = state.busy && messages.lastOrNull()?.isUser == true
    val toggleListening = {
        if (state.isListening) viewModel.stopListening() else viewModel.startListening()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        Header(
            status = when {
                state.isListening -> "Listening"
                !state.ready && state.error != null -> "Model unavailable"
                !state.ready -> "Getting the model ready…"
                state.busy -> "Working…"
                else -> "Ready, offline"
            },
            onSetup = { showSetup = true }
        )

        if (messages.isEmpty()) {
            Home(
                isListening = state.isListening,
                level = { viewModel.voiceLevel.value },
                onTalk = toggleListening,
                onRun = { viewModel.send(it) },
                onFill = { input = it },
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                state = listState,
                reverseLayout = true, // keeps the newest text in view while it streams
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.Top)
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
                items(messages.asReversed()) { message -> MessageRow(message) }
            }
            AnimatedVisibility(
                visible = state.isListening,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                VoiceOrb(
                    size = 128.dp,
                    active = state.isListening,
                    level = { viewModel.voiceLevel.value },
                    label = "Stop listening",
                    onClick = toggleListening
                )
            }
        }

        state.error?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
        }

        InputBar(
            value = input,
            onValueChange = { input = it },
            isListening = state.isListening,
            heardSoFar = state.heardSoFar,
            isBusy = state.busy,
            onSend = { if (viewModel.send(input.trim())) input = "" },
            onTalk = toggleListening
        )
    }

    Popups(viewModel, state)
    if (showSetup) {
        SetupSheet(
            onDismiss = {
                showSetup = false
                setLaunched(context)
            }
        )
    }
}

@Composable
private fun Popups(viewModel: ChatViewModel, state: ChatState) {
    val context = LocalContext.current
    val request = rememberPermissionRequester { permission, granted ->
        if (permission == AppPermission.PHONE) {
            viewModel.onCallAnswer(confirmed = true) // opens the dialer if it wasn't allowed
        } else {
            viewModel.onPermissionResult(permission, granted)
        }
    }

    state.permissionNeeded?.let { permission ->
        PermissionPopup(
            permission = permission,
            onAllow = { request(permission) },
            onDismiss = { viewModel.onPermissionResult(permission, granted = false) }
        )
    }
    state.callToConfirm?.let { contact ->
        CallPopup(
            contact = contact,
            onCall = {
                if (AppPermission.PHONE.isGranted(context)) {
                    viewModel.onCallAnswer(confirmed = true)
                } else {
                    request(AppPermission.PHONE)
                }
            },
            onDismiss = { viewModel.onCallAnswer(confirmed = false) }
        )
    }
}

@Composable
private fun Header(status: String, onSetup: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "LocalPilot",
                fontSize = 20.sp,
                lineHeight = 26.sp,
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
        IconButton(onClick = onSetup) {
            Icon(
                imageVector = Icons.Tune,
                contentDescription = "Setup and permissions",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun Home(
    isListening: Boolean,
    level: () -> Float,
    onTalk: () -> Unit,
    onRun: (String) -> Unit,
    onFill: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        VoiceOrb(
            size = 208.dp,
            active = isListening,
            level = level,
            label = if (isListening) "Stop listening" else "Talk to LocalPilot",
            onClick = onTalk
        )
        Text(
            text = if (isListening) "I'm listening" else "Tap me and talk",
            fontSize = 26.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp, bottom = 24.dp)
        )

        Column(
            Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surface)
        ) {
            Suggestion(Icons.Flashlight, "Turn on the flashlight") { onRun("Turn on the flashlight") }
            RowDivider()
            Suggestion(Icons.Play, "Play lo-fi on YouTube") { onRun("Play lo-fi on YouTube") }
            RowDivider()
            Suggestion(Icons.Phone, "Call someone") { onFill("Call ") }
            RowDivider()
            Suggestion(Icons.Chat, "Send a WhatsApp message") { onFill("Send hi on WhatsApp to ") }
        }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.padding(start = 60.dp)
    )
}

@Composable
private fun Suggestion(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 15.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Text(text = text, style = MessageStyle, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** The app icon with rings that ripple while it listens. */
@Composable
private fun VoiceOrb(size: Dp, active: Boolean, level: () -> Float, label: String, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.primary.toArgb()
    val rings = remember(color) { WaveRings(color) }
    var seconds by remember { mutableFloatStateOf(0f) }
    var smoothLevel by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(active) {
        if (!active) {
            smoothLevel = 0f
            return@LaunchedEffect
        }
        var previous = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                seconds += (now - previous) / 1_000_000_000f
                previous = now
                smoothLevel += (level() - smoothLevel) * 0.18f
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .drawBehind {
                if (active) {
                    val outer = this.size.minDimension / 2
                    drawIntoCanvas {
                        rings.draw(
                            it.nativeCanvas, center.x, center.y, outer * ICON_SHARE, outer, seconds, smoothLevel
                        )
                    }
                }
            }
    ) {
        Image(
            painter = painterResource(R.drawable.assistant_avatar),
            contentDescription = null,
            modifier = Modifier
                .size(size * ICON_SHARE)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = label }
        )
    }
}

private const val ICON_SHARE = 0.6f

@Composable
private fun MessageRow(message: Message) {
    when {
        message.isUser -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Text(
                text = message.text,
                style = MessageStyle,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }

        message.action != null -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(max = 340.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 18.dp)
        ) {
            IconCircle(Icons.of(message.action))
            Text(
                text = message.text,
                style = MessageStyle,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f, fill = false)
            )
        }

        // Gemma's answers are plain text across the full width: easier to read when long.
        else -> SelectionContainer {
            Text(
                text = message.text,
                style = MessageStyle,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun InputBar(
    value: String,
    onValueChange: (String) -> Unit,
    isListening: Boolean,
    heardSoFar: String,
    isBusy: Boolean,
    onSend: () -> Unit,
    onTalk: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(30.dp)
    val textPadding = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)

    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, if (isListening) colors.primary else colors.outlineVariant, shape)
            .padding(5.dp)
    ) {
        if (isListening) {
            Text(
                text = heardSoFar.ifBlank { "Listening…" },
                style = MessageStyle,
                color = if (heardSoFar.isBlank()) colors.onSurfaceVariant else colors.onSurface,
                modifier = Modifier.weight(1f).then(textPadding)
            )
            RoundButton(Icons.Stop, "Stop listening", filled = true, enabled = true, onClick = onTalk)
        } else {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f).then(textPadding),
                textStyle = MessageStyle.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                maxLines = 5,
                decorationBox = { field ->
                    Box {
                        if (value.isEmpty()) {
                            Text("Ask or tell me to do something", style = MessageStyle, color = colors.onSurfaceVariant)
                        }
                        field()
                    }
                }
            )
            // Mic when the field is empty, send once there is text.
            if (value.isBlank()) {
                RoundButton(Icons.Mic, "Start voice input", filled = false, enabled = !isBusy, onClick = onTalk)
            } else {
                RoundButton(Icons.ArrowUp, "Send", filled = true, enabled = !isBusy, onClick = onSend)
            }
        }
    }
}

@Composable
private fun RoundButton(
    icon: ImageVector,
    label: String,
    filled: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(
                when {
                    !filled -> colors.surface
                    enabled -> colors.primary
                    else -> colors.outlineVariant
                }
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = when {
                !enabled -> colors.onSurfaceVariant.copy(alpha = 0.5f)
                filled -> colors.onPrimary
                else -> colors.onSurface
            },
            modifier = Modifier.size(24.dp)
        )
    }
}

private fun launchPrefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

private fun isFirstLaunch(context: Context) = !launchPrefs(context).getBoolean("setup_seen", false)

private fun setLaunched(context: Context) {
    launchPrefs(context).edit().putBoolean("setup_seen", true).apply()
}
