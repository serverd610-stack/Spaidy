package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.BubbleChart
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.ScreenSearchDesktop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.SpaidyBrainStatus
import com.example.ai.SpaidyBrainUiState
import com.example.ui.model.SpaidyVisualState
import com.example.ui.theme.SpaidyBorder
import com.example.ui.theme.SpaidyCarbon
import com.example.ui.theme.SpaidyCharcoal
import com.example.ui.theme.SpaidyCyan
import com.example.ui.theme.SpaidyCyanDeep
import com.example.ui.theme.SpaidyCyanHairline
import com.example.ui.theme.SpaidyCyanSoft
import com.example.ui.theme.SpaidyGraphite
import com.example.ui.theme.SpaidyHairline
import com.example.ui.theme.SpaidyRed
import com.example.ui.theme.SpaidyRedBright
import com.example.ui.theme.SpaidyRedDeep
import com.example.ui.theme.SpaidyRedHairline
import com.example.ui.theme.SpaidySilver
import com.example.ui.theme.SpaidySlate
import com.example.ui.theme.SpaidyWhite
import com.example.vision.SpaidyVisionUiState
import com.example.voice.SpaidyAudioSessionState
import com.example.voice.SpaidyVoiceSnapshot

/**
 * Top branding bar featuring SPAIDY wordmark, Phase 03 badge, and Settings icon button.
 */
@Composable
fun SpaidyTopBar(
    onSettingsClick: () -> Unit,
    isOverlayRunning: Boolean = false,
    onFloatClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(SpaidyRed),
            )
            Text(
                text = stringResource(R.string.spaidy_brand),
                style = MaterialTheme.typography.titleLarge,
                color = SpaidyWhite,
                maxLines = 1,
            )
            SpaidyPhaseBadge(text = stringResource(R.string.spaidy_phase_badge))
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = if (isOverlayRunning) SpaidyCyanDeep.copy(alpha = 0.75f) else SpaidyCharcoal.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, if (isOverlayRunning) SpaidyCyan else SpaidyHairline),
            ) {
                IconButton(
                    onClick = onFloatClick,
                    modifier = Modifier.testTag("float_bubble_toggle_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BubbleChart,
                        contentDescription = stringResource(R.string.cd_float_toggle_button),
                        tint = if (isOverlayRunning) SpaidyCyanSoft else SpaidySilver,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = SpaidyCharcoal.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, SpaidyHairline),
            ) {
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.testTag("settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = stringResource(R.string.cd_settings_button),
                        tint = SpaidyWhite,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SpaidyPhaseBadge(
    text: String,
    accentCyan: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = if (accentCyan) SpaidyCyanDeep.copy(alpha = 0.55f) else SpaidyRedDeep.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, if (accentCyan) SpaidyCyanHairline else SpaidyRedHairline),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (accentCyan) SpaidyCyanSoft else SpaidyRedBright,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            maxLines = 1,
        )
    }
}

