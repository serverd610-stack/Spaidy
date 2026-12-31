package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.ScreenSearchDesktop
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.memory.ConversationMessageEntity
import com.example.ui.theme.SpaidyBorder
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
import com.example.vision.ScreenCaptureState
import com.example.vision.SpaidyVisionUiState

/**
 * Compact Phase 6 Screen Vision & Understanding card.
 * Exposes explicit MediaProjection Start/Stop controls, visible SHARING SCREEN indicator,
 * Analyze Screen trigger, zero-permission Photo Picker screenshot analysis, live analysis state,
 * honest permission/revocation/privacy messages, and recent screen-related text history.
 */
@Composable
fun SpaidyScreenVisionCard(
    captureState: ScreenCaptureState,
    visionState: SpaidyVisionUiState,
    history: List<ConversationMessageEntity>,
    permissionDeniedHint: Boolean,
    onStartSharing: () -> Unit,
    onStopSharing: () -> Unit,
    onAnalyzeScreen: () -> Unit,
    onPickScreenshot: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isSharing = captureState.isSharing
    val isAnalyzing = visionState.isAnalyzing || captureState.isAnalyzing
    val statusBadgeText = stringResource(
        when {
            isAnalyzing -> R.string.vision_status_analyzing
            isSharing -> R.string.vision_sharing_live_badge
            captureState.isRevoked -> R.string.vision_status_revoked
            else -> R.string.vision_status_off
        },
    )
    val errorText = visionState.errorMessage ?: captureState.statusError
    val screenHistory = buildScreenHistoryPairs(history)
    val activeModelBadge = when {
        visionState.lastModelUsed == "mlkit-ocr-local" || visionState.lastModelUsed == "mlkit-ocr-offline" ->
            stringResource(R.string.vision_local_ocr_badge)
        visionState.lastModelUsed == "privacy-guard" || visionState.lastModelUsed == "on-device-guard" ->
            stringResource(R.string.vision_privacy_guard_badge)
        visionState.lastModelUsed.isNotBlank() -> visionState.lastModelUsed
        else -> null
    }
    val stopCd = stringResource(R.string.cd_stop_screen_share)
    val analyzeCd = stringResource(R.string.cd_analyze_screen)
    val screenshotCd = stringResource(R.string.cd_pick_screenshot)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("screen_vision_card"),
        shape = RoundedCornerShape(20.dp),
        color = SpaidyCharcoal.copy(alpha = 0.90f),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isSharing -> SpaidyRedHairline
                isAnalyzing -> SpaidyCyanHairline
                else -> SpaidyHairline
            },
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header row with explicit live screen-sharing badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Visibility,
                        contentDescription = null,
                        tint = if (isSharing) SpaidyRedBright else SpaidyCyanSoft,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.vision_card_title).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSharing) SpaidyWhite else SpaidySlate,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isSharing) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(SpaidyRed),
                        )
                    }
                    SpaidyPhaseBadge(
                        text = statusBadgeText,
                        accentCyan = !isSharing && !captureState.isRevoked,
                    )
                }
            }

            // Helpful status copy
            Text(
                text = stringResource(
                    if (isSharing) R.string.vision_live_hint else R.string.vision_ready_hint,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = if (isSharing) SpaidyWhite else SpaidySilver,
            )

            // Primary actions: Start / Stop Screen Sharing + Screenshot Picker
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isSharing) {
                    OutlinedButton(
                        onClick = onStopSharing,
                        border = BorderStroke(1.dp, SpaidyRedHairline),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SpaidyRedDeep.copy(alpha = 0.55f),
                            contentColor = SpaidyWhite,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .semantics { contentDescription = stopCd }
                            .testTag("vision_stop_share_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.StopCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.vision_share_stop),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onStartSharing,
                        border = BorderStroke(1.dp, SpaidyCyanHairline),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SpaidyCyanDeep.copy(alpha = 0.45f),
                            contentColor = SpaidyWhite,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("vision_start_share_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ScreenSearchDesktop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.vision_share_start),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                OutlinedButton(
                    onClick = onPickScreenshot,
                    enabled = !isAnalyzing,
                    border = BorderStroke(1.dp, SpaidyBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SpaidyCyanSoft),
                    modifier = Modifier
                        .height(48.dp)
                        .semantics { contentDescription = screenshotCd }
                        .testTag("vision_pick_screenshot_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.vision_pick_screenshot),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
            }

            // Analyze Screen button while sharing is active
            if (isSharing) {
                OutlinedButton(
                    onClick = onAnalyzeScreen,
                    enabled = !isAnalyzing,
                    border = BorderStroke(1.dp, SpaidyCyanHairline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = SpaidyCyanDeep.copy(alpha = 0.35f),
                        contentColor = SpaidyCyanSoft,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .semantics { contentDescription = analyzeCd }
                        .testTag("vision_analyze_screen_button"),
                ) {
                    if (isAnalyzing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = SpaidyCyanSoft,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (isAnalyzing) R.string.vision_state_analyzing else R.string.vision_analyze_now,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            } else if (isAnalyzing) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vision_loading_indicator"),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = SpaidyCyanSoft,
                    )
                    Text(
                        text = stringResource(R.string.vision_state_analyzing),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SpaidyCyanSoft,
                    )
                }
            }

            // Live streaming or latest visual analysis output
            val summaryText = visionState.streamingAnalysis.ifBlank { visionState.lastAnalysis }
            if (summaryText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SpaidyCyanDeep.copy(alpha = 0.24f),
                    border = BorderStroke(1.dp, SpaidyCyanHairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = visionState.lastSourceTag.ifBlank { "[Screen Vision]" },
                                style = MaterialTheme.typography.labelSmall,
                                color = SpaidyCyanSoft,
                            )
                            activeModelBadge?.let { badge ->
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SpaidySlate,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SpaidyWhite,
                            modifier = Modifier.testTag("vision_analysis_summary"),
                        )
                    }
                }
            }

            // Permission denial feedback
            if (permissionDeniedHint && !isSharing) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SpaidyRed.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, SpaidyRedHairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.vision_permission_denied_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = SpaidyRedBright,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("vision_denied_notice"),
                    )
                }
            }

            // Runtime error or revocation notice
            errorText?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SpaidyRed.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, SpaidyRedHairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = SpaidyRedBright,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("vision_error_notice"),
                    )
                }
            }

            // Recent screen-related text-only history entries
            if (screenHistory.isNotEmpty()) {
                HorizontalDivider(thickness = 1.dp, color = SpaidyHairline)
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("vision_history_list"),
                ) {
                    Text(
                        text = stringResource(R.string.vision_history_heading).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = SpaidySlate,
                    )
                    screenHistory.forEach { (prompt, answer) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SpaidyGraphite.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, SpaidyHairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SpaidyCyanSoft,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (answer.isNotBlank()) {
                                    Text(
                                        text = answer,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SpaidySilver,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.vision_history_empty),
                    style = MaterialTheme.typography.labelSmall,
                    color = SpaidySlate,
                )
            }

            Text(
                text = stringResource(R.string.vision_privacy_note),
                style = MaterialTheme.typography.labelSmall,
                color = SpaidySlate,
            )
        }
    }
}

