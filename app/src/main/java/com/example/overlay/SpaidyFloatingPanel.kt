package com.example.overlay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.SpaidyBrainStatus
import com.example.ai.SpaidyBrainUiState
import com.example.control.ActionExecutionStatus
import com.example.control.SpaidyActionUiState
import com.example.ui.animation.SpaidyCharacterUiState
import com.example.ui.components.SpaidyCharacterStage
import com.example.ui.components.SpaidyPhaseBadge
import com.example.ui.model.SpaidyVisualState
import com.example.vision.SpaidyVisionUiState
import com.example.ui.theme.SpaidyBorder
import com.example.ui.theme.SpaidyCharcoal
import com.example.ui.theme.SpaidyCyan
import com.example.ui.theme.SpaidyCyanDeep
import com.example.ui.theme.SpaidyCyanHairline
import com.example.ui.theme.SpaidyCyanSoft
import com.example.ui.theme.SpaidyGraphite
import com.example.ui.theme.SpaidyHairline
import com.example.ui.theme.SpaidyObsidian
import com.example.ui.theme.SpaidyRed
import com.example.ui.theme.SpaidyRedBright
import com.example.ui.theme.SpaidyRedDeep
import com.example.ui.theme.SpaidyRedHairline
import com.example.ui.theme.SpaidySilver
import com.example.ui.theme.SpaidySlate
import com.example.ui.theme.SpaidyWhite
import com.example.voice.SpaidyAudioSessionState
import com.example.voice.SpaidyVoiceSnapshot

/**
 * Compact expandable floating SPAIDY panel displayed over other apps when the user
 * taps the bubble. Connects directly to the real Phase 2 character animations,
 * Phase 3 SpeechRecognizer/TextToSpeech engine, and Phase 4 Gemini AI brain.
 *
 * Includes explicit confirmation before disabling the floating assistant service
 * and keeps microphone activity unmistakably visible whenever listening.
 */
