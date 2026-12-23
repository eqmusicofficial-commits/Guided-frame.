package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CountdownDuration
import com.example.model.GuidedSettings
import com.example.model.SpeechRateOption

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuidedSettingsSheet(
    settings: GuidedSettings,
    onUpdateSettings: ((GuidedSettings) -> GuidedSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("settings_bottom_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.settings_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_sheet),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Auto-Capture Switch
            SettingToggleRow(
                icon = Icons.Rounded.Timer,
                title = stringResource(R.string.settings_auto_capture),
                subtitle = stringResource(R.string.settings_auto_capture_desc),
                checked = settings.autoCaptureEnabled,
                tag = "setting_auto_capture_switch",
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(autoCaptureEnabled = checked) }
                },
            )

            // Countdown Timer Segmented Control
            if (settings.autoCaptureEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_countdown),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val countdownOptions = listOf(
                        CountdownDuration.INSTANT to stringResource(R.string.settings_countdown_instant),
                        CountdownDuration.THREE_SECONDS to stringResource(R.string.settings_countdown_3s),
                        CountdownDuration.FIVE_SECONDS to stringResource(R.string.settings_countdown_5s),
                    )
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("setting_countdown_selector"),
                    ) {
                        countdownOptions.forEachIndexed { index, (option, label) ->
                            SegmentedButton(
                                selected = settings.countdownDuration == option,
                                onClick = {
                                    onUpdateSettings { it.copy(countdownDuration = option) }
                                },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = countdownOptions.size,
                                ),
                            ) {
                                Text(label, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Voice Guidance Switch
            SettingToggleRow(
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                title = stringResource(R.string.settings_voice),
                subtitle = stringResource(R.string.settings_voice_desc),
                checked = settings.voiceGuidanceEnabled,
                tag = "setting_voice_switch",
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(voiceGuidanceEnabled = checked) }
                },
            )

            // Voice Speech Rate
            if (settings.voiceGuidanceEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_speech_rate),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val rateOptions = listOf(
                        SpeechRateOption.SLOW to stringResource(R.string.settings_speed_slow),
                        SpeechRateOption.NORMAL to stringResource(R.string.settings_speed_normal),
                        SpeechRateOption.FAST to stringResource(R.string.settings_speed_fast),
                    )
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("setting_speech_rate_selector"),
                    ) {
                        rateOptions.forEachIndexed { index, (option, label) ->
                            SegmentedButton(
                                selected = settings.speechRate == option,
                                onClick = {
                                    onUpdateSettings { it.copy(speechRate = option) }
                                },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = rateOptions.size,
                                ),
                            ) {
                                Text(label, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            // Haptics & Audio Tones
            SettingToggleRow(
                icon = Icons.Rounded.Vibration,
                title = stringResource(R.string.settings_haptics),
                subtitle = stringResource(R.string.settings_haptics_desc),
                checked = settings.hapticsEnabled,
                tag = "setting_haptics_switch",
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(hapticsEnabled = checked) }
                },
            )

            SettingToggleRow(
                icon = Icons.Rounded.GraphicEq,
                title = stringResource(R.string.settings_tones),
                subtitle = stringResource(R.string.settings_tones_desc),
                checked = settings.audioTonesEnabled,
                tag = "setting_tones_switch",
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(audioTonesEnabled = checked) }
                },
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Visual & Framing Preferences
            SettingToggleRow(
                icon = Icons.Rounded.Contrast,
                title = stringResource(R.string.settings_high_contrast),
                subtitle = stringResource(R.string.settings_high_contrast_desc),
                checked = settings.highContrastOverlay,
                tag = "setting_high_contrast_switch",
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(highContrastOverlay = checked) }
                },
            )

            SettingToggleRow(
                icon = Icons.Rounded.ScreenRotation,
                title = stringResource(R.string.settings_horizon),
                subtitle = stringResource(R.string.settings_horizon_desc),
                checked = settings.horizonLevelCheck,
                tag = "setting_horizon_switch",
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(horizonLevelCheck = checked) }
                },
            )

            SettingToggleRow(
                icon = Icons.Rounded.Flip,
                title = stringResource(R.string.settings_mirror_front),
                subtitle = stringResource(R.string.settings_mirror_front_desc),
                checked = settings.mirrorFrontCaptures,
                tag = "setting_mirror_front_switch",
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(mirrorFrontCaptures = checked) }
                },
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = 1.dp,
            color = if (checked) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            }
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
    }
}
