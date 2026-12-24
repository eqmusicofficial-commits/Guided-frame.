package com.example.ui.components

import androidx.camera.core.CameraSelector
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SouthEast
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WbIncandescent
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.camera.VideoCaptureHelper
import com.example.model.CaptureMode
import com.example.model.CapturedPhoto
import com.example.model.FlashOption
import com.example.model.FramingMode
import com.example.model.GuidanceCue
import com.example.model.GuidanceStatus
import com.example.model.GuidedCameraUiState
import com.example.model.LightingGuidance
import com.example.model.LightingStatus
import com.example.model.MediaType
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldLock
import com.example.ui.theme.HighContrastBlack
import com.example.ui.theme.HighContrastCyan
import com.example.ui.theme.HighContrastGreen
import com.example.ui.theme.HighContrastYellow
import com.example.ui.theme.IceCyan
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianSurface
import com.example.viewmodel.GuidedCameraViewModel

@Composable
fun GuidedTopBarAndCueBanner(
    uiState: GuidedCameraUiState,
    onCycleFlashOrTorch: () -> Unit,
    onToggleVoice: () -> Unit,
    onToggleNightMode: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenSettings: () -> Unit,
    onRepeatCue: () -> Unit,
    onRepeatLightingTip: () -> Unit,
    onResumeAutoCapture: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val highContrast = uiState.settings.highContrastOverlay
    val buttonBg = if (highContrast) HighContrastBlack else ObsidianBlack.copy(alpha = 0.62f)
    val buttonBorder = if (highContrast) HighContrastYellow else Color.White.copy(alpha = 0.16f)
    val isVideoMode = uiState.captureMode == CaptureMode.VIDEO

    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Top Floating Utility Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Flash (Photo) or Torch (Video) toggle
                val flashEnabled = !isVideoMode || uiState.hasFlashUnit
                val flashIcon = if (isVideoMode) {
                    if (uiState.torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff
                } else {
                    when (uiState.flashOption) {
                        FlashOption.OFF -> Icons.Rounded.FlashOff
                        FlashOption.AUTO -> Icons.Rounded.FlashAuto
                        FlashOption.ON -> Icons.Rounded.FlashOn
                    }
                }
                val flashActive = if (isVideoMode) {
                    uiState.torchEnabled
                } else {
                    uiState.flashOption != FlashOption.OFF
                }
                TopHudIconButton(
                    icon = flashIcon,
                    contentDescription = stringResource(
                        if (isVideoMode) R.string.cd_torch_toggle else R.string.cd_flash_mode
                    ),
                    containerColor = buttonBg,
                    borderColor = if (flashActive) MaterialTheme.colorScheme.primary else buttonBorder,
                    iconTint = if (flashActive) MaterialTheme.colorScheme.primary else Color.White,
                    enabled = flashEnabled,
                    onClick = onCycleFlashOrTorch,
                    tag = "flash_button",
                )

                // Voice toggle
                val voiceEnabled = uiState.settings.voiceGuidanceEnabled
                TopHudIconButton(
                    icon = if (voiceEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                    contentDescription = stringResource(R.string.cd_voice_toggle),
                    containerColor = buttonBg,
                    borderColor = if (voiceEnabled) MaterialTheme.colorScheme.primary else buttonBorder,
                    iconTint = if (voiceEnabled) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f),
                    onClick = onToggleVoice,
                    tag = "voice_toggle_button",
                )
            }

            // Center Status Pill: Live Recording Timer OR Lens + Low Light Badge
            if (uiState.isRecording) {
                RecordingTimerPill(
                    durationMs = uiState.recordingDurationMs,
                    isPaused = uiState.isRecordingPaused,
                    highContrast = highContrast,
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = buttonBg,
                        border = BorderStroke(1.dp, buttonBorder),
                    ) {
                        val lensLabel = if (uiState.lensFacing == CameraSelector.LENS_FACING_FRONT) {
                            stringResource(R.string.label_front_camera)
                        } else {
                            stringResource(R.string.label_rear_camera)
                        }
                        Text(
                            text = lensLabel.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }

                    if (uiState.evaluation.isLowLight && !uiState.settings.lightingGuidanceEnabled) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (highContrast) HighContrastYellow else AmberGold.copy(alpha = 0.24f),
                            border = BorderStroke(1.dp, if (highContrast) HighContrastBlack else AmberGold),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WbIncandescent,
                                    contentDescription = null,
                                    tint = if (highContrast) HighContrastBlack else AmberGold,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.cue_low_light_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (highContrast) HighContrastBlack else AmberGold,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TopHudIconButton(
                    icon = Icons.AutoMirrored.Rounded.HelpOutline,
                    contentDescription = stringResource(R.string.cd_open_guide),
                    containerColor = buttonBg,
                    borderColor = buttonBorder,
                    iconTint = Color.White,
                    onClick = onOpenGuide,
                    tag = "guide_button",
                )

                TopHudIconButton(
                    icon = Icons.Rounded.Tune,
                    contentDescription = stringResource(R.string.cd_open_settings),
                    containerColor = buttonBg,
                    borderColor = buttonBorder,
                    iconTint = Color.White,
                    onClick = onOpenSettings,
                    tag = "settings_button",
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Live Spoken Guidance Pill Banner (Tap to repeat cue aloud!)
        LiveGuidanceBanner(
            uiState = uiState,
            onRepeatCue = onRepeatCue,
            onResumeAutoCapture = onResumeAutoCapture,
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Side-by-side Lighting Guidance Status Pill + Night Mode Toggle Switch
        // (active across Photo, Video, and Night Mode, including while recording)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (uiState.settings.lightingGuidanceEnabled) {
                LightingStatusPill(
                    lightingGuidance = uiState.lightingGuidance,
                    nightModeEnabled = uiState.settings.nightModeEnabled,
                    highContrast = highContrast,
                    onClick = onRepeatLightingTip,
                )
            }

            NightModeTogglePill(
                enabled = uiState.settings.nightModeEnabled,
                suggestTurnOn = uiState.evaluation.isLowLight || uiState.lightingGuidance.shouldSuggestNightModeOn,
                suggestTurnOff = uiState.lightingGuidance.shouldSuggestNightModeOff,
                highContrast = highContrast,
                onToggle = onToggleNightMode,
            )
        }

        // Actionable Lighting Tip Chip (shown when lighting needs adjustment across Photo, Video, or Night Mode)
        val showLightingTip = uiState.settings.lightingGuidanceEnabled &&
            uiState.lightingGuidance.status != LightingStatus.GOOD &&
            uiState.lightingGuidance.tipMessage.isNotBlank()
        AnimatedVisibility(
            visible = showLightingTip,
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically(),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(modifier = Modifier.height(6.dp))
                LightingTipBanner(
                    lightingGuidance = uiState.lightingGuidance,
                    highContrast = highContrast,
                    onClick = onRepeatLightingTip,
                )
            }
        }

        // Non-intrusive GitHub Update Available Banner (hidden while recording)
        val bannerRelease = if (!uiState.isRecording) uiState.availableReleaseForBanner else null
        AnimatedVisibility(
            visible = bannerRelease != null,
            enter = fadeIn(tween(200)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically(),
        ) {
            if (bannerRelease != null) {
                val updateCd = stringResource(R.string.cd_update_available, bannerRelease.tagName)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (highContrast) HighContrastYellow else Color(0xE60B2A3E),
                        border = BorderStroke(
                            width = if (highContrast) 2.dp else 1.2.dp,
                            color = if (highContrast) HighContrastBlack else MaterialTheme.colorScheme.secondary,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(
                                role = Role.Button,
                                onClick = onOpenUpdateDialog,
                            )
                            .semantics { contentDescription = updateCd }
                            .testTag("update_available_banner"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                tint = if (highContrast) HighContrastBlack else MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(
                                    R.string.updates_banner_available,
                                    bannerRelease.tagName,
                                ),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (highContrast) HighContrastBlack else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LightingStatusPill(
    lightingGuidance: LightingGuidance,
    nightModeEnabled: Boolean,
    highContrast: Boolean,
    onClick: () -> Unit,
) {
    val badgeLabel = lightingGuidance.badgeLabel.ifBlank {
        stringResource(if (nightModeEnabled) R.string.lighting_badge_night_good else R.string.lighting_badge_good)
    }
    val statusIcon = lightingStatusIcon(lightingGuidance.status)
    val accentColor = lightingStatusColor(
        status = lightingGuidance.status,
        nightModeEnabled = nightModeEnabled,
        highContrast = highContrast,
    )
    val borderColor by animateColorAsState(
        targetValue = if (highContrast) accentColor else accentColor.copy(alpha = 0.82f),
        animationSpec = tween(200),
        label = "lighting_pill_border",
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            highContrast -> HighContrastBlack
            lightingGuidance.status == LightingStatus.GOOD -> ObsidianBlack.copy(alpha = 0.64f)
            lightingGuidance.status == LightingStatus.TOO_DARK ||
                lightingGuidance.status == LightingStatus.OVEREXPOSED -> Color(0xD9240C10)
            else -> Color(0xD9241B08)
        },
        animationSpec = tween(200),
        label = "lighting_pill_bg",
    )
    val pillCd = stringResource(R.string.cd_lighting_pill, badgeLabel)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bgColor,
        border = BorderStroke(if (highContrast || lightingGuidance.status != LightingStatus.GOOD) 1.6.dp else 1.dp, borderColor),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = pillCd
            }
            .testTag("lighting_guidance_pill"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = statusIcon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = badgeLabel,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (lightingGuidance.status != LightingStatus.GOOD) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (lightingGuidance.status != LightingStatus.GOOD || highContrast) accentColor else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LightingTipBanner(
    lightingGuidance: LightingGuidance,
    highContrast: Boolean,
    onClick: () -> Unit,
) {
    val accentColor = lightingStatusColor(
        status = lightingGuidance.status,
        nightModeEnabled = lightingGuidance.shouldSuggestNightModeOff,
        highContrast = highContrast,
    )
    val statusIcon = lightingStatusIcon(lightingGuidance.status)
    val tipCd = stringResource(R.string.cd_lighting_pill, lightingGuidance.tipMessage)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (highContrast) HighContrastBlack else Color(0xD90E1420),
        border = BorderStroke(if (highContrast) 2.dp else 1.2.dp, accentColor),
        modifier = Modifier
            .widthIn(max = 560.dp)
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = tipCd
                liveRegion = LiveRegionMode.Polite
            }
            .testTag("lighting_tip_banner"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = statusIcon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = lightingGuidance.tipMessage,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun lightingStatusIcon(status: LightingStatus): ImageVector = when (status) {
    LightingStatus.GOOD -> Icons.Rounded.WbSunny
    LightingStatus.DIM -> Icons.Rounded.WbTwilight
    LightingStatus.TOO_DARK -> Icons.Rounded.BrightnessLow
    LightingStatus.BACKLIT -> Icons.Rounded.Flare
    LightingStatus.HARSH_SIDE_LIGHT_LEFT,
    LightingStatus.HARSH_SIDE_LIGHT_RIGHT -> Icons.Rounded.Contrast
    LightingStatus.OVEREXPOSED -> Icons.Rounded.BrightnessHigh
}

private fun lightingStatusColor(
    status: LightingStatus,
    nightModeEnabled: Boolean,
    highContrast: Boolean,
): Color = when (status) {
    LightingStatus.GOOD -> when {
        nightModeEnabled && highContrast -> HighContrastCyan
        nightModeEnabled -> IceCyan
        highContrast -> HighContrastGreen
        else -> EmeraldLock
    }
    LightingStatus.DIM,
    LightingStatus.BACKLIT,
    LightingStatus.HARSH_SIDE_LIGHT_LEFT,
    LightingStatus.HARSH_SIDE_LIGHT_RIGHT -> if (highContrast) HighContrastYellow else AmberGold
    LightingStatus.TOO_DARK,
    LightingStatus.OVEREXPOSED -> if (highContrast) HighContrastYellow else AlertCoral
}

@Composable
private fun NightModeTogglePill(
    enabled: Boolean,
    suggestTurnOn: Boolean,
    suggestTurnOff: Boolean,
    highContrast: Boolean,
    onToggle: () -> Unit,
) {
    val activeAccent = if (highContrast) HighContrastCyan else IceCyan
    val borderColor by animateColorAsState(
        targetValue = when {
            enabled && suggestTurnOff -> if (highContrast) HighContrastYellow else AlertCoral
            enabled -> activeAccent
            suggestTurnOn -> if (highContrast) HighContrastYellow else AmberGold
            highContrast -> HighContrastYellow
            else -> Color.White.copy(alpha = 0.22f)
        },
        animationSpec = tween(200),
        label = "night_pill_border",
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            highContrast -> HighContrastBlack
            enabled && suggestTurnOff -> Color(0xD9281014)
            enabled -> Color(0xD90A2538)
            else -> ObsidianBlack.copy(alpha = 0.64f)
        },
        animationSpec = tween(200),
        label = "night_pill_bg",
    )
    val toggleCd = stringResource(R.string.cd_night_mode_toggle)

    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(50),
        color = bgColor,
        border = BorderStroke(if (highContrast || enabled || suggestTurnOn) 1.8.dp else 1.dp, borderColor),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = toggleCd
                toggleableState = if (enabled) ToggleableState.On else ToggleableState.Off
            }
            .testTag("night_mode_toggle_switch"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Bedtime,
                contentDescription = null,
                tint = when {
                    enabled && suggestTurnOff -> if (highContrast) HighContrastYellow else AlertCoral
                    enabled -> activeAccent
                    suggestTurnOn -> if (highContrast) HighContrastYellow else AmberGold
                    else -> Color.White.copy(alpha = 0.85f)
                },
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.label_night_mode),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (enabled) FontWeight.Bold else FontWeight.Medium,
                ),
                color = when {
                    enabled && suggestTurnOff -> if (highContrast) HighContrastYellow else AlertCoral
                    enabled -> activeAccent
                    else -> Color.White
                },
            )
            Switch(
                checked = enabled,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ObsidianBlack,
                    checkedTrackColor = activeAccent,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = Color.White.copy(alpha = 0.22f),
                    uncheckedBorderColor = Color.White.copy(alpha = 0.45f),
                ),
            )
        }
    }
}

@Composable
private fun RecordingTimerPill(
    durationMs: Long,
    isPaused: Boolean,
    highContrast: Boolean,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "rec_dot")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "rec_dot_alpha",
    )

    val badgeColor = if (isPaused) {
        if (highContrast) HighContrastYellow else AmberGold
    } else {
        AlertCoral
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = if (highContrast) HighContrastBlack else Color(0xD91A090B),
        border = BorderStroke(if (highContrast) 2.dp else 1.5.dp, badgeColor),
        modifier = Modifier.testTag("recording_timer_pill"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .alpha(if (isPaused) 1f else dotAlpha)
                    .clip(CircleShape)
                    .background(badgeColor),
            )
            Text(
                text = if (isPaused) {
                    "${stringResource(R.string.label_paused_badge)} ${VideoCaptureHelper.formatDuration(durationMs)}"
                } else {
                    "${stringResource(R.string.label_rec_badge)} ${VideoCaptureHelper.formatDuration(durationMs)}"
                },
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = Color.White,
            )
        }
    }
}

