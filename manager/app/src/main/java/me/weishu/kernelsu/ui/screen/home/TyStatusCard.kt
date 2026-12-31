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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.VerifiedUser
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

// TycoOn SU Moonlit Obsidian Manager palette
object TyColors {
    val GlassSurface = Color(0xA60B0B15)
    val GlassSurfaceStrong = Color(0xC20E0E1C)
    val GlassBorder = Color(0x3DB8C4F0)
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
            .size(36.dp),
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
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Sleek horizontal Root Manager hero status card:
 * Framed FULL uncropped ty.png thumbnail on left + root status, pills, and mode action on right.
 */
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
            .clip(RoundedCornerShape(22.dp))
            .clickable(enabled = !state.isLateLoadMode) {
                actions.onInstallClick()
            },
        shape = RoundedCornerShape(22.dp),
        color = TyColors.GlassSurfaceStrong,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    if (ksuActive) TyColors.AccentGreen.copy(alpha = 0.55f) else TyColors.AccentGlow.copy(alpha = 0.48f),
                    TyColors.AccentRose.copy(alpha = 0.35f),
                )
            )
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Full uncropped ty.png artwork inside a sleek rounded manager frame
                Surface(
                    modifier = Modifier.size(104.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black,
                    border = BorderStroke(1.dp, TyColors.AccentGlow.copy(alpha = 0.45f)),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ty_working_banner),
                        contentDescription = statusTitle,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(statusDotColor)
                        )
                        Text(
                            text = statusTitle,
                            color = TyColors.TextPrimary,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Text(
                        text = statusSummary,
                        color = TyColors.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    // Compact status pills row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (workingMode != null) {
                            TyBadge(
                                text = workingMode,
                                bg = TyColors.AccentGlow.copy(alpha = 0.2f),
                                fg = TyColors.AccentSilver,
                                border = TyColors.AccentGlow.copy(alpha = 0.55f),
                            )
                        }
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
                        if (!ksuActive && !state.isSELinuxPermissive) {
                            TyBadge(
                                text = "INSTALL",
                                bg = TyColors.AccentAmber.copy(alpha = 0.16f),
                                fg = Color(0xFFFFDFB0),
                                border = TyColors.AccentAmber.copy(alpha = 0.45f),
                            )
                        }
                    }
                }
            }

            if (notInstalled && state.isSELinuxPermissive) {
                Button(
                    onClick = actions.onJailbreakClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFD93F87),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.home_jailbreak),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                    )
                }
            }

            // Clean Manager quick-metrics footer strip
            HorizontalDivider(color = TyColors.Divider, thickness = 0.7.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickChip(
                    icon = Icons.Rounded.VerifiedUser,
                    label = if (ksuActive) "Root Active" else "Unrooted",
                    color = if (ksuActive) TyColors.AccentGreen else TyColors.AccentAmber,
                )
                QuickChip(
                    icon = Icons.Rounded.Memory,
                    label = "UAPI ${state.kernelUAPIVersion ?: "-"}/${state.managerUAPIVersion}",
                    color = TyColors.AccentSilver,
                )
            }
        }
    }
}

@Composable
private fun QuickChip(icon: ImageVector, label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Text(text = label, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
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
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TyLinkTile(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.Language,
            title = stringResource(R.string.home_learn_kernelsu),
            subtitle = "createdbyjod-code/KernelSU",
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
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = TyColors.GlassSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = icon, contentDescription = title, tint = accent, modifier = Modifier.size(17.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = TyColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    color = TyColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                tint = TyColors.TextMuted,
                modifier = Modifier.size(13.dp),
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
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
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

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = TyColors.GlassSurface,
            border = BorderStroke(1.dp, TyColors.GlassBorder),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                TyDetailRow(
                    icon = Icons.Rounded.Tag,
                    label = stringResource(R.string.home_manager_version),
                    value = systemInfo.managerVersion,
                )
                HorizontalDivider(color = TyColors.Divider, thickness = 0.6.dp)
                TyDetailRow(
                    icon = Icons.Rounded.DeveloperBoard,
                    label = stringResource(R.string.home_kernel),
                    value = systemInfo.kernelVersion,
                )
                HorizontalDivider(color = TyColors.Divider, thickness = 0.6.dp)
                TyDetailRow(
                    icon = Icons.Rounded.Smartphone,
                    label = stringResource(R.string.home_device_model),
                    value = systemInfo.deviceModel,
                )
                HorizontalDivider(color = TyColors.Divider, thickness = 0.6.dp)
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
        shape = RoundedCornerShape(16.dp),
        color = TyColors.GlassSurface,
        border = BorderStroke(1.dp, TyColors.GlassBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = icon, contentDescription = label, tint = TyColors.TextMuted, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text(text = label, color = TyColors.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(text = value, color = valueColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0x229FB4FF)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = TyColors.AccentSilver, modifier = Modifier.size(15.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, color = TyColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(1.dp))
            Text(text = value, color = TyColors.TextPrimary, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}