@Composable
fun SpaidyFloatingPanel(
    characterState: SpaidyCharacterUiState,
    voiceSnapshot: SpaidyVoiceSnapshot,
    brainState: SpaidyBrainUiState,
    visionState: SpaidyVisionUiState = SpaidyVisionUiState(),
    actionState: SpaidyActionUiState = SpaidyActionUiState(),
    isScreenSharing: Boolean = false,
    overlayError: String?,
    hasMicPermission: Boolean,
    onMicClick: () -> Unit,
    onStopClick: () -> Unit,
    onConfirmAction: () -> Unit = {},
    onCancelAction: () -> Unit = {},
    onStopScreenShare: () -> Unit = {},
    onClosePanel: () -> Unit,
    onOpenMainApp: () -> Unit,
    onDisableService: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmDisable by rememberSaveable { mutableStateOf(false) }

    val isListening = voiceSnapshot.sessionState == SpaidyAudioSessionState.LISTENING
    val isThinking = brainState.isBusy || visionState.isAnalyzing || actionState.isRunning || voiceSnapshot.sessionState == SpaidyAudioSessionState.PROCESSING
    val isSpeaking = voiceSnapshot.sessionState == SpaidyAudioSessionState.SPEAKING
    val isBusyOrActive = isListening || isThinking || isSpeaking || actionState.status == ActionExecutionStatus.AWAITING_CONFIRMATION

    val stateBadgeText = stringResource(
        when {
            isListening -> R.string.overlay_state_listening
            visionState.isAnalyzing -> R.string.vision_state_analyzing
            isThinking -> R.string.overlay_state_thinking
            isSpeaking -> R.string.overlay_state_speaking
            brainState.status == SpaidyBrainStatus.ERROR ||
                voiceSnapshot.sessionState == SpaidyAudioSessionState.ERROR ||
                visionState.errorMessage != null -> R.string.ai_state_error
            else -> R.string.overlay_state_ready
        },
    )
    val badgeIsAlert = brainState.status == SpaidyBrainStatus.ERROR ||
        voiceSnapshot.sessionState == SpaidyAudioSessionState.ERROR ||
        visionState.errorMessage != null ||
        overlayError != null

    val borderColor = when {
        badgeIsAlert -> SpaidyRedHairline
        isListening || isThinking -> SpaidyCyanHairline
        isSpeaking -> SpaidyRedHairline
        else -> SpaidyBorder
    }

    val displayedUserText = when {
        voiceSnapshot.partialTranscript.isNotBlank() -> voiceSnapshot.partialTranscript
        visionState.activeQuestion.isNotBlank() && visionState.isAnalyzing -> visionState.activeQuestion
        brainState.activeUserPrompt.isNotBlank() -> brainState.activeUserPrompt
        else -> voiceSnapshot.finalTranscript
    }
    val displayedReply = when {
        visionState.streamingAnalysis.isNotBlank() -> visionState.streamingAnalysis
        brainState.streamingReply.isNotBlank() -> brainState.streamingReply
        visionState.lastAnalysis.isNotBlank() && visionState.activeQuestion.isNotBlank() -> visionState.lastAnalysis
        else -> brainState.finalReply
    }
    val displayedModel = if (visionState.lastAnalysis.isNotBlank() && displayedReply == visionState.lastAnalysis) {
        visionState.lastModelUsed
    } else {
        brainState.lastModelUsed
    }
    val errorText = overlayError ?: visionState.errorMessage ?: brainState.errorMessage ?: voiceSnapshot.errorMessage

    Surface(
        modifier = modifier
            .width(308.dp)
            .testTag("floating_spaidy_panel"),
        shape = RoundedCornerShape(24.dp),
        color = SpaidyObsidian.copy(alpha = 0.96f),
        border = BorderStroke(1.25.dp, borderColor),
        shadowElevation = 14.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header: Brand, live state badge, Open App & Close (collapse to bubble)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isListening || isThinking) SpaidyCyan else SpaidyRed),
                    )
                    Text(
                        text = stringResource(R.string.spaidy_brand),
                        style = MaterialTheme.typography.titleSmall,
                        color = SpaidyWhite,
                    )
                    SpaidyPhaseBadge(
                        text = stateBadgeText,
                        accentCyan = !badgeIsAlert && !isSpeaking,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenMainApp,
                        modifier = Modifier.testTag("panel_open_app_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInNew,
                            contentDescription = stringResource(R.string.cd_panel_open_app),
                            tint = SpaidyCyanSoft,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onClosePanel,
                        modifier = Modifier.testTag("panel_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_panel_close),
                            tint = SpaidySilver,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Visible active screen-sharing badge with immediate Stop Sharing control
            if (isScreenSharing) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SpaidyRedDeep.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, SpaidyRedHairline),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.vision_sharing_live_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = SpaidyRedBright,
                        )
                        IconButton(
                            onClick = onStopScreenShare,
                            modifier = Modifier.testTag("panel_stop_share_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Stop,
                                contentDescription = stringResource(R.string.cd_stop_screen_share),
                                tint = SpaidyWhite,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // Phase 7 active phone control status or explicit confirmation gate
            if (actionState.pendingConfirmation != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SpaidyRedDeep.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, SpaidyRedHairline),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = actionState.confirmationReason ?: stringResource(R.string.control_confirm_default),
                            style = MaterialTheme.typography.bodySmall,
                            color = SpaidyWhite,
                            modifier = Modifier.testTag("panel_action_confirm_reason"),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onCancelAction,
                                border = BorderStroke(1.dp, SpaidyBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SpaidySilver),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("panel_action_cancel_button"),
                            ) {
                                Text(stringResource(R.string.action_cancel), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onConfirmAction,
                                border = BorderStroke(1.dp, SpaidyCyanHairline),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = SpaidyCyanDeep.copy(alpha = 0.55f),
                                    contentColor = SpaidyWhite,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("panel_action_confirm_button"),
                            ) {
                                Text(stringResource(R.string.control_confirm_button), maxLines = 1)
                            }
                        }
                    }
                }
            } else if (actionState.hasActiveOverlayState) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SpaidyCharcoal.copy(alpha = 0.90f),
                    border = BorderStroke(
                        1.dp,
                        if (actionState.status == ActionExecutionStatus.FAILED || actionState.status == ActionExecutionStatus.BLOCKED) {
                            SpaidyRedHairline
                        } else {
                            SpaidyCyanHairline
                        },
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = actionState.understoodCommand.ifBlank { stringResource(R.string.control_card_title) },
                            style = MaterialTheme.typography.labelSmall,
                            color = SpaidyCyanSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = actionState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = SpaidySilver,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("panel_action_status_text"),
                        )
                    }
                }
            }

            // Visible live microphone activity banner
            if (isListening) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SpaidyCyanDeep.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, SpaidyCyanHairline),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = null,
                            tint = SpaidyCyan,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(R.string.overlay_mic_live_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = SpaidyCyanSoft,
                        )
                    }
                }
            }

            // Compact live animated SPAIDY character stage
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SpaidyCharacterStage(
                    characterState = characterState,
                    showWaveform = true,
                    waveformHeight = 20.dp,
                    modifier = Modifier.width(104.dp),
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatusPillRow(
                        label = stringResource(R.string.overlay_indicator_listening),
                        active = isListening,
                        accentCyan = true,
                    )
                    StatusPillRow(
                        label = stringResource(R.string.overlay_indicator_thinking),
                        active = isThinking,
                        accentCyan = true,
                    )
                    StatusPillRow(
                        label = stringResource(R.string.overlay_indicator_speaking),
                        active = isSpeaking,
                        accentCyan = false,
                    )
                    Text(
                        text = stringResource(R.string.overlay_tap_to_talk_fallback),
                        style = MaterialTheme.typography.labelSmall,
                        color = SpaidySlate,
                        maxLines = 2,
                    )
                }
            }

            // Conversation transcript & streaming Gemini reply
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 66.dp, max = 148.dp),
                shape = RoundedCornerShape(14.dp),
                color = SpaidyCharcoal.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, SpaidyHairline),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    when {
                        displayedUserText.isNotBlank() -> {
                            Text(
                                text = "${stringResource(R.string.transcript_final_label)}: $displayedUserText",
                                style = MaterialTheme.typography.bodySmall,
                                color = SpaidySilver,
                            )
                        }
                        displayedReply.isBlank() && errorText == null -> {
                            Text(
                                text = stringResource(
                                    if (hasMicPermission) {
                                        R.string.overlay_transcript_empty
                                    } else {
                                        R.string.overlay_mic_permission_needed
                                    },
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = SpaidySlate,
                            )
                        }
                    }

                    if (brainState.status == SpaidyBrainStatus.THINKING && displayedReply.isBlank()) {
                        Text(
                            text = stringResource(R.string.ai_reply_streaming),
                            style = MaterialTheme.typography.bodySmall,
                            color = SpaidyCyanSoft,
                        )
                    } else if (displayedReply.isNotBlank()) {
                        Text(
                            text = displayedReply,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SpaidyWhite,
                            modifier = Modifier.testTag("panel_ai_reply_text"),
                        )
                        if (displayedModel.isNotBlank()) {
                            Text(
                                text = displayedModel,
                                style = MaterialTheme.typography.labelSmall,
                                color = SpaidySlate,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    errorText?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = SpaidyRedBright,
                            modifier = Modifier.testTag("panel_error_text"),
                        )
                    }
                }
            }

            // Consequential action confirmation gate before turning off the floating assistant
            if (confirmDisable) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SpaidyRedDeep.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, SpaidyRedHairline),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = SpaidyRedBright,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.overlay_confirm_disable_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = SpaidyWhite,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { confirmDisable = false },
                                border = BorderStroke(1.dp, SpaidyBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SpaidySilver),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("panel_cancel_disable_button"),
                            ) {
                                Text(stringResource(R.string.action_cancel), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onDisableService,
                                border = BorderStroke(1.dp, SpaidyRedHairline),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SpaidyRedBright),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("panel_confirm_disable_button"),
                            ) {
                                Text(stringResource(R.string.overlay_confirm_disable_yes), maxLines = 1)
                            }
                        }
                    }
                }
            } else {
                // Primary panel actions: Mic (tap-to-talk), Stop (halts mic/AI/TTS), Exit service
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onMicClick,
                        border = BorderStroke(
                            width = 1.5.dp,
                            color = if (isListening) SpaidyCyan else SpaidyRedHairline,
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isListening) SpaidyCyanDeep.copy(alpha = 0.65f) else SpaidyRedDeep.copy(alpha = 0.45f),
                            contentColor = SpaidyWhite,
                        ),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("panel_mic_button"),
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(if (isListening) R.string.control_listening_label else R.string.control_mic_label),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }

                    OutlinedButton(
                        onClick = onStopClick,
                        enabled = isBusyOrActive,
                        border = BorderStroke(1.dp, if (isBusyOrActive) SpaidyRedBright else SpaidyBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isBusyOrActive) SpaidyRedBright else SpaidySlate,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("panel_stop_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.control_stop_label),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }

                    IconButton(
                        onClick = { confirmDisable = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("panel_exit_service_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PowerSettingsNew,
                            contentDescription = stringResource(R.string.cd_panel_disable_service),
                            tint = SpaidyRedBright,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            HorizontalDivider(color = SpaidyHairline)

            Text(
                text = stringResource(R.string.overlay_privacy_footer),
                style = MaterialTheme.typography.labelSmall,
                color = SpaidySlate,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun StatusPillRow(
    label: String,
    active: Boolean,
    accentCyan: Boolean,
) {
    val activeColor = if (accentCyan) SpaidyCyan else SpaidyRedBright
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (active) activeColor else SpaidyGraphite),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) SpaidyWhite else SpaidySlate,
            maxLines = 1,
        )
    }
}
