package com.paisaflow.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.paisaflow.app.data.ai.PaisaFlowAssistant
import com.paisaflow.app.data.model.AssistantChatMessage
import com.paisaflow.app.ui.components.Button3DPalette
import com.paisaflow.app.ui.components.Paisa3DIconButton
import com.paisaflow.app.ui.components.Paisa3DPillButton
import com.paisaflow.app.ui.components.paisaTextFieldColors
import com.paisaflow.app.ui.theme.BorderSubtle
import com.paisaflow.app.ui.theme.CyanAccent
import com.paisaflow.app.ui.theme.CyanDepth
import com.paisaflow.app.ui.theme.EmeraldPrimary
import com.paisaflow.app.ui.theme.EmeraldSoft
import com.paisaflow.app.ui.theme.SurfaceCard
import com.paisaflow.app.ui.theme.SurfaceInset
import com.paisaflow.app.ui.theme.TextMuted
import com.paisaflow.app.ui.theme.TextOnEmerald
import com.paisaflow.app.ui.theme.TextPrimary
import com.paisaflow.app.ui.theme.TextSecondary

@Composable
fun AssistantScreen(
    messages: List<AssistantChatMessage>,
    touchToSpeakEnabled: Boolean,
    isSpeaking: Boolean,
    voiceInputText: String?,
    onConsumeVoiceText: () -> Unit,
    onToggleTouchToSpeak: () -> Unit,
    onStartVoiceInput: () -> Unit,
    onSendMessage: (String) -> Unit,
    onSpeakText: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    val submitInput: () -> Unit = {
        val toSend = input.trim()
        input = ""
        keyboardController?.hide()
        onSendMessage(toSend)
    }

    LaunchedEffect(voiceInputText) {
        if (!voiceInputText.isNullOrBlank()) {
            val spoken = voiceInputText
            onConsumeVoiceText()
            onSendMessage(spoken)
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(bottom = if (isImeVisible) 4.dp else 86.dp)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(EmeraldSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AI Assistant",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = "On-device · Speech-to-Text & Touch-to-Speak",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmeraldPrimary
                )
            }
            if (isSpeaking) {
                Paisa3DIconButton(
                    icon = Icons.Rounded.Stop,
                    contentDescription = "Stop speaking",
                    onClick = onStopSpeaking,
                    size = 38.dp,
                    depth = 3.dp,
                    palette = Button3DPalette.Coral
                )
                Spacer(Modifier.width(6.dp))
            }
            Paisa3DIconButton(
                icon = Icons.Rounded.DeleteSweep,
                contentDescription = "Clear chat",
                onClick = onClearChat,
                size = 38.dp,
                depth = 3.dp,
                palette = Button3DPalette.Slate
            )
        }

        // Touch-to-Speak bar + Quick Prompt Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Paisa3DPillButton(
                label = if (touchToSpeakEnabled) "Touch-to-Speak: ON" else "Touch-to-Speak: OFF",
                selected = touchToSpeakEnabled,
                leadingIcon = Icons.Rounded.RecordVoiceOver,
                accentColor = CyanAccent,
                accentDepth = CyanDepth,
                onClick = onToggleTouchToSpeak
            )
        }

        Spacer(Modifier.height(8.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(PaisaFlowAssistant.quickPrompts) { prompt ->
                Paisa3DPillButton(
                    label = prompt,
                    selected = false,
                    onClick = { onSendMessage(prompt) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Chat Messages
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 300.dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = 16.dp,
                                    topEnd = 16.dp,
                                    bottomStart = if (msg.isUser) 16.dp else 4.dp,
                                    bottomEnd = if (msg.isUser) 4.dp else 16.dp
                                )
                            )
                            .background(if (msg.isUser) EmeraldPrimary else SurfaceCard)
                            .border(
                                width = 1.dp,
                                color = if (msg.isUser) EmeraldPrimary else BorderSubtle,
                                shape = RoundedCornerShape(
                                    topStart = 16.dp,
                                    topEnd = 16.dp,
                                    bottomStart = if (msg.isUser) 16.dp else 4.dp,
                                    bottomEnd = if (msg.isUser) 4.dp else 16.dp
                                )
                            )
                            .clickable(enabled = !msg.isUser && touchToSpeakEnabled) {
                                onSpeakText(msg.text)
                            }
                            .padding(horizontal = 13.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (msg.isUser) TextOnEmerald else TextPrimary,
                            fontWeight = if (msg.isUser) FontWeight.SemiBold else FontWeight.Normal
                        )
                        if (!msg.isUser) {
                            Spacer(Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { onSpeakText(msg.text) }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = "Listen",
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (touchToSpeakEnabled) "Tap bubble to speak" else "Listen",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Input Row with 3D Mic (Speech-to-Text) and Send Buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Ask AI or speak…", style = MaterialTheme.typography.bodyMedium, color = TextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = paisaTextFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submitInput() }),
                modifier = Modifier.weight(1f)
            )
            Paisa3DIconButton(
                icon = Icons.Rounded.Mic,
                contentDescription = "Speak question",
                onClick = onStartVoiceInput,
                size = 46.dp,
                depth = 4.dp,
                palette = Button3DPalette.Cyan
            )
            Paisa3DIconButton(
                icon = Icons.AutoMirrored.Rounded.Send,
                contentDescription = "Send",
                onClick = submitInput,
                size = 46.dp,
                depth = 4.dp,
                palette = Button3DPalette.Emerald
            )
        }
    }
}
