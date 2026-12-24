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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.model.CountdownDuration
import com.example.model.GitHubRelease
import com.example.model.GuidedSettings
import com.example.model.SpeechRateOption
import com.example.model.UpdateCheckState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuidedSettingsSheet(
    settings: GuidedSettings,
    updateState: UpdateCheckState,
    onUpdateSettings: ((GuidedSettings) -> GuidedSettings) -> Unit,
    onSaveRepoAndCheck: (String) -> Unit,
    onOpenRelease: (GitHubRelease) -> Unit,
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

            // Video-specific voice & audio toggles
            if (settings.voiceGuidanceEnabled) {
                SettingToggleRow(
                    icon = Icons.Rounded.RecordVoiceOver,
                    title = stringResource(R.string.settings_video_voice),
                    subtitle = stringResource(R.string.settings_video_voice_desc),
                    checked = settings.videoVoiceDuringRecording,
                    tag = "setting_video_voice_switch",
                    onCheckedChange = { checked ->
                        onUpdateSettings { it.copy(videoVoiceDuringRecording = checked) }
                    },
                )
            }

            SettingToggleRow(
                icon = Icons.Rounded.Mic,
                title = stringResource(R.string.settings_video_audio),
                subtitle = stringResource(R.string.settings_video_audio_desc),
                checked = settings.recordAudioEnabled,
                tag = "setting_video_audio_switch",
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(recordAudioEnabled = checked) }
                },
            )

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
                icon = Icons.Rounded.Bedtime,
                title = stringResource(R.string.settings_night_mode),
                subtitle = stringResource(R.string.settings_night_mode_desc),
                checked = settings.nightModeEnabled,
                tag = "setting_night_mode_switch",
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(nightModeEnabled = checked) }
                },
            )

            SettingToggleRow(
                icon = Icons.Rounded.WbSunny,
                title = stringResource(R.string.settings_lighting_guidance),
                subtitle = stringResource(R.string.settings_lighting_guidance_desc),
                checked = settings.lightingGuidanceEnabled,
                tag = "setting_lighting_guidance_switch",
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(lightingGuidanceEnabled = checked) }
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // App Updates (GitHub Releases) Section
            GitHubUpdatesSettingsSection(
                settings = settings,
                updateState = updateState,
                onToggleAutoCheck = { checked ->
                    onUpdateSettings { it.copy(autoCheckUpdates = checked) }
                },
                onSaveRepoAndCheck = onSaveRepoAndCheck,
                onOpenRelease = onOpenRelease,
            )
        }
    }
}

@Composable
private fun GitHubUpdatesSettingsSection(
    settings: GuidedSettings,
    updateState: UpdateCheckState,
    onToggleAutoCheck: (Boolean) -> Unit,
    onSaveRepoAndCheck: (String) -> Unit,
    onOpenRelease: (GitHubRelease) -> Unit,
) {
    var repoInput by remember(settings.githubRepository) {
        mutableStateOf(settings.githubRepository)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.settings_updates_section),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.settings_current_version, "v${BuildConfig.VERSION_NAME}"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SettingToggleRow(
            icon = Icons.Rounded.SystemUpdate,
            title = stringResource(R.string.settings_auto_updates),
            subtitle = stringResource(R.string.settings_auto_updates_desc),
            checked = settings.autoCheckUpdates,
            tag = "setting_auto_updates_switch",
            onCheckedChange = onToggleAutoCheck,
        )

        OutlinedTextField(
            value = repoInput,
            onValueChange = { repoInput = it },
            label = { Text(stringResource(R.string.settings_github_repo_label)) },
            placeholder = { Text(stringResource(R.string.settings_github_repo_placeholder)) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("setting_github_repo_input"),
        )

        Button(
            onClick = { onSaveRepoAndCheck(repoInput) },
            enabled = updateState !is UpdateCheckState.Checking,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("check_updates_button"),
        ) {
            if (updateState is UpdateCheckState.Checking) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(stringResource(R.string.settings_checking_updates))
            } else {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.settings_check_updates))
            }
        }

        // Update Status Feedback Card
        when (updateState) {
            is UpdateCheckState.UpdateAvailable -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("update_status_available_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(
                                    R.string.updates_status_available,
                                    updateState.release.tagName,
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (updateState.release.releaseNotes.isNotBlank()) {
                            Text(
                                text = updateState.release.releaseNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Button(
                            onClick = { onOpenRelease(updateState.release) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("open_github_release_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.updates_open_github))
                        }
                    }
                }
            }
            is UpdateCheckState.UpToDate -> {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(
                                R.string.updates_status_up_to_date,
                                "v${updateState.currentVersion}",
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            is UpdateCheckState.Error -> {
                Text(
                    text = updateState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("update_status_error_text"),
                )
            }
            UpdateCheckState.NotConfigured -> {
                Text(
                    text = stringResource(R.string.updates_status_not_configured),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            UpdateCheckState.Idle, UpdateCheckState.Checking -> Unit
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