@Composable
private fun TopHudIconButton(
    icon: ImageVector,
    contentDescription: String,
    containerColor: Color,
    borderColor: Color,
    iconTint: Color,
    onClick: () -> Unit,
    tag: String,
    enabled: Boolean = true,
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.2.dp, if (enabled) borderColor else borderColor.copy(alpha = 0.35f)),
        modifier = Modifier.alpha(if (enabled) 1f else 0.45f),
    ) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            colors = IconButtonDefaults.iconButtonColors(
                contentColor = iconTint,
                disabledContentColor = iconTint.copy(alpha = 0.5f),
            ),
            modifier = Modifier.testTag(tag),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun LiveGuidanceBanner(
    uiState: GuidedCameraUiState,
    onRepeatCue: () -> Unit,
    onResumeAutoCapture: () -> Unit,
) {
    val highContrast = uiState.settings.highContrastOverlay
    val isLocked = uiState.evaluation.status == GuidanceStatus.CENTERED ||
        uiState.evaluation.status == GuidanceStatus.COUNTDOWN

    val borderColor by animateColorAsState(
        targetValue = when {
            uiState.isRecordingPaused -> if (highContrast) HighContrastYellow else AmberGold
            isLocked -> if (highContrast) HighContrastGreen else EmeraldLock
            uiState.evaluation.cue == GuidanceCue.STRAIGHTEN_PHONE -> AlertCoral
            uiState.evaluation.status == GuidanceStatus.ADJUSTING -> if (highContrast) HighContrastYellow else AmberGold
            else -> if (highContrast) HighContrastYellow else Color.White.copy(alpha = 0.28f)
        },
        animationSpec = tween(220),
        label = "banner_border",
    )

    val containerColor by animateColorAsState(
        targetValue = when {
            highContrast -> HighContrastBlack
            isLocked -> Color(0xD9072A15)
            else -> Color(0xCC0B101A)
        },
        animationSpec = tween(220),
        label = "banner_bg",
    )

    val cueIcon = when {
        uiState.isRecordingPaused -> Icons.Rounded.Pause
        uiState.isAutoCapturePaused -> Icons.Rounded.CheckCircle
        isLocked -> Icons.Rounded.CheckCircle
        else -> when (uiState.evaluation.cue) {
            GuidanceCue.MOVE_LEFT -> Icons.AutoMirrored.Rounded.ArrowBack
            GuidanceCue.MOVE_RIGHT -> Icons.AutoMirrored.Rounded.ArrowForward
            GuidanceCue.MOVE_UP -> Icons.Rounded.ArrowUpward
            GuidanceCue.MOVE_DOWN -> Icons.Rounded.ArrowDownward
            GuidanceCue.MOVE_UP_LEFT -> Icons.Rounded.NorthWest
            GuidanceCue.MOVE_UP_RIGHT -> Icons.Rounded.NorthEast
            GuidanceCue.MOVE_DOWN_LEFT -> Icons.Rounded.SouthWest
            GuidanceCue.MOVE_DOWN_RIGHT -> Icons.Rounded.SouthEast
            GuidanceCue.MOVE_CLOSER -> Icons.Rounded.ZoomIn
            GuidanceCue.MOVE_BACK -> Icons.Rounded.ZoomOut
            GuidanceCue.STRAIGHTEN_PHONE -> Icons.Rounded.ScreenRotation
            GuidanceCue.CENTERED_HOLD, GuidanceCue.CENTERED_READY -> Icons.Rounded.CheckCircle
            GuidanceCue.SEARCHING_FACE, GuidanceCue.SEARCHING_SUBJECT -> Icons.Rounded.Search
        }
    }

    val repeatHint = stringResource(R.string.cd_repeat_cue)

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        border = BorderStroke(if (highContrast) 2.5.dp else 1.5.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .heightIn(min = 54.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(
                onClickLabel = repeatHint,
                onClick = if (uiState.isAutoCapturePaused) onResumeAutoCapture else onRepeatCue,
            )
            .semantics {
                liveRegion = LiveRegionMode.Polite
            }
            .testTag("guidance_cue_banner"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .background(borderColor.copy(alpha = 0.2f), CircleShape),
            ) {
                Icon(
                    imageVector = cueIcon,
                    contentDescription = null,
                    tint = borderColor,
                    modifier = Modifier.size(20.dp),
                )
            }

            Text(
                text = uiState.liveCueText,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            if (uiState.isAutoCapturePaused) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = stringResource(R.string.label_resume_auto),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GuidedBottomControlDock(
    uiState: GuidedCameraUiState,
    onSelectCaptureMode: (CaptureMode) -> Unit,
    onSelectMode: (FramingMode) -> Unit,
    onCaptureClick: () -> Unit,
    onPauseResumeRecording: () -> Unit,
    onFlipCamera: () -> Unit,
    onToggleAutoCapture: () -> Unit,
    onToggleMic: () -> Unit,
    onZoomSliderChange: (Float) -> Unit,
    onStepZoom: (Float) -> Unit,
    onResetZoom: () -> Unit,
    onOpenGallery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val highContrast = uiState.settings.highContrastOverlay
    val isLocked = uiState.evaluation.status == GuidanceStatus.CENTERED ||
        uiState.evaluation.status == GuidanceStatus.COUNTDOWN
    val isVideoMode = uiState.captureMode == CaptureMode.VIDEO
    val isMicActive = uiState.settings.recordAudioEnabled && uiState.hasAudioPermission

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Accessible Zoom Slider Bar — active in both Photo & Video (including while recording)
        ZoomSliderBar(
            zoomRatio = uiState.zoomRatio,
            minZoomRatio = uiState.minZoomRatio,
            maxZoomRatio = uiState.maxZoomRatio,
            isZoomSupported = uiState.isZoomSupported,
            isRecording = uiState.isRecording,
            highContrast = highContrast,
            onSliderChange = onZoomSliderChange,
            onStepZoom = onStepZoom,
            onResetZoom = onResetZoom,
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Framing Mode Selector Pill Row (Auto | Face | Subject) — active in Photo AND Video!
        ModeSelectorRow(
            selectedMode = uiState.framingMode,
            highContrast = highContrast,
            onSelectMode = onSelectMode,
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Main Shutter / Record + Utility Dock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left Slot (114.dp): Pause/Resume while recording, or Gallery + Auto-Capture when idle
            Row(
                modifier = Modifier.width(114.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (uiState.isRecording) {
                    RecordingPauseButton(
                        isPaused = uiState.isRecordingPaused,
                        highContrast = highContrast,
                        onClick = onPauseResumeRecording,
                    )
                } else {
                    GalleryThumbnailButton(
                        latestPhoto = uiState.recentPhotos.firstOrNull(),
                        photoCount = uiState.recentPhotos.size,
                        highContrast = highContrast,
                        onClick = onOpenGallery,
                    )

                    AutoCapturePillButton(
                        enabled = uiState.settings.autoCaptureEnabled,
                        isVideoMode = isVideoMode,
                        highContrast = highContrast,
                        onClick = onToggleAutoCapture,
                    )
                }
            }

            // Center: Giant Accessible Shutter / Record / Stop Button
            AccessibleShutterButton(
                captureMode = uiState.captureMode,
                isLocked = isLocked,
                isCapturing = uiState.isCapturing,
                isRecording = uiState.isRecording,
                highContrast = highContrast,
                onClick = onCaptureClick,
            )

            // Right Slot (114.dp): Mic Toggle (Video idle) + Flip Camera
            Row(
                modifier = Modifier.width(114.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!uiState.isRecording) {
                    if (isVideoMode) {
                        MicToggleButton(
                            enabled = isMicActive,
                            highContrast = highContrast,
                            onClick = onToggleMic,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (highContrast) HighContrastBlack else ObsidianSurface.copy(alpha = 0.85f),
                        border = BorderStroke(
                            width = if (highContrast) 2.dp else 1.2.dp,
                            color = if (highContrast) HighContrastYellow else Color.White.copy(alpha = 0.24f),
                        ),
                        modifier = Modifier.size(56.dp),
                    ) {
                        IconButton(
                            onClick = onFlipCamera,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("flip_camera_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cameraswitch,
                                contentDescription = stringResource(R.string.cd_flip_camera),
                                tint = Color.White,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }
            }
        }

        // Photo | Video Capture Mode Switcher (hidden smoothly while recording)
        AnimatedVisibility(
            visible = !uiState.isRecording,
            enter = fadeIn(tween(180)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically(),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(modifier = Modifier.height(12.dp))
                CaptureModeSwitcher(
                    selectedMode = uiState.captureMode,
                    highContrast = highContrast,
                    onSelectCaptureMode = onSelectCaptureMode,
                )
            }
        }
    }
}

@Composable
private fun ZoomSliderBar(
    zoomRatio: Float,
    minZoomRatio: Float,
    maxZoomRatio: Float,
    isZoomSupported: Boolean,
    isRecording: Boolean,
    highContrast: Boolean,
    onSliderChange: (Float) -> Unit,
    onStepZoom: (Float) -> Unit,
    onResetZoom: () -> Unit,
) {
    val sliderPosition = GuidedCameraViewModel.zoomRatioToSliderPosition(
        zoomRatio = zoomRatio,
        minZoom = minZoomRatio,
        maxZoom = maxZoomRatio,
    )
    val zoomText = GuidedCameraViewModel.formatZoomLabel(zoomRatio)
    val accentColor = when {
        highContrast -> HighContrastYellow
        isRecording -> AlertCoral
        else -> AmberGold
    }
    val sliderCd = stringResource(R.string.cd_zoom_slider)
    val zoomStateDesc = stringResource(R.string.label_zoom_level, zoomText)
    val resetCd = stringResource(R.string.cd_zoom_reset)

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = if (highContrast) HighContrastBlack else Color(0xBF0E1420),
        border = BorderStroke(
            width = if (highContrast) 2.dp else 1.dp,
            color = if (highContrast) HighContrastYellow else Color.White.copy(alpha = 0.16f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .alpha(if (isZoomSupported) 1f else 0.55f)
            .testTag("zoom_control_bar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { onStepZoom(-0.12f) },
                enabled = isZoomSupported && sliderPosition > 0.005f,
                modifier = Modifier.testTag("zoom_out_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ZoomOut,
                    contentDescription = stringResource(R.string.cd_zoom_out),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }

            Slider(
                value = sliderPosition,
                onValueChange = onSliderChange,
                enabled = isZoomSupported,
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = Color.White.copy(alpha = 0.24f),
                    disabledThumbColor = Color.White.copy(alpha = 0.5f),
                    disabledActiveTrackColor = Color.White.copy(alpha = 0.35f),
                    disabledInactiveTrackColor = Color.White.copy(alpha = 0.18f),
                ),
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        contentDescription = sliderCd
                        stateDescription = zoomStateDesc
                    }
                    .testTag("zoom_slider"),
            )

            IconButton(
                onClick = { onStepZoom(0.12f) },
                enabled = isZoomSupported && sliderPosition < 0.995f,
                modifier = Modifier.testTag("zoom_in_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ZoomIn,
                    contentDescription = stringResource(R.string.cd_zoom_in),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .padding(end = 6.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(
                        enabled = isZoomSupported,
                        role = Role.Button,
                        onClickLabel = resetCd,
                        onClick = onResetZoom,
                    )
                    .semantics { contentDescription = "$zoomStateDesc. $resetCd" }
                    .testTag("zoom_reset_button"),
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accentColor.copy(alpha = if (highContrast) 1f else 0.18f),
                    border = BorderStroke(1.dp, accentColor),
                ) {
                    Text(
                        text = zoomText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (highContrast) HighContrastBlack else accentColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CaptureModeSwitcher(
    selectedMode: CaptureMode,
    highContrast: Boolean,
    onSelectCaptureMode: (CaptureMode) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (highContrast) HighContrastBlack else Color(0xBF0E1420),
        border = BorderStroke(
            width = if (highContrast) 2.dp else 1.dp,
            color = if (highContrast) HighContrastYellow else Color.White.copy(alpha = 0.16f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CaptureModeTab(
                label = stringResource(R.string.capture_mode_photo),
                icon = Icons.Rounded.PhotoCamera,
                selected = selectedMode == CaptureMode.PHOTO,
                accentColor = if (highContrast) HighContrastYellow else Color.White,
                selectedContentColor = ObsidianBlack,
                tag = "capture_mode_photo_tab",
                onClick = { onSelectCaptureMode(CaptureMode.PHOTO) },
            )
            CaptureModeTab(
                label = stringResource(R.string.capture_mode_video),
                icon = Icons.Rounded.Videocam,
                selected = selectedMode == CaptureMode.VIDEO,
                accentColor = if (highContrast) HighContrastYellow else AlertCoral,
                selectedContentColor = if (highContrast) HighContrastBlack else Color.White,
                tag = "capture_mode_video_tab",
                onClick = { onSelectCaptureMode(CaptureMode.VIDEO) },
            )
        }
    }
}

@Composable
private fun CaptureModeTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentColor: Color,
    selectedContentColor: Color,
    tag: String,
    onClick: () -> Unit,
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) accentColor else Color.Transparent,
        animationSpec = tween(180),
        label = "capture_tab_bg",
    )
    val contentColor = if (selected) selectedContentColor else Color.White.copy(alpha = 0.84f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .clickable(
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp)
            .testTag(tag),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = contentColor,
            )
        }
    }
}

@Composable
private fun ModeSelectorRow(
    selectedMode: FramingMode,
    highContrast: Boolean,
    onSelectMode: (FramingMode) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (highContrast) HighContrastBlack else Color(0xBF0E1420),
        border = BorderStroke(
            width = if (highContrast) 2.dp else 1.dp,
            color = if (highContrast) HighContrastYellow else Color.White.copy(alpha = 0.16f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ModeChip(
                label = stringResource(R.string.mode_auto),
                icon = Icons.Rounded.AutoAwesome,
                selected = selectedMode == FramingMode.AUTO,
                highContrast = highContrast,
                tag = "mode_auto_chip",
                onClick = { onSelectMode(FramingMode.AUTO) },
            )
            ModeChip(
                label = stringResource(R.string.mode_face),
                icon = Icons.Rounded.Face,
                selected = selectedMode == FramingMode.FACE,
                highContrast = highContrast,
                tag = "mode_face_chip",
                onClick = { onSelectMode(FramingMode.FACE) },
            )
            ModeChip(
                label = stringResource(R.string.mode_subject),
                icon = Icons.Rounded.CenterFocusStrong,
                selected = selectedMode == FramingMode.SUBJECT,
                highContrast = highContrast,
                tag = "mode_subject_chip",
                onClick = { onSelectMode(FramingMode.SUBJECT) },
            )
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    highContrast: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val bgColor by animateColorAsState(
        targetValue = when {
            selected && highContrast -> HighContrastYellow
            selected -> AmberGold
            else -> Color.Transparent
        },
        animationSpec = tween(180),
        label = "mode_chip_bg",
    )
    val contentColor = if (selected) ObsidianBlack else Color.White.copy(alpha = 0.88f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .clickable(
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp)
            .testTag(tag),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = contentColor,
            )
        }
    }
}

@Composable
private fun AccessibleShutterButton(
    captureMode: CaptureMode,
    isLocked: Boolean,
    isCapturing: Boolean,
    isRecording: Boolean,
    highContrast: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed || isCapturing) 0.90f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "shutter_scale",
    )

    val isVideo = captureMode == CaptureMode.VIDEO
    val ringColor by animateColorAsState(
        targetValue = when {
            isRecording -> AlertCoral
            isLocked -> if (highContrast) HighContrastGreen else EmeraldLock
            highContrast -> HighContrastYellow
            else -> AmberGold
        },
        animationSpec = tween(220),
        label = "shutter_ring",
    )

    val innerColor by animateColorAsState(
        targetValue = when {
            isRecording -> AlertCoral
            isVideo -> AlertCoral
            isLocked -> ringColor
            else -> Color.White
        },
        animationSpec = tween(220),
        label = "shutter_inner_color",
    )

    val innerSize by animateDpAsState(
        targetValue = if (isRecording) 32.dp else 64.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "shutter_inner_size",
    )
    val innerCorner by animateDpAsState(
        targetValue = if (isRecording) 9.dp else 32.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "shutter_inner_corner",
    )

    val shutterCd = stringResource(
        when {
            isRecording -> R.string.cd_record_stop
            isVideo -> R.string.cd_record_start
            else -> R.string.cd_shutter_button
        }
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(82.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .border(width = 4.dp, color = ringColor, shape = CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = Color.White),
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = shutterCd }
            .testTag("shutter_button"),
    ) {
        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(RoundedCornerShape(innerCorner))
                .background(innerColor)
        )
    }
}

@Composable
private fun RecordingPauseButton(
    isPaused: Boolean,
    highContrast: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = if (isPaused) {
        if (highContrast) HighContrastGreen else EmeraldLock
    } else {
        if (highContrast) HighContrastYellow else Color.White.copy(alpha = 0.35f)
    }

    Surface(
        shape = CircleShape,
        color = if (highContrast) HighContrastBlack else ObsidianSurface.copy(alpha = 0.88f),
        border = BorderStroke(if (highContrast) 2.dp else 1.5.dp, borderColor),
        modifier = Modifier.size(56.dp),
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .fillMaxSize()
                .testTag("pause_resume_video_button"),
        ) {
            Icon(
                imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                contentDescription = stringResource(
                    if (isPaused) R.string.cd_record_resume else R.string.cd_record_pause
                ),
                tint = if (isPaused) borderColor else Color.White,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
private fun MicToggleButton(
    enabled: Boolean,
    highContrast: Boolean,
    onClick: () -> Unit,
) {
    val activeColor = if (highContrast) HighContrastYellow else AmberGold
    val bgColor = when {
        enabled && highContrast -> HighContrastBlack
        enabled -> ObsidianSurface.copy(alpha = 0.85f)
        highContrast -> HighContrastBlack
        else -> AlertCoral.copy(alpha = 0.25f)
    }
    val borderColor = when {
        enabled -> if (highContrast) HighContrastYellow else Color.White.copy(alpha = 0.24f)
        else -> AlertCoral
    }
    val tint = if (enabled) activeColor else AlertCoral

    Surface(
        shape = CircleShape,
        color = bgColor,
        border = BorderStroke(if (highContrast) 2.dp else 1.2.dp, borderColor),
        modifier = Modifier.size(48.dp),
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .fillMaxSize()
                .testTag("mic_toggle_button"),
        ) {
            Icon(
                imageVector = if (enabled) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                contentDescription = stringResource(R.string.cd_mic_toggle),
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun GalleryThumbnailButton(
    latestPhoto: CapturedPhoto?,
    photoCount: Int,
    highContrast: Boolean,
    onClick: () -> Unit,
) {
    val galleryCd = stringResource(R.string.cd_open_gallery)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(if (highContrast) HighContrastBlack else ObsidianSurface.copy(alpha = 0.85f))
            .border(
                width = if (highContrast) 2.dp else 1.5.dp,
                color = if (highContrast) HighContrastYellow else Color.White.copy(alpha = 0.28f),
                shape = CircleShape,
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = galleryCd }
            .testTag("gallery_thumbnail_button"),
    ) {
        if (latestPhoto != null) {
            CaptureThumbnailImage(
                capture = latestPhoto,
                modifier = Modifier.fillMaxSize(),
            )
            if (latestPhoto.mediaType == MediaType.VIDEO) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(22.dp)
                        .background(Color.Black.copy(alpha = 0.65f), CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            if (photoCount > 1) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(vertical = 1.dp),
                ) {
                    Text(
                        text = photoCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
        } else {
            Icon(
                imageVector = Icons.Rounded.PhotoLibrary,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun AutoCapturePillButton(
    enabled: Boolean,
    isVideoMode: Boolean,
    highContrast: Boolean,
    onClick: () -> Unit,
) {
    val activeAccent = if (highContrast) HighContrastGreen else EmeraldLock
    val bgColor = when {
        enabled && highContrast -> HighContrastGreen
        enabled -> EmeraldLock.copy(alpha = 0.24f)
        highContrast -> HighContrastBlack
        else -> ObsidianSurface.copy(alpha = 0.82f)
    }
    val borderColor = if (enabled) activeAccent else Color.White.copy(alpha = 0.22f)
    val contentTint = when {
        enabled && highContrast -> HighContrastBlack
        enabled -> activeAccent
        else -> Color.White.copy(alpha = 0.76f)
    }

    Surface(
        shape = CircleShape,
        color = bgColor,
        border = BorderStroke(if (highContrast) 2.dp else 1.2.dp, borderColor),
        modifier = Modifier.size(48.dp),
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .fillMaxSize()
                .testTag("auto_capture_toggle_button"),
        ) {
            Icon(
                imageVector = if (enabled) Icons.Rounded.Timer else Icons.Rounded.TimerOff,
                contentDescription = stringResource(
                    if (isVideoMode) R.string.cd_auto_record_toggle else R.string.cd_auto_capture_toggle
                ),
                tint = contentTint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
