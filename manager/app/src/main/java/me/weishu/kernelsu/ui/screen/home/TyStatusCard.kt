package me.weishu.kernelsu.ui.screen.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.weishu.kernelsu.R
import me.weishu.kernelsu.ui.component.LocalBgmAudioController

// TycoOn SU Moonlit Obsidian palette
object TyColors {
    val GlassSurface = Color(0xB80A0A14)
    val GlassSurfaceStrong = Color(0xCC0D0D1A)
    val GlassBorder = Color(0x42B8C4F0)
    val GlassBorderActive = Color(0x888FA6FF)
    val AccentSilver = Color(0xFFD8DFFA)
    val AccentGlow = Color(0xFF9FB4FF)
    val AccentGreen = Color(0xFF53FC18)
    val AccentRose = Color(0xFFFF8EC7)
    val AccentAmber = Color(0xFFFFB74D)
    val AccentRed = Color(0xFFFF5F6D)
    val TextPrimary = Color(0xFFF3F5FF)
    val TextSecondary = Color(0xB8C7CEE8)
    val TextMuted = Color(0x80A0A8C6)
    val Divider = Color(0x22C8D0F0)
}

@Composable
fun BgmMuteButton(modifier: Modifier = Modifier) {
    val controller = LocalBgmAudioController.current
    Surface(
        modifier = modifier
            .padding(end = 4.dp)
            .size(38.dp),
        shape = CircleShape,
        color = Color(0x8810101E),
        border = BorderStroke(1.dp, TyColors.GlassBorder),
    ) {
        IconButton(onClick = controller.onToggleMute) {
            Icon(
                imageVector = if (controller.isMuted) {
                    Icons.AutoMirrored.Rounded.VolumeOff
                } else {
                    Icons.AutoMirrored.Rounded.VolumeUp
                },
                contentDescription = stringResource(
                    if (controller.isMuted) R.string.bgm_unmute else R.string.bgm_mute
                ),
                tint = if (controller.isMuted) TyColors.TextSecondary else TyColors.AccentSilver,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
fun TyStatusCard(
    state: HomeUiState,
    actions: HomeActions,
    modifier: Modifier = Modifier,
) {
    val ksuActive = state.ksuVersion != null
    val notInstalled = !ksuActive && state.kernelVersion.isGKI()

    val statusDotColor = when {
        ksuActive -> TyColors.AccentGreen
        notInstalled -> TyColors.AccentAmber
        else -> TyColors.AccentRed
    }
    val statusTitle = when {
        ksuActive -> stringResource(R.string.home_working)
        notInstalled -> stringResource(R.string.home_not_installed)
        else -> stringResource(R.string.home_unsupported)
    }
    val statusSummary = when {
        ksuActive -> stringResource(R.string.home_working_version, "${state.ksuVersion}-${state.kernelUAPIVersion}")
        notInstalled -> stringResource(R.string.home_click_to_install)
        else -> stringResource(R.string.home_unsupported_reason)
    }
    val workingMode = if (ksuActive) {
        when (state.lkmMode) {
            null -> null
            true -> "LKM"
            else -> "GKI"
        }
    } else null

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(enabled = !state.isLateLoadMode) {
                actions.onInstallClick()
            },
        shape = RoundedCornerShape(24.dp),
        color = TyColors.GlassSurfaceStrong,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    if (ksuActive) TyColors.AccentGlow.copy(alpha = 0.72f) else TyColors.GlassBorder,
                    TyColors.AccentRose.copy(alpha = 0.35f),
                    TyColors.GlassBorder,
                )
            )
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Full uncropped ty.png banner artwork (640x640 square)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ty_working_banner),
                    contentDescription = statusTitle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    contentScale = ContentScale.Fit,
                )
                // Soft bottom feather joining artwork seamlessly into the glass footer
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0xD80A0A14))
                            )
                        )
                )
            }

            // Glass footer strip with status text & badges
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xD80A0A14))
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(statusDotColor)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = statusTitle,
                            color = TyColors.TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (workingMode != null) {
                        TyBadge(
                            text = workingMode,
                            bg = TyColors.AccentGlow.copy(alpha = 0.2f),
                            fg = TyColors.AccentSilver,
                            border = TyColors.AccentGlow.copy(alpha = 0.55f),
                        )
                    }
                }

                Text(
                    text = statusSummary,
                    color = TyColors.TextSecondary,
                    fontSize = 13.sp,
                )

                // Badges / Action row
                if ((ksuActive && (state.isSafeMode || state.isLateLoadMode || state.showCustomLkmBadge)) ||
                    (notInstalled && state.isSELinuxPermissive)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (ksuActive && state.isLateLoadMode) {
                            TyBadge(
                                text = stringResource(R.string.jailbreak_mode),
                                bg = TyColors.AccentRose.copy(alpha = 0.22f),
                                fg = Color(0xFFFFCBE5),
                                border = TyColors.AccentRose.copy(alpha = 0.55f),
                            )
                        }
                        if (ksuActive && state.isSafeMode) {
                            TyBadge(
                                text = stringResource(R.string.safe_mode),
                                bg = TyColors.AccentAmber.copy(alpha = 0.2f),
                                fg = Color(0xFFFFDFB0),
                                border = TyColors.AccentAmber.copy(alpha = 0.5f),
                            )
                        }
                        if (state.showCustomLkmBadge) {
                            TyBadge(
                                text = stringResource(R.string.home_lkm_custom),
                                bg = TyColors.AccentGreen.copy(alpha = 0.16f),
                                fg = Color(0xFFB5FFA0),
                                border = TyColors.AccentGreen.copy(alpha = 0.45f),
                            )
                        }
                        if (notInstalled && state.isSELinuxPermissive) {
                            Spacer(Modifier.weight(1f))
                            Button(
                                onClick = actions.onJailbreakClick,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFD93F87),
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(
                                    Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.home_jailbreak),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TyBadge(
    text: String,
    bg: Color,
    fg: Color,
    border: Color,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun TyDevLinksRow(
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val devWebUrl = stringResource(R.string.home_learn_kernelsu_url)
    val devTgUrl = stringResource(R.string.home_support_url)

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TyLinkTile(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.Language,
            title = stringResource(R.string.home_learn_kernelsu),
            subtitle = "night377777.github.io",
            accent = TyColors.AccentGlow,
            onClick = { onOpenUrl(devWebUrl) },
        )
        TyLinkTile(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.Send,
            title = stringResource(R.string.home_support_title),
            subtitle = stringResource(R.string.home_support_content),
            accent = TyColors.AccentRose,
            onClick = { onOpenUrl(devTgUrl) },
        )
    }
}

@Composable
private fun TyLinkTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = TyColors.GlassSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = TyColors.TextMuted,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = title,
                color = TyColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = TyColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun TySystemInfoPanel(
    systemInfo: SystemInfo,
    modifier: Modifier = Modifier,
) {
    val selinuxDisplay = when (systemInfo.selinuxStatus) {
        "Enforcing" -> stringResource(R.string.selinux_status_enforcing)
        "Permissive" -> stringResource(R.string.selinux_status_permissive)
        "Disabled" -> stringResource(R.string.selinux_status_disabled)
        else -> stringResource(R.string.selinux_status_unknown)
    }
    val seccompDisplay = when (systemInfo.seccompStatus) {
        -1 -> stringResource(R.string.seccomp_status_not_supported)
        0 -> stringResource(R.string.seccomp_status_disabled)
        1 -> stringResource(R.string.seccomp_status_strict)
        2 -> stringResource(R.string.seccomp_status_filter)
        else -> stringResource(R.string.seccomp_status_unknown)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 2-column quick security status grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TyMiniStatCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Security,
                label = stringResource(R.string.home_selinux_status),
                value = selinuxDisplay,
                valueColor = if (systemInfo.selinuxStatus == "Enforcing") TyColors.AccentGreen else TyColors.AccentAmber,
            )
            TyMiniStatCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.FilterList,
                label = stringResource(R.string.home_seccomp_status),
                value = seccompDisplay,
                valueColor = TyColors.AccentGlow,
            )
        }

        // System details glass card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = TyColors.GlassSurface,
            border = BorderStroke(1.dp, TyColors.GlassBorder),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                TyDetailRow(
                    icon = Icons.Rounded.Tag,
                    label = stringResource(R.string.home_manager_version),
                    value = systemInfo.managerVersion,
                )
                HorizontalDivider(color = TyColors.Divider, thickness = 0.7.dp)
                TyDetailRow(
                    icon = Icons.Rounded.DeveloperBoard,
                    label = stringResource(R.string.home_kernel),
                    value = systemInfo.kernelVersion,
                )
                HorizontalDivider(color = TyColors.Divider, thickness = 0.7.dp)
                TyDetailRow(
                    icon = Icons.Rounded.Smartphone,
                    label = stringResource(R.string.home_device_model),
                    value = systemInfo.deviceModel,
                )
                HorizontalDivider(color = TyColors.Divider, thickness = 0.7.dp)
                TyDetailRow(
                    icon = Icons.Rounded.Fingerprint,
                    label = stringResource(R.string.home_fingerprint),
                    value = systemInfo.fingerprint,
                )
            }
        }
    }
}

@Composable
private fun TyMiniStatCard(
    icon: ImageVector,
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = TyColors.GlassSurface,
        border = BorderStroke(1.dp, TyColors.GlassBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = TyColors.TextMuted,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = label,
                    color = TyColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = value,
                color = valueColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TyDetailRow(
    icon: ImageVector,
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x229FB4FF)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = TyColors.AccentSilver,
                modifier = Modifier.size(17.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = TyColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                color = TyColors.TextPrimary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
        }
    }
}