@Composable
fun SpaidyStatusLine(
    visualState: SpaidyVisualState,
    voiceState: SpaidyAudioSessionState,
    isPaused: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val dotColor = when {
        visualState.isErrorState -> SpaidyRed
        visualState.isSleepingState -> SpaidySlate
        voiceState == SpaidyAudioSessionState.LISTENING -> SpaidyCyan
        voiceState == SpaidyAudioSessionState.SPEAKING -> SpaidyRedBright
        visualState.usesCyanDominance -> SpaidyCyan
        else -> SpaidyRed
    }
    val textColor = when {
        visualState.isErrorState -> SpaidyRedBright
        visualState.isSleepingState -> SpaidySlate
        visualState == SpaidyVisualState.IDLE -> SpaidySilver
        else -> SpaidyCyanSoft
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor.copy(alpha = 0.28f)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
        Text(
            text = stringResource(visualState.statusRes),
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (isPaused) {
            SpaidyPhaseBadge(text = stringResource(R.string.state_paused_badge))
        }
    }
}

/**
 * Live conversation & AI response card preserving the dark charcoal silhouette.
 * Displays live speech recognition text, active user turn, streaming Gemini AI reply,
 * model badge, transparent error messages, cancel action, and typed message input.
 */
@Composable
fun SpaidyLiveTranscriptCard(
    snapshot: SpaidyVoiceSnapshot,
    brainState: SpaidyBrainUiState,
    onSendText: (String) -> Unit,
    onCancelAi: () -> Unit,
    onSpeakBack: () -> Unit,
    onClear: () -> Unit,
    visionState: SpaidyVisionUiState = SpaidyVisionUiState(),
    modifier: Modifier = Modifier,
) {
    var draftPrompt by rememberSaveable { mutableStateOf("") }

    val stateBadgeText = stringResource(
        when {
            visionState.isAnalyzing -> R.string.vision_status_analyzing
            brainState.status == SpaidyBrainStatus.THINKING -> R.string.ai_state_thinking
            brainState.status == SpaidyBrainStatus.STREAMING -> R.string.ai_state_streaming
            brainState.status == SpaidyBrainStatus.ERROR -> R.string.ai_state_error
            brainState.status == SpaidyBrainStatus.CANCELLED -> R.string.ai_state_cancelled
            snapshot.sessionState == SpaidyAudioSessionState.LISTENING -> R.string.voice_state_listening
            snapshot.sessionState == SpaidyAudioSessionState.PROCESSING -> R.string.voice_state_processing
            snapshot.sessionState == SpaidyAudioSessionState.SPEAKING -> R.string.voice_state_speaking
            snapshot.sessionState == SpaidyAudioSessionState.STOPPED -> R.string.voice_state_stopped
            snapshot.sessionState == SpaidyAudioSessionState.ERROR -> R.string.voice_state_error
            else -> R.string.voice_state_idle
        },
    )
    val badgeIsAlert = brainState.status == SpaidyBrainStatus.ERROR ||
        snapshot.sessionState == SpaidyAudioSessionState.ERROR ||
        visionState.errorMessage != null
    val combinedError = visionState.errorMessage ?: brainState.errorMessage ?: snapshot.errorMessage
    val displayedUserText = when {
        snapshot.partialTranscript.isNotBlank() -> snapshot.partialTranscript
        brainState.activeUserPrompt.isNotBlank() -> brainState.activeUserPrompt
        else -> snapshot.finalTranscript
    }
    val displayedReply = when {
        visionState.streamingAnalysis.isNotBlank() -> visionState.streamingAnalysis
        brainState.streamingReply.isNotBlank() -> brainState.streamingReply
        else -> brainState.finalReply
    }
    val isAnyBusy = brainState.isBusy || visionState.isAnalyzing
    val hasAnythingToClear = snapshot.hasActiveTranscript ||
        brainState.activeUserPrompt.isNotBlank() ||
        brainState.hasReply ||
        combinedError != null

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("conversation_card"),
        shape = RoundedCornerShape(20.dp),
        color = SpaidyCharcoal.copy(alpha = 0.90f),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                badgeIsAlert -> SpaidyRedHairline
                snapshot.sessionState == SpaidyAudioSessionState.LISTENING ||
                    isAnyBusy -> SpaidyCyanHairline
                snapshot.sessionState == SpaidyAudioSessionState.SPEAKING -> SpaidyRedHairline
                else -> SpaidyHairline
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.conversation_heading),
                        style = MaterialTheme.typography.labelSmall,
                        color = SpaidySlate,
                    )
                    SpaidyPhaseBadge(
                        text = stateBadgeText,
                        accentCyan = !badgeIsAlert && snapshot.sessionState != SpaidyAudioSessionState.SPEAKING,
                    )
                    if (brainState.usedFallbackModel && brainState.lastModelUsed.isNotBlank()) {
                        SpaidyPhaseBadge(
                            text = stringResource(R.string.ai_model_fallback_badge),
                            accentCyan = false,
                        )
                    }
                }

                if (isAnyBusy) {
                    IconButton(
                        onClick = onCancelAi,
                        modifier = Modifier.testTag("cancel_ai_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Cancel,
                            contentDescription = stringResource(R.string.cd_cancel_ai),
                            tint = SpaidyRedBright,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else if (hasAnythingToClear) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.testTag("clear_transcript_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_clear_transcript),
                            tint = SpaidySlate,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Active user turn (partial STT or submitted text/speech)
            when {
                snapshot.partialTranscript.isNotBlank() -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.transcript_partial_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = SpaidyCyanSoft,
                        )
                        Text(
                            text = snapshot.partialTranscript,
                            style = MaterialTheme.typography.bodyLarge,
                            color = SpaidyWhite,
                            modifier = Modifier.testTag("partial_transcript_text"),
                        )
                    }
                }
                displayedUserText.isNotBlank() -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 14.dp,
                                topEnd = 14.dp,
                                bottomStart = 14.dp,
                                bottomEnd = 4.dp,
                            ),
                            color = SpaidyGraphite,
                            border = BorderStroke(1.dp, SpaidyBorder),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.transcript_final_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SpaidyCyanSoft,
                                )
                                Text(
                                    text = displayedUserText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = SpaidyWhite,
                                    modifier = Modifier.testTag("final_transcript_text"),
                                )
                            }
                        }
                    }
                }
                displayedReply.isBlank() && !isAnyBusy -> {
                    Text(
                        text = stringResource(R.string.transcript_empty_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SpaidySilver,
                    )
                }
            }

            // Live streaming or final Spaidy AI reply
            if (visionState.isAnalyzing && displayedReply.isBlank()) {
                Text(
                    text = stringResource(R.string.vision_state_analyzing),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SpaidyCyanSoft,
                    modifier = Modifier.testTag("ai_thinking_indicator"),
                )
            } else if (brainState.status == SpaidyBrainStatus.THINKING && displayedReply.isBlank()) {
                Text(
                    text = stringResource(R.string.ai_reply_streaming),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SpaidyCyanSoft,
                    modifier = Modifier.testTag("ai_thinking_indicator"),
                )
            } else if (displayedReply.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(
                        topStart = 4.dp,
                        topEnd = 14.dp,
                        bottomStart = 14.dp,
                        bottomEnd = 14.dp,
                    ),
                    color = SpaidyCyanDeep.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, SpaidyCyanHairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.ai_reply_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = SpaidyCyanSoft,
                            )
                            if (brainState.lastModelUsed.isNotBlank()) {
                                Text(
                                    text = brainState.lastModelUsed,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SpaidySlate,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Text(
                            text = displayedReply,
                            style = MaterialTheme.typography.bodyLarge,
                            color = SpaidyWhite,
                            modifier = Modifier.testTag("ai_reply_text"),
                        )
                    }
                }

                if (!brainState.isBusy) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = onSpeakBack,
                            colors = ButtonDefaults.textButtonColors(contentColor = SpaidyCyanSoft),
                            modifier = Modifier.testTag("speak_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RecordVoiceOver,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.transcript_speak_back),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }

            // Inline AI, recognition, or TTS error banner
            combinedError?.let { errorText ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SpaidyRed.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, SpaidyRedHairline),
                ) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SpaidyRedBright,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("voice_error_banner"),
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = SpaidyHairline)

            // Typed multi-turn prompt input (EN / HI / GU)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draftPrompt,
                    onValueChange = { draftPrompt = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.ai_input_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SpaidySlate,
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SpaidyCyan,
                        unfocusedBorderColor = SpaidyBorder,
                        focusedTextColor = SpaidyWhite,
                        unfocusedTextColor = SpaidyWhite,
                        cursorColor = SpaidyCyan,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_prompt_input"),
                )

                Surface(
                    shape = CircleShape,
                    color = if (draftPrompt.isNotBlank()) SpaidyCyanDeep else SpaidyGraphite,
                    border = BorderStroke(
                        1.dp,
                        if (draftPrompt.isNotBlank()) SpaidyCyan else SpaidyBorder,
                    ),
                ) {
                    IconButton(
                        onClick = {
                            val toSend = draftPrompt.trim()
                            if (toSend.isNotEmpty()) {
                                draftPrompt = ""
                                onSendText(toSend)
                            }
                        },
                        enabled = draftPrompt.isNotBlank(),
                        modifier = Modifier.testTag("ai_send_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.cd_send_message),
                            tint = if (draftPrompt.isNotBlank()) SpaidyCyanSoft else SpaidySlate,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.conversation_prompt_placeholder),
                style = MaterialTheme.typography.labelSmall,
                color = SpaidySlate,
                modifier = Modifier.alpha(0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Clean inline permission prompt displayed only when RECORD_AUDIO permission is denied.
 */
@Composable
fun SpaidyMicPermissionBanner(
    isPermanentlyDenied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mic_permission_banner"),
        shape = RoundedCornerShape(16.dp),
        color = SpaidyCharcoal,
        border = BorderStroke(1.dp, SpaidyRedHairline),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.MicOff,
                    contentDescription = null,
                    tint = SpaidyRedBright,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.permission_mic_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = SpaidyWhite,
                )
            }
            Text(
                text = stringResource(R.string.permission_mic_body),
                style = MaterialTheme.typography.bodyMedium,
                color = SpaidySilver,
            )
            OutlinedButton(
                onClick = if (isPermanentlyDenied) onOpenSettings else onRequestPermission,
                border = BorderStroke(1.dp, SpaidyCyanHairline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SpaidyCyanSoft),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("mic_permission_action_button"),
            ) {
                Text(
                    text = stringResource(
                        if (isPermanentlyDenied) {
                            R.string.permission_mic_settings
                        } else {
                            R.string.permission_mic_grant
                        },
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

/**
 * Primary dashboard voice control row keeping the approved medallion silhouette:
 * Screen (visual placeholder) · Mic (real STT trigger) · Stop Audio (immediate stop/interrupt).
 */
@Composable
fun SpaidyVoiceControlsRow(
    sessionState: SpaidyAudioSessionState,
    isAiBusy: Boolean = false,
    isScreenSharing: Boolean = false,
    onScreenClick: (() -> Unit)? = null,
    onMicClick: () -> Unit,
    onStopAudioClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isListening = sessionState == SpaidyAudioSessionState.LISTENING
    val isAudioActive = isAiBusy ||
        sessionState == SpaidyAudioSessionState.LISTENING ||
        sessionState == SpaidyAudioSessionState.PROCESSING ||
        sessionState == SpaidyAudioSessionState.SPEAKING

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ControlMedallion(
                icon = Icons.Outlined.ScreenSearchDesktop,
                label = stringResource(R.string.control_screen_label),
                contentDescription = stringResource(R.string.cd_screen_button),
                isPrimary = false,
                isActive = isScreenSharing,
                isEnabled = onScreenClick != null,
                accentCyan = true,
                onClick = onScreenClick,
                testTag = "screen_share_button",
            )

            ControlMedallion(
                icon = if (isListening) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                label = stringResource(if (isListening) R.string.control_listening_label else R.string.control_mic_label),
                contentDescription = stringResource(R.string.cd_mic_button),
                isPrimary = true,
                isActive = isListening,
                isEnabled = true,
                accentCyan = isListening,
                onClick = onMicClick,
                testTag = "mic_button",
            )

            ControlMedallion(
                icon = Icons.Filled.Stop,
                label = stringResource(R.string.control_stop_label),
                contentDescription = stringResource(R.string.cd_stop_audio_button),
                isPrimary = false,
                isActive = isAudioActive,
                isEnabled = isAudioActive,
                accentCyan = false,
                onClick = if (isAudioActive) onStopAudioClick else null,
                testTag = "stop_audio_button",
            )
        }

        Text(
            text = stringResource(R.string.control_phase_note),
            style = MaterialTheme.typography.labelSmall,
            color = SpaidySlate,
        )
    }
}

@Composable
private fun ControlMedallion(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    isPrimary: Boolean,
    isActive: Boolean,
    isEnabled: Boolean,
    accentCyan: Boolean,
    onClick: (() -> Unit)?,
    testTag: String,
) {
    val diameter = if (isPrimary) 74.dp else 56.dp
    val borderColor = when {
        isActive && accentCyan -> SpaidyCyan
        isActive -> SpaidyRedBright
        isPrimary -> SpaidyRedHairline
        accentCyan -> SpaidyCyanHairline
        else -> SpaidyBorder
    }
    val fillBrush = when {
        isActive && accentCyan -> Brush.radialGradient(
            colors = listOf(SpaidyCyanDeep, SpaidyCharcoal),
        )
        isActive || isPrimary -> Brush.radialGradient(
            colors = listOf(SpaidyRedDeep.copy(alpha = 0.72f), SpaidyCharcoal),
        )
        else -> Brush.radialGradient(
            colors = listOf(SpaidyGraphite.copy(alpha = 0.55f), SpaidyCarbon),
        )
    }
    val iconTint = when {
        isActive && accentCyan -> SpaidyCyanSoft
        isActive -> SpaidyWhite
        isEnabled && isPrimary -> SpaidyWhite
        else -> SpaidySlate.copy(alpha = 0.65f)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .semantics { this.contentDescription = contentDescription }
            .testTag(testTag),
    ) {
        Surface(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(diameter)
                .clip(CircleShape)
                .then(
                    if (onClick != null && isEnabled) {
                        Modifier.clickable(role = Role.Button, onClick = onClick)
                    } else {
                        Modifier
                    },
                ),
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(if (isActive || isPrimary) 1.75.dp else 1.dp, borderColor),
        ) {
            Box(
                modifier = Modifier.background(fillBrush),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(if (isPrimary) 30.dp else 22.dp),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isActive) SpaidyWhite else SpaidySlate,
        )
    }
}

/**
 * Clean 3x2 animation state trigger grid preserved from Phase 2.
 */
@Composable
fun SpaidyStateSelector(
    selectedState: SpaidyVisualState,
    audioLevel: Float,
    isLiveMicSignal: Boolean,
    isSimulatedSignalActive: Boolean,
    onSelectState: (SpaidyVisualState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val showMeter = isLiveMicSignal || isSimulatedSignalActive

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.state_dev_triggers_heading),
                style = MaterialTheme.typography.labelSmall,
                color = SpaidySlate,
            )
            if (showMeter) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (isLiveMicSignal) R.string.state_dev_signal_tag else R.string.state_dev_simulated_tag,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isLiveMicSignal) SpaidyCyan else SpaidyCyanSoft.copy(alpha = 0.8f),
                    )
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(SpaidyGraphite),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(audioLevel.coerceIn(0.05f, 1f))
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(SpaidyCyan, SpaidyRed),
                                    ),
                                ),
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = SpaidyCarbon,
            border = BorderStroke(1.dp, SpaidyBorder),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SpaidyVisualState.entries.chunked(3).forEach { rowStates ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rowStates.forEach { state ->
                            val isSelected = state == selectedState
                            val accent = when {
                                state.isErrorState -> SpaidyRed
                                state.isSleepingState -> SpaidySlate
                                state.usesCyanDominance -> SpaidyCyan
                                else -> SpaidyRed
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) {
                                            Brush.verticalGradient(
                                                colors = listOf(accent.copy(alpha = 0.24f), SpaidyCharcoal),
                                            )
                                        } else {
                                            Brush.verticalGradient(
                                                colors = listOf(SpaidyCharcoal.copy(alpha = 0.40f), Color.Transparent),
                                            )
                                        },
                                    )
                                    .clickable(role = Role.Tab) { onSelectState(state) }
                                    .testTag(state.tag),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        text = stringResource(state.labelRes),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSelected) SpaidyWhite else SpaidySlate,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(if (isSelected) 18.dp else 4.dp)
                                            .height(2.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) accent else Color.Transparent),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
