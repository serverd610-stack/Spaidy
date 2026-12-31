package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.SpaidyBorder
import com.example.ui.theme.SpaidyCharcoal
import com.example.ui.theme.SpaidyCyan
import com.example.ui.theme.SpaidyCyanDeep
import com.example.ui.theme.SpaidyCyanHairline
import com.example.ui.theme.SpaidyCyanSoft
import com.example.ui.theme.SpaidyGraphite
import com.example.ui.theme.SpaidyHairline
import com.example.ui.theme.SpaidyRed
import com.example.ui.theme.SpaidyRedHairline
import com.example.ui.theme.SpaidySilver
import com.example.ui.theme.SpaidySlate
import com.example.ui.theme.SpaidyWhite
import com.example.voice.SpaidyLanguage
import com.example.voice.SpaidyVoiceSettings
import com.example.voice.SpaidyVoiceSnapshot
import java.util.Locale

/**
 * Modular voice output settings panel for English, Hindi, and Gujarati TTS,
 * speech rate, volume, honest installed-voice selection, and live test playback.
 */
@Composable
fun SpaidyVoiceSettingsSection(
    snapshot: SpaidyVoiceSnapshot,
    onUpdateSettings: (SpaidyVoiceSettings) -> Unit,
    onTestVoice: (String) -> Unit,
    onStopVoice: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = snapshot.settings
    val samplePhrase = stringResource(settings.language.sampleTextRes)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_voice_section).uppercase(Locale.ROOT),
            style = MaterialTheme.typography.labelSmall,
            color = SpaidyCyanSoft,
        )

        // Language picker (English / Hindi / Gujarati)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.settings_language_label),
                style = MaterialTheme.typography.bodyMedium,
                color = SpaidySilver,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SpaidyLanguage.entries.forEach { language ->
                    val selected = settings.language == language
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.RadioButton) {
                                onUpdateSettings(
                                    settings.copy(
                                        language = language,
                                        selectedVoiceId = null,
                                    ),
                                )
                            }
                            .testTag("lang_${language.name.lowercase(Locale.ROOT)}"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) SpaidyCyanDeep.copy(alpha = 0.7f) else SpaidyCharcoal,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) SpaidyCyan else SpaidyHairline,
                        ),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(language.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) SpaidyWhite else SpaidySlate,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Honest warning when chosen language pack is missing/unsupported on device
        if (snapshot.isTtsReady && !snapshot.isLanguageAvailable) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SpaidyRed.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, SpaidyRedHairline),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = SpaidyRed,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.settings_voice_lang_missing),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SpaidySilver,
                    )
                }
            }
        }

        // Male voice preference toggle with honest device-reporting disclaimer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_male_pref_label),
                    style = MaterialTheme.typography.bodyLarge,
                    color = SpaidyWhite,
                )
                Text(
                    text = stringResource(R.string.settings_male_pref_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = SpaidySlate,
                )
            }
            Switch(
                checked = settings.preferMaleVoice,
                onCheckedChange = { checked ->
                    onUpdateSettings(settings.copy(preferMaleVoice = checked, selectedVoiceId = null))
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = SpaidyWhite,
                    checkedTrackColor = SpaidyRed,
                    uncheckedThumbColor = SpaidySlate,
                    uncheckedTrackColor = SpaidyGraphite,
                ),
                modifier = Modifier.testTag("prefer_male_voice_switch"),
            )
        }

        // Installed voices reported by the device's TTS engine (up to 4 compact rows)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.settings_voice_list_label),
                style = MaterialTheme.typography.labelSmall,
                color = SpaidySlate,
            )
            if (snapshot.availableVoices.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_voice_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SpaidySlate,
                )
            } else {
                snapshot.availableVoices.take(4).forEach { option ->
                    val isSelected = option.id == snapshot.activeVoiceId
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.RadioButton) {
                                onUpdateSettings(settings.copy(selectedVoiceId = option.id))
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) SpaidyCharcoal else SpaidyGraphite.copy(alpha = 0.45f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) SpaidyCyanHairline else SpaidyHairline,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = option.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) SpaidyWhite else SpaidySilver,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(
                                    if (option.isLikelyMale) {
                                        R.string.settings_voice_male_tag
                                    } else {
                                        R.string.settings_voice_default_tag
                                    },
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (option.isLikelyMale) SpaidyCyanSoft else SpaidySlate,
                            )
                        }
                    }
                }
            }
        }

        // Speech rate slider
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.settings_speech_rate_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SpaidySilver,
                )
                Text(
                    text = String.format(Locale.US, "%.2fx", settings.speechRate),
                    style = MaterialTheme.typography.labelMedium,
                    color = SpaidyCyanSoft,
                )
            }
            Slider(
                value = settings.speechRate,
                onValueChange = { onUpdateSettings(settings.copy(speechRate = it)) },
                valueRange = SpaidyVoiceSettings.MIN_SPEECH_RATE..SpaidyVoiceSettings.MAX_SPEECH_RATE,
                colors = SliderDefaults.colors(
                    thumbColor = SpaidyCyan,
                    activeTrackColor = SpaidyCyan,
                    inactiveTrackColor = SpaidyGraphite,
                ),
                modifier = Modifier.testTag("speech_rate_slider"),
            )
        }

        // Volume slider
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.settings_volume_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SpaidySilver,
                )
                Text(
                    text = "${(settings.volume * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = SpaidyCyanSoft,
                )
            }
            Slider(
                value = settings.volume,
                onValueChange = { onUpdateSettings(settings.copy(volume = it)) },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = SpaidyRed,
                    activeTrackColor = SpaidyRed,
                    inactiveTrackColor = SpaidyGraphite,
                ),
                modifier = Modifier.testTag("volume_slider"),
            )
        }

        // Test & Stop Voice actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = { onTestVoice(samplePhrase) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("test_voice_button"),
                border = BorderStroke(1.dp, SpaidyCyanHairline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SpaidyCyanSoft),
            ) {
                Icon(
                    imageVector = Icons.Outlined.RecordVoiceOver,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Box(modifier = Modifier.padding(start = 6.dp)) {
                    Text(
                        text = stringResource(R.string.settings_test_voice),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
            }

            OutlinedButton(
                onClick = onStopVoice,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("stop_voice_sheet_button"),
                border = BorderStroke(1.dp, SpaidyRedHairline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SpaidyWhite),
            ) {
                Icon(
                    imageVector = Icons.Outlined.StopCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Box(modifier = Modifier.padding(start = 6.dp)) {
                    Text(
                        text = stringResource(R.string.settings_stop_voice),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