private fun buildScreenHistoryPairs(history: List<ConversationMessageEntity>): List<Pair<String, String>> {
    val pairs = mutableListOf<Pair<String, String>>()
    var i = 0
    while (i < history.size) {
        val entry = history[i]
        val isScreenPrompt = entry.role == "user" && (
            entry.content.startsWith("[Screen Vision]") ||
                entry.content.startsWith("[Screenshot]")
            )
        if (isScreenPrompt) {
            val reply = history.getOrNull(i + 1)?.takeIf { it.role != "user" }?.content.orEmpty()
            pairs.add(entry.content to reply)
        }
        i++
    }
    return pairs.takeLast(3).reversed()
}

/**
 * Clear pre-consent explanation shown before launching Android's `MediaProjection`
 * system screen-sharing dialog.
 */
@Composable
fun SpaidyScreenShareDisclosureDialog(
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SpaidyCharcoal,
        titleContentColor = SpaidyWhite,
        textContentColor = SpaidySilver,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Shield,
                contentDescription = null,
                tint = SpaidyCyanSoft,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.vision_disclosure_title),
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.vision_disclosure_body),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onContinue,
                colors = ButtonDefaults.textButtonColors(contentColor = SpaidyCyanSoft),
                modifier = Modifier.testTag("vision_disclosure_confirm"),
            ) {
                Text(stringResource(R.string.vision_disclosure_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = SpaidySlate),
                modifier = Modifier.testTag("vision_disclosure_dismiss"),
            ) {
                Text(stringResource(R.string.vision_disclosure_dismiss))
            }
        },
    )
}
