package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ai.SpaidyBrainUiState
import com.example.overlay.SpaidyOverlayStatus
import com.example.ui.components.SpaidyMemorySection
import com.example.ui.components.SpaidyOverlayControlSection
import com.example.ui.components.SpaidyVoiceSettingsSection
import com.example.ui.model.SpaidyVisualState
import com.example.wakeword.WakeWordSnapshot
import com.example.ui.theme.SpaidyBorder
import com.example.ui.theme.SpaidyCarbon
import com.example.ui.theme.SpaidyCharcoal
import com.example.ui.theme.SpaidyCyan
import com.example.ui.theme.SpaidyCyanHairline
import com.example.ui.theme.SpaidyCyanSoft
import com.example.ui.theme.SpaidyHairline
import com.example.ui.theme.SpaidyObsidian
import com.example.ui.theme.SpaidyRed
import com.example.ui.theme.SpaidySilver
import com.example.ui.theme.SpaidySlate
import com.example.ui.theme.SpaidyVoid
import com.example.ui.theme.SpaidyWhite
import com.example.voice.SpaidyVoiceSettings
import com.example.voice.SpaidyVoiceSnapshot

/**
 * Voice & Design System sheet accessible from the dashboard Settings button.
 * Combines Phase 3 TTS voice configuration with Phase 1/2 color, typography,
 * and character state previews.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpaidyDesignSystemSheet(
    selectedState: SpaidyVisualState,
    voiceSnapshot: SpaidyVoiceSnapshot,
    brainState: SpaidyBrainUiState,
    overlayStatus: SpaidyOverlayStatus,
    hasOverlayPermission: Boolean,
    overlayPermissionDeniedHint: Boolean,
    wakeWordSnapshot: WakeWordSnapshot,
    onRequestStartOverlay: () -> Unit,
    onStopOverlay: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onUpdateVoiceSettings: (SpaidyVoiceSettings) -> Unit,
    onTestVoice: (String) -> Unit,
    onStopVoice: () -> Unit,
    onToggleSaveHistory: (Boolean) -> Unit,
    onToggleUseMemories: (Boolean) -> Unit,
    onSaveApprovedMemory: (String, String) -> Unit,
    onDeleteApprovedMemory: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onClearAllMemories: () -> Unit,
    onSelectState: (SpaidyVisualState) -> Unit,
    onReplaySplash: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SpaidyCarbon,
        contentColor = SpaidyWhite,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(SpaidyBorder),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.settings_sheet_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = SpaidyWhite,
                    )
                    Text(
                        text = stringResource(R.string.settings_sheet_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = SpaidyCyanSoft,
                    )
                }

                val iconPreviewPainter = if (LocalInspectionMode.current) {
                    painterResource(R.drawable.spaidy_launcher_icon_1798732150609)
                } else {
                    null
                }
                Surface(
                    modifier = Modifier.size(52.dp),
                    shape = CircleShape,
                    color = SpaidyVoid,
                    border = BorderStroke(1.dp, SpaidyBorder),
                ) {
                    AsyncImage(
                        model = R.drawable.spaidy_launcher_icon_1798732150609,
                        contentDescription = stringResource(R.string.cd_launcher_emblem),
                        placeholder = iconPreviewPainter,
                        error = iconPreviewPainter,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                }
            }

            // Phase 5 Floating Assistant & Wake-Word Controls
            SpaidyOverlayControlSection(
                overlayStatus = overlayStatus,
                hasOverlayPermission = hasOverlayPermission,
                overlayPermissionDeniedHint = overlayPermissionDeniedHint,
                wakeWordSnapshot = wakeWordSnapshot,
                onRequestStartOverlay = onRequestStartOverlay,
                onStopOverlay = onStopOverlay,
                onToggleWakeWord = onToggleWakeWord,
            )

            HorizontalDivider(color = SpaidyHairline)

            // Phase 3 Voice Output Settings
            SpaidyVoiceSettingsSection(
                snapshot = voiceSnapshot,
                onUpdateSettings = onUpdateVoiceSettings,
                onTestVoice = onTestVoice,
                onStopVoice = onStopVoice,
            )

            HorizontalDivider(color = SpaidyHairline)

            // Phase 4 Memory & AI Model Controls
            SpaidyMemorySection(
                brainState = brainState,
                onToggleSaveHistory = onToggleSaveHistory,
                onToggleUseMemories = onToggleUseMemories,
                onSaveApprovedMemory = onSaveApprovedMemory,
                onDeleteApprovedMemory = onDeleteApprovedMemory,
                onClearHistory = onClearHistory,
                onClearAllMemories = onClearAllMemories,
            )

            HorizontalDivider(color = SpaidyHairline)

            // All 6 character states gallery
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.settings_states_label).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = SpaidySlate,
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SpaidyVisualState.entries.chunked(3).forEach { rowStates ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowStates.forEach { state ->
                                val active = state == selectedState
                                val borderColor = if (active) {
                                    when {
                                        state.isErrorState -> SpaidyRed
                                        state.isSleepingState -> SpaidySlate
                                        state.usesCyanDominance -> SpaidyCyan
                                        else -> SpaidyRed
                                    }
                                } else {
                                    SpaidyHairline
                                }
                                val thumbPreview = if (LocalInspectionMode.current) {
                                    painterResource(state.imageRes)
                                } else {
                                    null
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onSelectState(state) }
                                        .testTag("sheet_${state.tag}"),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = SpaidyVoid,
                                        border = BorderStroke(if (active) 1.5.dp else 1.dp, borderColor),
                                    ) {
                                        AsyncImage(
                                            model = state.imageRes,
                                            contentDescription = stringResource(state.labelRes),
                                            placeholder = thumbPreview,
                                            error = thumbPreview,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(3f / 4f),
                                            contentScale = ContentScale.Crop,
                                        )
                                    }
                                    Text(
                                        text = stringResource(state.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) SpaidyWhite else SpaidySlate,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = SpaidyHairline)

            // Color tokens showcase
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.settings_palette_label).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = SpaidySlate,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ColorSwatch(label = "BLACK", color = SpaidyObsidian, modifier = Modifier.weight(1f))
                    ColorSwatch(label = "RED", color = SpaidyRed, modifier = Modifier.weight(1f))
                    ColorSwatch(label = "CHARCOAL", color = SpaidyCharcoal, modifier = Modifier.weight(1f))
                    ColorSwatch(label = "CYAN", color = SpaidyCyan, modifier = Modifier.weight(1f))
                    ColorSwatch(label = "WHITE", color = SpaidyWhite, modifier = Modifier.weight(1f))
                }
            }

            HorizontalDivider(color = SpaidyHairline)

            // Typography samples
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.settings_typography_label).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = SpaidySlate,
                )
                Text(
                    text = "ORBITRON · SPAIDY",
                    style = MaterialTheme.typography.titleLarge,
                    color = SpaidyWhite,
                )
                Text(
                    text = "Space Grotesk · Hey, I'm Spaidy.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = SpaidySilver,
                )
                Text(
                    text = "JetBrains Mono · PHASE 08 // COM.SPAIDY.AI",
                    style = MaterialTheme.typography.labelMedium,
                    color = SpaidyCyanSoft,
                )
            }

            // Scope disclaimer
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SpaidyCharcoal,
                border = BorderStroke(1.dp, SpaidyHairline),
            ) {
                Text(
                    text = stringResource(R.string.settings_scope_notice),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SpaidySlate,
                    modifier = Modifier.padding(14.dp),
                )
            }

            // Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onReplaySplash,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("replay_splash_button"),
                    border = BorderStroke(1.dp, SpaidyCyanHairline),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SpaidyCyanSoft),
                ) {
                    Text(
                        text = stringResource(R.string.settings_replay_splash),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("close_sheet_button"),
                    border = BorderStroke(1.dp, SpaidyBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SpaidyWhite),
                ) {
                    Text(
                        text = stringResource(R.string.settings_sheet_close),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSwatch(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(color)
                .padding(1.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SpaidySlate,
            maxLines = 1,
        )
    }
}
