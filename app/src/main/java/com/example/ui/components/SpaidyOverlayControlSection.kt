package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BubbleChart
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.overlay.SpaidyOverlayStatus
import com.example.ui.theme.SpaidyBorder
import com.example.ui.theme.SpaidyCharcoal
import com.example.ui.theme.SpaidyCyan
import com.example.ui.theme.SpaidyCyanDeep
import com.example.ui.theme.SpaidyCyanHairline
import com.example.ui.theme.SpaidyCyanSoft
import com.example.ui.theme.SpaidyGraphite
import com.example.ui.theme.SpaidyHairline
import com.example.ui.theme.SpaidyRedBright
import com.example.ui.theme.SpaidyRedHairline
import com.example.ui.theme.SpaidySilver
import com.example.ui.theme.SpaidySlate
import com.example.ui.theme.SpaidyWhite
import com.example.wakeword.WakeWordSnapshot

/**
 * Settings section managing the Phase 5 floating assistant overlay permission,
 * foreground service lifecycle, honest wake-word preparation toggle, and
 * privacy/safety disclosures.
 */
@Composable
fun SpaidyOverlayControlSection(
    overlayStatus: SpaidyOverlayStatus,
    hasOverlayPermission: Boolean,
    overlayPermissionDeniedHint: Boolean,
    wakeWordSnapshot: WakeWordSnapshot,
    onRequestStartOverlay: () -> Unit,
    onStopOverlay: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.overlay_section_title).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = SpaidyCyanSoft,
            )
            SpaidyPhaseBadge(
                text = stringResource(
                    if (overlayStatus.isRunning) R.string.overlay_status_running else R.string.overlay_status_stopped,
                ),
                accentCyan = overlayStatus.isRunning,
            )
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = SpaidyCharcoal,
            border = BorderStroke(
                1.dp,
                if (overlayStatus.isRunning) SpaidyCyanHairline else SpaidyHairline,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(
                        if (hasOverlayPermission) R.string.overlay_perm_granted else R.string.overlay_perm_missing,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (hasOverlayPermission) SpaidyCyanSoft else SpaidySilver,
                )

                if (overlayPermissionDeniedHint && !hasOverlayPermission) {
                    Text(
                        text = stringResource(R.string.overlay_permission_denied_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = SpaidyRedBright,
                        modifier = Modifier.testTag("overlay_denied_notice"),
                    )
                }

                overlayStatus.lastError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = SpaidyRedBright,
                        modifier = Modifier.testTag("overlay_error_notice"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (overlayStatus.isRunning) {
                        OutlinedButton(
                            onClick = onStopOverlay,
                            border = BorderStroke(1.dp, SpaidyRedHairline),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SpaidyRedBright),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("overlay_stop_service_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.StopCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.overlay_stop_button))
                        }
                    } else {
                        OutlinedButton(
                            onClick = onRequestStartOverlay,
                            border = BorderStroke(1.dp, SpaidyCyanHairline),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = SpaidyCyanDeep.copy(alpha = 0.45f),
                                contentColor = SpaidyWhite,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("overlay_start_service_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BubbleChart,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (hasOverlayPermission) R.string.overlay_start_button else R.string.overlay_grant_button,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Honest Wake-Word Preparation Card (Tap-to-talk remains the active fallback)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = SpaidyCharcoal,
            border = BorderStroke(1.dp, SpaidyHairline),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.wakeword_section_title).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = SpaidySlate,
                    )
                    SpaidyPhaseBadge(
                        text = stringResource(R.string.wakeword_badge_standby),
                        accentCyan = false,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.wakeword_toggle_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SpaidyWhite,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = wakeWordSnapshot.config.enabled,
                        onCheckedChange = onToggleWakeWord,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = SpaidyWhite,
                            checkedTrackColor = SpaidyCyan,
                            uncheckedThumbColor = SpaidySlate,
                            uncheckedTrackColor = SpaidyGraphite,
                        ),
                        modifier = Modifier.testTag("wakeword_toggle_switch"),
                    )
                }

                Text(
                    text = wakeWordSnapshot.statusDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = SpaidySlate,
                    modifier = Modifier.testTag("wakeword_status_detail"),
                )
            }
        }
    }
}

/**
 * Clear pre-permission explanation shown before redirecting the user to Android
 * "Display over other apps" Settings.
 */
@Composable
fun SpaidyOverlayDisclosureDialog(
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
                text = stringResource(R.string.overlay_disclosure_title),
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.overlay_disclosure_body),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onOpenSettings,
                colors = ButtonDefaults.textButtonColors(contentColor = SpaidyCyanSoft),
                modifier = Modifier.testTag("overlay_disclosure_confirm"),
            ) {
                Text(stringResource(R.string.overlay_disclosure_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = SpaidySlate),
                modifier = Modifier.testTag("overlay_disclosure_dismiss"),
            ) {
                Text(stringResource(R.string.overlay_disclosure_dismiss))
            }
        },
    )
}
