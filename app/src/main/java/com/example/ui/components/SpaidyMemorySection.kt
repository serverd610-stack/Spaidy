package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.SpaidyBrainUiState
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

/**
 * Memory controls, privacy toggles, explicitly approved memory editor,
 * and honest Gemini model/quota disclosure inside the Settings sheet.
 */
@Composable
fun SpaidyMemorySection(
    brainState: SpaidyBrainUiState,
    onToggleSaveHistory: (Boolean) -> Unit,
    onToggleUseMemories: (Boolean) -> Unit,
    onSaveApprovedMemory: (String, String) -> Unit,
    onDeleteApprovedMemory: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onClearAllMemories: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var draftLabel by rememberSaveable { mutableStateOf("") }
    var draftValue by rememberSaveable { mutableStateOf("") }

    val quickLabel = stringResource(R.string.settings_memory_project_label)
    val quickValue = stringResource(R.string.settings_memory_project_value)
    val hasProjectMemory = brainState.approvedMemories.any {
        it.label.equals(quickLabel, ignoreCase = true) && it.value.contains("SPAIDY", ignoreCase = true)
    }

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
                text = stringResource(R.string.settings_memory_section).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = SpaidySlate,
            )
            SpaidyPhaseBadge(text = stringResource(R.string.conversation_preview_tag))
        }

        // Counts badge
        Text(
            text = stringResource(
                R.string.settings_memory_count,
                brainState.history.size,
                brainState.approvedMemories.size,
            ),
            style = MaterialTheme.typography.labelSmall,
            color = SpaidyCyanSoft,
            modifier = Modifier.testTag("memory_counts_text"),
        )

        // Privacy toggles
        MemoryToggleCard(
            title = stringResource(R.string.settings_save_history_label),
            subtitle = stringResource(R.string.settings_save_history_note),
            checked = brainState.saveHistoryEnabled,
            onCheckedChange = onToggleSaveHistory,
            testTag = "toggle_save_history",
        )

        MemoryToggleCard(
            title = stringResource(R.string.settings_use_memories_label),
            subtitle = stringResource(R.string.settings_use_memories_note),
            checked = brainState.useApprovedMemories,
            onCheckedChange = onToggleUseMemories,
            testTag = "toggle_use_memories",
        )

        // Explicit memory approval form
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = SpaidyCharcoal,
            border = BorderStroke(1.dp, SpaidyHairline),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_memory_add_heading),
                    style = MaterialTheme.typography.titleSmall,
                    color = SpaidyWhite,
                )

                OutlinedTextField(
                    value = draftLabel,
                    onValueChange = { draftLabel = it },
                    label = { Text(stringResource(R.string.settings_memory_label_hint)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SpaidyCyan,
                        unfocusedBorderColor = SpaidyBorder,
                        focusedTextColor = SpaidyWhite,
                        unfocusedTextColor = SpaidyWhite,
                        focusedLabelColor = SpaidyCyanSoft,
                        unfocusedLabelColor = SpaidySlate,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memory_label_input"),
                )

                OutlinedTextField(
                    value = draftValue,
                    onValueChange = { draftValue = it },
                    label = { Text(stringResource(R.string.settings_memory_value_hint)) },
                    singleLine = false,
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SpaidyCyan,
                        unfocusedBorderColor = SpaidyBorder,
                        focusedTextColor = SpaidyWhite,
                        unfocusedTextColor = SpaidyWhite,
                        focusedLabelColor = SpaidyCyanSoft,
                        unfocusedLabelColor = SpaidySlate,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memory_value_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = {
                            if (draftLabel.isNotBlank() && draftValue.isNotBlank()) {
                                onSaveApprovedMemory(draftLabel.trim(), draftValue.trim())
                                draftLabel = ""
                                draftValue = ""
                            }
                        },
                        enabled = draftLabel.isNotBlank() && draftValue.isNotBlank(),
                        border = BorderStroke(1.dp, SpaidyCyanHairline),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SpaidyCyanSoft),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("save_memory_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.settings_memory_save_button),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }

                if (!hasProjectMemory) {
                    TextButton(
                        onClick = { onSaveApprovedMemory(quickLabel, quickValue) },
                        colors = ButtonDefaults.textButtonColors(contentColor = SpaidyCyanSoft),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("quick_approve_project_memory_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Memory,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.settings_memory_quick_project),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
        }

        // Saved approved memories list
        if (brainState.approvedMemories.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_memory_empty),
                style = MaterialTheme.typography.bodySmall,
                color = SpaidySlate,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                brainState.approvedMemories.forEach { memory ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SpaidyGraphite.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, SpaidyBorder),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = memory.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SpaidyCyanSoft,
                                )
                                Text(
                                    text = memory.value,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SpaidyWhite,
                                )
                            }
                            IconButton(
                                onClick = { onDeleteApprovedMemory(memory.id) },
                                modifier = Modifier.testTag("delete_memory_${memory.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_delete_memory),
                                    tint = SpaidyRedBright,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Clear controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onClearHistory,
                enabled = brainState.history.isNotEmpty(),
                border = BorderStroke(1.dp, SpaidyRedHairline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SpaidyRedBright),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("clear_history_button"),
            ) {
                Text(
                    text = stringResource(R.string.settings_clear_history_button),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            OutlinedButton(
                onClick = onClearAllMemories,
                enabled = brainState.approvedMemories.isNotEmpty(),
                border = BorderStroke(1.dp, SpaidyRedHairline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SpaidyRedBright),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("clear_memories_button"),
            ) {
                Text(
                    text = stringResource(R.string.settings_clear_memories_button),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }

        // Model & Quota disclosure
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = SpaidyCyanDeep.copy(alpha = 0.25f),
            border = BorderStroke(1.dp, SpaidyCyanHairline),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_model_section).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = SpaidyCyanSoft,
                )
                Text(
                    text = stringResource(R.string.settings_model_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = SpaidySilver,
                )
            }
        }
    }
}

@Composable
private fun MemoryToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SpaidyCharcoal,
        border = BorderStroke(1.dp, SpaidyHairline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = SpaidyWhite,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SpaidySlate,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = SpaidyWhite,
                    checkedTrackColor = SpaidyCyan,
                    uncheckedThumbColor = SpaidySlate,
                    uncheckedTrackColor = SpaidyGraphite,
                ),
                modifier = Modifier.testTag(testTag),
            )
        }
    }
}
