package me.weishu.kernelsu.ui.screen.tools

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import me.weishu.kernelsu.ui.screen.home.TyColors
import me.weishu.kernelsu.ui.util.reboot

@Composable
fun TycoOnToolsPager(
    bottomInnerPadding: Dp,
    isCurrentPage: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var cfg by remember { mutableStateOf(TycoOnToolsManager.loadPrefs(context)) }
    var busy by remember { mutableStateOf(false) }
    var showSoftRebootConfirm by remember { mutableStateOf(false) }

    // Editable fields
    var crashPkg by remember { mutableStateOf(cfg.crashPkg) }
    var crashMsg by remember { mutableStateOf(cfg.crashMsg) }
    var crashDelay by remember { mutableIntStateOf(cfg.crashDelaySec) }
    var blockPkg by remember { mutableStateOf(cfg.blockPkg) }
    var blockMsg by remember { mutableStateOf(cfg.blockMsg) }
    var blackPkg by remember { mutableStateOf(cfg.blackPkg) }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(isCurrentPage) {
        if (isCurrentPage) {
            val synced = TycoOnToolsManager.syncStatus(context)
            cfg = synced
            crashPkg = synced.crashPkg
            crashMsg = synced.crashMsg
            crashDelay = synced.crashDelaySec
            blockPkg = synced.blockPkg
            blockMsg = synced.blockMsg
            blackPkg = synced.blackPkg
        }
    }

    fun applyConfig(updated: ToolsConfig, feedback: String) {
        if (busy) return
        busy = true
        scope.launch {
            val result = TycoOnToolsManager.saveAndApplyTools(context, updated)
            cfg = result
            busy = false
            toast(feedback)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(
            start = 14.dp,
            end = 14.dp,
            top = 10.dp,
            bottom = bottomInnerPadding + 20.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Kaze-style clean header
        item {
            KazeCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(TyColors.AccentGlow.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = TyColors.AccentGlow, modifier = Modifier.size(21.dp))
                        }
                        Column {
                            Text(
                                text = "TycoOn Tools",
                                color = TyColors.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Author: ${TycoOnToolsManager.AUTHOR} · Org: ${TycoOnToolsManager.ORG}",
                                color = TyColors.TextSecondary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (cfg.daemonRunning) TyColors.AccentGreen.copy(alpha = 0.16f) else Color(0x1FFFFFFF),
                        border = BorderStroke(
                            0.8.dp,
                            if (cfg.daemonRunning) TyColors.AccentGreen.copy(alpha = 0.55f) else TyColors.GlassBorder,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (cfg.daemonRunning) TyColors.AccentGreen else TyColors.TextMuted),
                            )
                            Text(
                                text = if (cfg.daemonRunning) "Active" else "Idle",
                                color = if (cfg.daemonRunning) TyColors.AccentGreen else TyColors.TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        // 1. Free Fire 120 / 144 FPS Module (Author: TycoOn 37, Org: Ty.builds)
        item {
            KazeCard {
                ToolHeader(
                    icon = Icons.Rounded.Speed,
                    accent = TyColors.AccentGreen,
                    title = "Free Fire FPS Unlocker",
                    subtitle = "By ${TycoOnToolsManager.AUTHOR} · ${TycoOnToolsManager.ORG} · module: tycoon_fps",
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FpsProfile.entries.forEach { profile ->
                        val selected = cfg.fpsProfile == profile
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !busy) {
                                    busy = true
                                    scope.launch {
                                        val ok = TycoOnToolsManager.applyFpsProfile(context, profile)
                                        if (ok) {
                                            cfg = cfg.copy(fpsProfile = profile)
                                            toast(
                                                if (profile == FpsProfile.OFF) "FPS module disabled & props restored"
                                                else "${profile.label} enabled (${profile.manufacturer} ${profile.model})"
                                            )
                                        } else {
                                            toast("Root required to update FPS module")
                                        }
                                        busy = false
                                    }
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) TyColors.AccentGreen.copy(alpha = 0.2f) else Color(0x14FFFFFF),
                            border = BorderStroke(
                                1.dp,
                                if (selected) TyColors.AccentGreen.copy(alpha = 0.7f) else TyColors.GlassBorder,
                            ),
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = profile.label,
                                    color = if (selected) TyColors.AccentGreen else TyColors.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (profile != FpsProfile.OFF) {
                                    Text(
                                        text = profile.model,
                                        color = TyColors.TextMuted,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 9.sp,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                if (cfg.fpsProfile != FpsProfile.OFF) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { reboot("") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TyColors.AccentGreen,
                                contentColor = Color(0xFF06130E),
                            ),
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Full Reboot", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { showSoftRebootConfirm = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.9.dp, TyColors.AccentAmber.copy(alpha = 0.6f)),
                        ) {
                            Text("Soft Reboot", color = TyColors.AccentAmber, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = TyColors.AccentAmber.copy(alpha = 0.1f),
                        border = BorderStroke(0.8.dp, TyColors.AccentAmber.copy(alpha = 0.38f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = TyColors.AccentAmber, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Instructions:\n1. First clear data of Free Fire after flashing/enabling the module and rebooting.\n2. Turn the module OFF after getting 120/144 FPS in your game.\nNote: Full Reboot gives a clean boot-time zygote PID (no soft-reboot anomaly). Soft Reboot raises zygote PID at the kernel level.",
                                color = Color(0xFFFFE5A3),
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                }
            }
        }

        // 2. Fixed App Crasher (TycoOn 37 / Ty.builds)
        item {
            KazeCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ToolHeader(
                        icon = Icons.Rounded.BugReport,
                        accent = TyColors.AccentRose,
                        title = "App Crasher",
                        subtitle = "Persistent crash watcher · survives reinstall & soft reboot",
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = cfg.crashEnabled,
                        onCheckedChange = { enable ->
                            if (enable && !TycoOnToolsManager.isValidPackage(crashPkg)) {
                                toast("Enter a valid package name (e.g. com.example.app)")
                            } else {
                                applyConfig(
                                    cfg.copy(
                                        crashEnabled = enable,
                                        crashPkg = crashPkg.trim(),
                                        crashMsg = crashMsg.trim(),
                                        crashDelaySec = crashDelay,
                                    ),
                                    if (enable) "App Crasher armed" else "App Crasher disabled",
                                )
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = TyColors.AccentRose,
                        ),
                    )
                }
                Spacer(Modifier.height(10.dp))
                KazeTextField(
                    value = crashPkg,
                    onValueChange = { crashPkg = it },
                    label = "Target package name",
                    placeholder = "com.example.app",
                )
                Spacer(Modifier.height(8.dp))
                PresetChipRow(
                    presets = TycoOnToolsManager.CRASH_PRESETS,
                    selected = crashMsg,
                    accent = TyColors.AccentRose,
                    onSelect = { crashMsg = it },
                )
                Spacer(Modifier.height(8.dp))
                KazeTextField(
                    value = crashMsg,
                    onValueChange = { crashMsg = it },
                    label = "Dialog / notification message",
                    placeholder = "App keeps stopping.",
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Delay:", color = TyColors.TextSecondary, fontSize = 11.5.sp)
                    listOf(0, 2, 5).forEach { sec ->
                        val active = crashDelay == sec
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) TyColors.AccentRose.copy(alpha = 0.2f) else Color(0x14FFFFFF),
                            border = BorderStroke(0.8.dp, if (active) TyColors.AccentRose.copy(alpha = 0.6f) else TyColors.GlassBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { crashDelay = sec },
                        ) {
                            Text(
                                text = "${sec}s",
                                color = if (active) TyColors.AccentRose else TyColors.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = {
                            crashPkg = ""
                            applyConfig(cfg.copy(crashEnabled = false, crashPkg = ""), "App Crasher cleared")
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.8.dp, TyColors.GlassBorder),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text("Clear", color = TyColors.TextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }

        // 3. Fixed Installer Blocker (TycoOn 37 / Ty.builds)
        item {
            KazeCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ToolHeader(
                        icon = Icons.Rounded.Block,
                        accent = TyColors.AccentAmber,
                        title = "Installer Blocker",
                        subtitle = "Blocks target package install & shows installer error",
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = cfg.blockEnabled,
                        onCheckedChange = { enable ->
                            if (enable && !TycoOnToolsManager.isValidPackage(blockPkg)) {
                                toast("Enter a valid package name (e.g. com.example.app)")
                            } else {
                                applyConfig(
                                    cfg.copy(
                                        blockEnabled = enable,
                                        blockPkg = blockPkg.trim(),
                                        blockMsg = blockMsg.trim(),
                                    ),
                                    if (enable) "Installer Blocker armed" else "Installer Blocker disabled",
                                )
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = TyColors.AccentAmber,
                        ),
                    )
                }
                Spacer(Modifier.height(10.dp))
                KazeTextField(
                    value = blockPkg,
                    onValueChange = { blockPkg = it },
                    label = "Blocked package name",
                    placeholder = "com.example.app",
                )
                Spacer(Modifier.height(8.dp))
                PresetChipRow(
                    presets = TycoOnToolsManager.INSTALLER_PRESETS,
                    selected = blockMsg,
                    accent = TyColors.AccentAmber,
                    onSelect = { blockMsg = it },
                )
                Spacer(Modifier.height(8.dp))
                KazeTextField(
                    value = blockMsg,
                    onValueChange = { blockMsg = it },
                    label = "Package Installer error message",
                    placeholder = "There was a problem while parsing the package.",
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    OutlinedButton(
                        onClick = {
                            blockPkg = ""
                            applyConfig(cfg.copy(blockEnabled = false, blockPkg = ""), "Installer Blocker cleared")
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.8.dp, TyColors.GlassBorder),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text("Clear", color = TyColors.TextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }

        // 4. Black Screen Module (TycoOn 37 / Ty.builds)
        item {
            KazeCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ToolHeader(
                        icon = Icons.Rounded.DarkMode,
                        accent = TyColors.AccentGlow,
                        title = "Black Screen Module",
                        subtitle = "Pure black screen on target app · visible on screenshare",
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = cfg.blackEnabled,
                        onCheckedChange = { enable ->
                            if (enable && !TycoOnToolsManager.isValidPackage(blackPkg)) {
                                toast("Enter a valid package name (e.g. com.example.app)")
                            } else {
                                applyConfig(
                                    cfg.copy(
                                        blackEnabled = enable,
                                        blackPkg = blackPkg.trim(),
                                    ),
                                    if (enable) "Black Screen armed" else "Black Screen disabled",
                                )
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = TyColors.AccentGlow,
                        ),
                    )
                }
                Spacer(Modifier.height(10.dp))
                KazeTextField(
                    value = blackPkg,
                    onValueChange = { blackPkg = it },
                    label = "Target package name",
                    placeholder = "com.example.app",
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "No FLAG_SECURE · requires manager installed",
                        color = TyColors.TextMuted,
                        fontSize = 10.5.sp,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = {
                            blackPkg = ""
                            applyConfig(cfg.copy(blackEnabled = false, blackPkg = ""), "Black Screen cleared")
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.8.dp, TyColors.GlassBorder),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text("Clear", color = TyColors.TextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }

        // Save/Sync footer info
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = Color(0x880D1117),
                border = BorderStroke(0.6.dp, TyColors.Divider),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = TyColors.AccentGlow, modifier = Modifier.size(15.dp))
                    Text(
                        text = "Module suite: ${TycoOnToolsManager.AUTHOR} · ${TycoOnToolsManager.ORG} · Persistent via /data/adb/service.d/tycoon_tools.sh",
                        color = TyColors.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                    )
                }
            }
        }
    }

    if (showSoftRebootConfirm) {
        AlertDialog(
            onDismissRequest = { showSoftRebootConfirm = false },
            containerColor = Color(0xF511161F),
            titleContentColor = TyColors.TextPrimary,
            textContentColor = TyColors.TextSecondary,
            title = { Text("Soft Reboot Now?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This restarts Android userspace to apply the ${cfg.fpsProfile.label} profile (${cfg.fpsProfile.manufacturer} ${cfg.fpsProfile.model}).\n\nAfter reboot:\n1. Clear data of Free Fire.\n2. Open the game to verify ${cfg.fpsProfile.label}.\n3. Turn the FPS module OFF once active.",
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSoftRebootConfirm = false
                        reboot("soft_reboot")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TyColors.AccentGreen, contentColor = Color(0xFF06130E)),
                ) { Text("Soft Reboot", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showSoftRebootConfirm = false }) {
                    Text("Cancel", color = TyColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun KazeCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = TyColors.GlassSurfaceStrong,
        border = BorderStroke(0.9.dp, TyColors.GlassBorder),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}

@Composable
private fun ToolHeader(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        }
        Column {
            Text(title, color = TyColors.TextPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = TyColors.TextMuted, fontSize = 10.5.sp)
        }
    }
}

@Composable
private fun KazeTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        label = { Text(label, fontSize = 11.sp) },
        placeholder = { Text(placeholder, fontSize = 11.sp, color = TyColors.TextMuted) },
        textStyle = androidx.compose.ui.text.TextStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            color = TyColors.TextPrimary,
        ),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = TyColors.AccentGlow,
            unfocusedBorderColor = TyColors.GlassBorder,
            focusedLabelColor = TyColors.AccentGlow,
            unfocusedLabelColor = TyColors.TextMuted,
            focusedContainerColor = Color(0x6606090D),
            unfocusedContainerColor = Color(0x6606090D),
        ),
    )
}

@Composable
private fun PresetChipRow(
    presets: List<String>,
    selected: String,
    accent: Color,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        presets.forEach { preset ->
            val isSel = selected == preset
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isSel) accent.copy(alpha = 0.2f) else Color(0x14FFFFFF),
                border = BorderStroke(0.8.dp, if (isSel) accent.copy(alpha = 0.65f) else TyColors.GlassBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelect(preset) },
            ) {
                Text(
                    text = preset,
                    color = if (isSel) accent else TyColors.TextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                )
            }
        }
    }
}
