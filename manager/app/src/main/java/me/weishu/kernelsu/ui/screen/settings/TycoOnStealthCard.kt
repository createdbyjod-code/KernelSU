package me.weishu.kernelsu.ui.screen.settings

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import me.weishu.kernelsu.R
import me.weishu.kernelsu.ui.screen.home.TyColors
import me.weishu.kernelsu.ui.util.StealthManager

@Composable
fun TycoOnStealthCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()

    var isHidden by remember { mutableStateOf(StealthManager.isManagerHidden(context)) }
    var isDaemonEnabled by remember { mutableStateOf(false) }
    var isDaemonRunning by remember { mutableStateOf(false) }
    var showHideConfirm by remember { mutableStateOf(false) }

    suspend fun refreshStatus() {
        isHidden = StealthManager.isManagerHidden(context)
        isDaemonEnabled = StealthManager.isVolUpDaemonInstalled()
        isDaemonRunning = StealthManager.isVolUpDaemonRunning()
    }

    LaunchedEffect(Unit) {
        refreshStatus()
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = TyColors.GlassSurfaceStrong,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    TyColors.AccentGlow.copy(alpha = 0.65f),
                    TyColors.AccentRose.copy(alpha = 0.4f),
                )
            )
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Text(
                text = stringResource(R.string.stealth_section_title),
                color = TyColors.AccentSilver,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 10.dp),
            )

            // Hide Manager Icon Toggle
            StealthSwitchRow(
                icon = Icons.Rounded.VisibilityOff,
                accent = TyColors.AccentRose,
                title = stringResource(R.string.stealth_hide_icon),
                summary = stringResource(R.string.stealth_hide_icon_summary),
                checked = isHidden,
                onCheckedChange = { wantHide ->
                    if (wantHide) {
                        showHideConfirm = true
                    } else {
                        scope.launch {
                            val ok = StealthManager.setManagerHidden(context, false, activity)
                            if (ok) {
                                refreshStatus()
                                Toast.makeText(context, R.string.stealth_shown_toast, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                },
            )

            HorizontalDivider(
                color = TyColors.Divider,
                thickness = 0.7.dp,
                modifier = Modifier.padding(vertical = 8.dp),
            )

            // Volume Up 5s Daemon Toggle
            StealthSwitchRow(
                icon = Icons.Rounded.VolumeUp,
                accent = TyColors.AccentGlow,
                title = stringResource(R.string.stealth_volup_daemon),
                summary = buildString {
                    append(stringResource(R.string.stealth_volup_daemon_summary))
                    append("\n")
                    append(
                        stringResource(
                            if (isDaemonRunning) R.string.stealth_volup_running else R.string.stealth_volup_stopped
                        )
                    )
                },
                checked = isDaemonEnabled,
                onCheckedChange = { enable ->
                    scope.launch {
                        StealthManager.setVolUpDaemonEnabled(context, enable)
                        refreshStatus()
                    }
                },
            )

            HorizontalDivider(
                color = TyColors.Divider,
                thickness = 0.7.dp,
                modifier = Modifier.padding(vertical = 8.dp),
            )

            // Clean UsageStats & Recents Traces Action
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        scope.launch {
                            StealthManager.cleanUsageAndRecentsTraces(context)
                            Toast.makeText(context, R.string.stealth_traces_cleaned, Toast.LENGTH_SHORT).show()
                        }
                    }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(TyColors.AccentGreen.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CleaningServices,
                        contentDescription = null,
                        tint = TyColors.AccentGreen,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.stealth_clean_traces),
                        color = TyColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.stealth_clean_traces_summary),
                        color = TyColors.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
        }
    }

    if (showHideConfirm) {
        AlertDialog(
            onDismissRequest = { showHideConfirm = false },
            containerColor = Color(0xF00E0E1A),
            titleContentColor = TyColors.TextPrimary,
            textContentColor = TyColors.TextSecondary,
            title = {
                Text(
                    text = stringResource(R.string.stealth_hide_confirm_title),
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.stealth_hide_confirm_msg),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showHideConfirm = false
                        scope.launch {
                            val ok = StealthManager.setManagerHidden(context, true, activity)
                            if (ok) {
                                refreshStatus()
                                Toast.makeText(context, R.string.stealth_hidden_toast, Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    "Hide failed: root access, APK backup, or Volume Up daemon is unavailable.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFD93F87),
                        contentColor = Color.White,
                    ),
                ) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showHideConfirm = false }) {
                    Text(stringResource(android.R.string.cancel), color = TyColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun StealthSwitchRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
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
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TyColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = summary,
                color = TyColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accent.copy(alpha = 0.85f),
            ),
        )
    }
}
