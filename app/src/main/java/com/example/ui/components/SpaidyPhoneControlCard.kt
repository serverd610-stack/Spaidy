package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.control.ActionExecutionStatus
import com.example.control.SpaidyActionHistoryEntry
import com.example.control.SpaidyActionUiState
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

/**
 * Compact Phase 7 Phone Control card displaying:
 * - Accessibility permission status & manual Settings launch
 * - Understood command, planned steps, live status, completed/failed result
 * - Explicit confirmation banner (Confirm / Cancel) for consequential actions
 * - Immediate Stop/Cancel action controls
 * - Quick supported test commands & recent action history
 */
@Composable
fun SpaidyPhoneControlCard(
    actionState: SpaidyActionUiState,
    history: List<SpaidyActionHistoryEntry>,
    enabledInSettings: Boolean,
    isConnected: Boolean,
    permissionDeniedHint: Boolean,
    onRequestEnableAccessibility: () -> Unit,
    onRunQuickCommand: (String) -> Unit,
    onConfirmAction: () -> Unit,
    onCancelPendingAction: () -> Unit,
    onCancelActiveAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val badgeRes = when {
        actionState.status == ActionExecutionStatus.AWAITING_CONFIRMATION -> R.string.control_status_confirm
        actionState.isRunning -> R.string.control_status_running
        actionState.status == ActionExecutionStatus.COMPLETED -> R.string.control_status_completed
        actionState.status == ActionExecutionStatus.BLOCKED -> R.string.control_status_blocked
        actionState.status == ActionExecutionStatus.FAILED -> R.string.control_status_failed
        actionState.status == ActionExecutionStatus.CANCELLED -> R.string.control_status_cancelled
        isConnected -> R.string.control_status_connected
        enabledInSettings -> R.string.control_status_reconnecting
        else -> R.string.control_status_disabled
    }
    val badgeCyan = when (actionState.status) {
        ActionExecutionStatus.FAILED,
        ActionExecutionStatus.BLOCKED,
        ActionExecutionStatus.AWAITING_CONFIRMATION,
        -> false
        else -> isConnected || actionState.isRunning || actionState.status == ActionExecutionStatus.COMPLETED
    }
    val cancelCd = stringResource(R.string.cd_cancel_phone_action)
    val enableCd = stringResource(R.string.cd_enable_accessibility)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("phone_control_card"),
        shape = RoundedCornerShape(20.dp),
        color = SpaidyCharcoal.copy(alpha = 0.90f),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                actionState.status == ActionExecutionStatus.AWAITING_CONFIRMATION ||
                    actionState.status == ActionExecutionStatus.FAILED ||
                    actionState.status == ActionExecutionStatus.BLOCKED -> SpaidyRedHairline
                actionState.isRunning || isConnected -> SpaidyCyanHairline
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
            // Header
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
                        imageVector = Icons.Outlined.AccessibilityNew,
                        contentDescription = null,
                        tint = if (isConnected) SpaidyCyan else SpaidySlate,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.control_card_title).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isConnected) SpaidyWhite else SpaidySlate,
                    )
                }
                SpaidyPhaseBadge(
                    text = stringResource(badgeRes),
                    accentCyan = badgeCyan,
                )
            }

            // Accessibility status & manual Settings link
            Text(
                text = stringResource(
                    when {
                        isConnected -> R.string.control_accessibility_ready
                        enabledInSettings -> R.string.control_accessibility_reconnecting
                        else -> R.string.control_accessibility_off
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = if (isConnected) SpaidySilver else SpaidySlate,
            )

            if (!isConnected) {
                OutlinedButton(
                    onClick = onRequestEnableAccessibility,
                    border = BorderStroke(1.dp, SpaidyCyanHairline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = SpaidyCyanDeep.copy(alpha = 0.42f),
                        contentColor = SpaidyWhite,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .semantics { contentDescription = enableCd }
                        .testTag("control_enable_accessibility_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccessibilityNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (enabledInSettings) R.string.control_open_accessibility_settings else R.string.control_enable_accessibility,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            if (permissionDeniedHint && !enabledInSettings) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SpaidyRed.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, SpaidyRedHairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.control_accessibility_denied_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = SpaidyRedBright,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("control_denied_notice"),
                    )
                }
            }

            // Explicit confirmation gate for consequential actions
            if (actionState.pendingConfirmation != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SpaidyRedDeep.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, SpaidyRedHairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("control_confirmation_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = SpaidyRedBright,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.control_confirm_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = SpaidyWhite,
                            )
                        }
                        Text(
                            text = actionState.confirmationReason ?: stringResource(R.string.control_confirm_default),
                            style = MaterialTheme.typography.bodySmall,
                            color = SpaidySilver,
                        )
                        if (actionState.understoodCommand.isNotBlank()) {
                            Text(
                                text = "${stringResource(R.string.control_understood_label)}: ${actionState.understoodCommand}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SpaidyCyanSoft,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onCancelPendingAction,
                                border = BorderStroke(1.dp, SpaidyBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SpaidySilver),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("control_confirm_cancel_button"),
                            ) {
                                Text(stringResource(R.string.action_cancel))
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
                                    .testTag("control_confirm_approve_button"),
                            ) {
                                Text(stringResource(R.string.control_confirm_button))
                            }
                        }
                    }
                }
            }

            // Active / latest command telemetry
            if (actionState.hasActiveOverlayState) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SpaidyGraphite.copy(alpha = 0.70f),
                    border = BorderStroke(
                        1.dp,
                        when (actionState.status) {
                            ActionExecutionStatus.FAILED,
                            ActionExecutionStatus.BLOCKED,
                            -> SpaidyRedHairline
                            ActionExecutionStatus.COMPLETED -> SpaidyCyanHairline
                            else -> SpaidyBorder
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("control_status_panel"),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (actionState.understoodCommand.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.control_understood_label).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = SpaidySlate,
                            )
                            Text(
                                text = actionState.understoodCommand,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SpaidyWhite,
                            )
                        }

                        if (actionState.plannedSteps.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.control_planned_label).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = SpaidySlate,
                            )
                            actionState.plannedSteps.forEachIndexed { idx, step ->
                                val done = idx < actionState.completedSteps.size
                                val active = idx == actionState.currentStepIndex && actionState.isRunning
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (done) {
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = null,
                                            tint = SpaidyCyan,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                    Text(
                                        text = "${idx + 1}. $step",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when {
                                            active -> SpaidyCyanSoft
                                            done -> SpaidyWhite
                                            else -> SpaidySilver
                                        },
                                    )
                                }
                            }
                        }

                        if (actionState.isRunning) {
                            LinearProgressIndicator(
                                color = SpaidyCyan,
                                trackColor = SpaidyCharcoal,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp),
                            )
                        }

                        if (actionState.statusMessage.isNotBlank()) {
                            Text(
                                text = actionState.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (actionState.status == ActionExecutionStatus.FAILED ||
                                    actionState.status == ActionExecutionStatus.BLOCKED
                                ) {
                                    SpaidyRedBright
                                } else {
                                    SpaidyCyanSoft
                                },
                                modifier = Modifier.testTag("control_status_message"),
                            )
                        }

                        if (actionState.isRunning) {
                            OutlinedButton(
                                onClick = onCancelActiveAction,
                                border = BorderStroke(1.dp, SpaidyRedHairline),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SpaidyRedBright),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .semantics { contentDescription = cancelCd }
                                    .testTag("control_stop_action_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.StopCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.control_stop_action))
                            }
                        }
                    }
                }
            }

            // Quick supported commands row
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.control_quick_heading).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = SpaidySlate,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickActionChip("Open Settings", onClick = { onRunQuickCommand("Open Settings") }, testTag = "quick_cmd_settings")
                    QuickActionChip("Back", onClick = { onRunQuickCommand("Go back") }, testTag = "quick_cmd_back")
                    QuickActionChip("Scroll Down", onClick = { onRunQuickCommand("Scroll down") }, testTag = "quick_cmd_scroll_down")
                    QuickActionChip("Scroll Up", onClick = { onRunQuickCommand("Scroll up") }, testTag = "quick_cmd_scroll_up")
                    QuickActionChip("Buttons", onClick = { onRunQuickCommand("Identify buttons") }, testTag = "quick_cmd_buttons")
                }
            }

            // Recent action history
            if (history.isNotEmpty()) {
                HorizontalDivider(thickness = 1.dp, color = SpaidyHairline)
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("control_history_list"),
                ) {
                    Text(
                        text = stringResource(R.string.control_history_heading).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = SpaidySlate,
                    )
                    history.take(4).forEach { entry ->
                        val isAlert = entry.status == ActionExecutionStatus.FAILED ||
                            entry.status == ActionExecutionStatus.BLOCKED
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SpaidyGraphite.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, SpaidyHairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = entry.command,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SpaidyWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = entry.status.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isAlert) SpaidyRedBright else SpaidyCyanSoft,
                                    )
                                }
                                Text(
                                    text = entry.detailMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SpaidySilver,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.control_history_empty),
                    style = MaterialTheme.typography.labelSmall,
                    color = SpaidySlate,
                )
            }

            Text(
                text = stringResource(R.string.control_scope_footer),
                style = MaterialTheme.typography.labelSmall,
                color = SpaidySlate,
            )
        }
    }
}

@Composable
private fun QuickActionChip(
    label: String,
    onClick: () -> Unit,
    testTag: String,
) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, SpaidyBorder),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = SpaidyCyanSoft),
        modifier = Modifier
            .height(48.dp)
            .testTag(testTag),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
        )
    }
}

/**
 * Prominent pre-permission disclosure dialog shown before taking the user to
 * Android Accessibility Settings. Never enables permissions automatically.
 */
@Composable
fun SpaidyAccessibilityDisclosureDialog(
    onOpenSettings: () -> Unit,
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
                text = stringResource(R.string.control_disclosure_title),
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.control_disclosure_body),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onOpenSettings,
                colors = ButtonDefaults.textButtonColors(contentColor = SpaidyCyanSoft),
                modifier = Modifier.testTag("control_disclosure_confirm"),
            ) {
                Text(stringResource(R.string.control_disclosure_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = SpaidySlate),
                modifier = Modifier.testTag("control_disclosure_dismiss"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Cancel,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.control_disclosure_dismiss))
            }
        },
    )
}
