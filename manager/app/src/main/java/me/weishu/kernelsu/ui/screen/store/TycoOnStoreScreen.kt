package me.weishu.kernelsu.ui.screen.store

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.system.Os
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.weishu.kernelsu.Natives
import me.weishu.kernelsu.R
import me.weishu.kernelsu.getKernelVersion
import me.weishu.kernelsu.ui.screen.home.TyColors
import me.weishu.kernelsu.ui.screen.home.TyDevLinksRow
import me.weishu.kernelsu.ui.util.getRootShell
import me.weishu.kernelsu.ui.util.getSELinuxStatusRaw
import me.weishu.kernelsu.ui.util.rootAvailable
import java.io.File

private data class StoreAppInfo(
    val id: String,
    val name: String,
    val packageName: String,
    val category: String,
    val iconRes: Int,
    val description: String,
    val compatibilityNote: String,
    val featured: Boolean = false,
)

private data class InstalledMeta(
    val installed: Boolean,
    val versionName: String,
)

private data class ServiceInfoItem(
    val id: String,
    val title: String,
    val badge: String,
    val summary: String,
    val details: String,
    val warning: String,
    val accent: Color,
)

private val STORE_APPS = listOf(
    StoreAppInfo(
        id = "twitch",
        name = "Twitch",
        packageName = "tv.twitch.android.app",
        category = "Streaming",
        iconRes = R.drawable.ic_app_twitch,
        description = "Live game streaming, esports & creator channels.",
        compatibilityNote = "Standard Android compatibility; check app permissions & network if streams fail.",
        featured = true,
    ),
    StoreAppInfo(
        id = "chunqiu",
        name = "Chunqiu Native Check",
        packageName = "com.chunqiunativecheck",
        category = "Diagnostics",
        iconRes = R.drawable.ic_app_chunqiu,
        description = "Device environment & native diagnostic inspection utility.",
        compatibilityNote = "Reports real device/kernel state accurately for transparent troubleshooting.",
        featured = true,
    ),
    StoreAppInfo(
        id = "netmirror",
        name = "NetMirror",
        packageName = "app.netmirror.nmv2",
        category = "Entertainment",
        iconRes = R.drawable.ic_app_netmirror,
        description = "Media discovery & streaming client integration.",
        compatibilityNote = "Ensure WebView & storage/network access are healthy when troubleshooting.",
    ),
    StoreAppInfo(
        id = "reddit",
        name = "Reddit",
        packageName = "com.reddit.frontpage",
        category = "Social",
        iconRes = R.drawable.ic_app_reddit,
        description = "Communities, tech discussions & Android kernel forums.",
        compatibilityNote = "Standard compatibility; clear app cache after major ROM/system updates.",
    ),
    StoreAppInfo(
        id = "kick_stream",
        name = "Kick",
        packageName = "com.kick.streaming",
        category = "Streaming",
        iconRes = R.drawable.ic_app_kick_stream,
        description = "Live streaming platform (separate from manager app).",
        compatibilityNote = "Listed with its original package identity; verify Play/DRM status accurately.",
        featured = true,
    ),
)

private val SERVICE_GUIDES = listOf(
    ServiceInfoItem(
        id = "bl_unlock",
        title = "Bootloader Unlock Info",
        badge = "GUIDE",
        summary = "Official OEM unlocking & fastboot procedure by manufacturer.",
        details = "1. Enable Developer Options → toggle OEM Unlocking & USB Debugging.\n" +
            "2. Back up all personal data before proceeding.\n" +
            "3. Reboot to bootloader (`adb reboot bootloader`).\n" +
            "4. Pixel/AOSP: `fastboot flashing unlock` (Xiaomi requires Mi Unlock tool; Samsung uses Download Mode).\n" +
            "5. Confirm on device screen. This manager does NOT execute bootloader unlock commands automatically.",
        warning = "WARNING: Unlocking the bootloader WIPES all user data and may void warranty or trip hardware flags (e.g., Knox).",
        accent = TyColors.AccentAmber,
    ),
    ServiceInfoItem(
        id = "bl_relock",
        title = "Bootloader Relock Info",
        badge = "CAUTION",
        summary = "Safe steps before relocking a device back to stock firmware.",
        details = "1. Flash 100% unmodified stock firmware matching your exact region/version.\n" +
            "2. Remove all custom boot/init_boot/recovery patches & root modules.\n" +
            "3. Verify Android Verified Boot (AVB) state is clean before running official lock commands.\n" +
            "4. Pixel/AOSP: `fastboot flashing lock` only when completely stock.",
        warning = "DANGER: Relocking with a modified boot image or custom ROM can hard-brick the device!",
        accent = TyColors.AccentRed,
    ),
    ServiceInfoItem(
        id = "temp_root",
        title = "Temporary Root (Session / LKM)",
        badge = "INFO",
        summary = "How late-load / temporary LKM root behaves across reboots.",
        details = "• Loaded dynamically into memory for the current boot session.\n" +
            "• Does not permanently alter the stock boot partition.\n" +
            "• Full reboot clears temporary root cleanly back to normal state.\n" +
            "• Use Soft Restart carefully; a real zygote restart always creates a new PID.",
        warning = "Flashing raw partitions while on a locked bootloader can break AVB and prevent booting.",
        accent = TyColors.AccentGlow,
    ),
    ServiceInfoItem(
        id = "perm_root",
        title = "Permanent Root (Boot / Init Boot)",
        badge = "INFO",
        summary = "Persistent root installation safety & backup checklist.",
        details = "• Requires an unlocked bootloader and a matching GKI kernel.\n" +
            "• Always keep a clean backup of your original stock `boot.img` / `init_boot.img`.\n" +
            "• Match KMI version precisely (`android12-5.10`, `android14-6.1`, etc.).\n" +
            "• Use the Manager's Install screen for guided patching.",
        warning = "Keep a stock image backup ready before OTA updates or kernel module changes.",
        accent = TyColors.AccentRose,
    ),
)

private fun queryInstalled(context: Context, packageName: String): InstalledMeta {
    return runCatching {
        val info = context.packageManager.getPackageInfo(packageName, 0)
        InstalledMeta(true, info.versionName ?: "installed")
    }.getOrDefault(InstalledMeta(false, ""))
}

@Composable
fun TycoOnStorePager(
    bottomInnerPadding: Dp,
    isCurrentPage: Boolean,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    var playGameMode by remember { mutableStateOf(false) }
    var score by remember { mutableIntStateOf(0) }
    var bestScore by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    // Diagnostics dialogs
    var showAvcDialog by remember { mutableStateOf(false) }
    var avcLogs by remember { mutableStateOf("") }
    var avcLoading by remember { mutableStateOf(false) }
    var expandedService by remember { mutableStateOf<String?>(null) }

    var compatSummary by remember { mutableStateOf<List<Triple<String, String, Boolean>>>(emptyList()) }

    fun loadDiagnostics() {
        scope.launch(Dispatchers.IO) {
            val kver = getKernelVersion()
            val isGki = kver.isGKI()
            val isMgr = Natives.isManager
            val ksuVer = if (isMgr) Natives.version else 0
            val kUapi = if (isMgr) Natives.kernelUAPIVersion else 0
            val mUapi = Natives.managerUAPIVersion
            val rootOk = rootAvailable()
            val selinux = getSELinuxStatusRaw()
            val seccomp = runCatching { Os.prctl(21, 0, 0, 0, 0) }.getOrDefault(-1)
            val ksudExists = File(context.applicationInfo.nativeLibraryDir, "libksud.so").exists()
            val slot = runCatching {
                val p = Runtime.getRuntime().exec(arrayOf("getprop", "ro.boot.slot_suffix"))
                p.inputStream.bufferedReader().readText().trim().ifBlank { "none" }
            }.getOrDefault("unknown")
            val vbState = runCatching {
                val p = Runtime.getRuntime().exec(arrayOf("getprop", "ro.boot.verifiedbootstate"))
                p.inputStream.bufferedReader().readText().trim().ifBlank { "unknown" }
            }.getOrDefault("unknown")

            withContext(Dispatchers.Main) {
                compatSummary = listOf(
                    Triple("GKI Kernel", "${Os.uname().release} (${if (isGki) "Supported" else "Non-GKI"})", isGki),
                    Triple("Manager / Root", if (isMgr && rootOk) "Active (v$ksuVer)" else "Inactive", isMgr && rootOk),
                    Triple("UAPI Match", "Kernel $kUapi / Manager $mUapi", isMgr && kUapi == mUapi),
                    Triple("SELinux Status", selinux, selinux == "Enforcing"),
                    Triple("Seccomp Mode", when (seccomp) { 2 -> "Filter"; 1 -> "Strict"; 0 -> "Disabled"; else -> "Unknown" }, seccomp >= 0),
                    Triple("Bundled libksud.so", if (ksudExists) "Present" else "Missing", ksudExists),
                    Triple("Active Slot", slot, true),
                    Triple("Verified Boot", vbState, true),
                )
            }
        }
    }

    fun fetchAvcLogs() {
        showAvcDialog = true
        avcLoading = true
        scope.launch(Dispatchers.IO) {
            val out = mutableListOf<String>()
            val err = mutableListOf<String>()
            val cmd = """
                (logcat -d -t 250 2>/dev/null | grep -iE 'avc:|selinux' | tail -n 80)
                echo '--- dmesg ---'
                (dmesg 2>/dev/null | grep -iE 'avc:|selinux' | tail -n 40)
            """.trimIndent()
            runCatching {
                getRootShell().newJob().add(cmd).to(out, err).exec()
            }
            val text = (out + err).joinToString("\n").ifBlank { "No recent AVC log entries found (or root unavailable)." }
            withContext(Dispatchers.Main) {
                avcLogs = text
                avcLoading = false
            }
        }
    }

    LaunchedEffect(isCurrentPage) {
        if (isCurrentPage) {
            loadDiagnostics()
        }
    }

    val categories = listOf("All", "Apps", "Diagnostics", "Services")
    val filteredApps = remember(searchQuery, selectedCategory) {
        if (selectedCategory != "All" && selectedCategory != "Apps") emptyList()
        else STORE_APPS.filter {
            searchQuery.isBlank() ||
                it.name.contains(searchQuery, ignoreCase = true) ||
                it.packageName.contains(searchQuery, ignoreCase = true) ||
                it.category.contains(searchQuery, ignoreCase = true)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Animated Flappy Bird mini-game running behind the Store UI
        FlappyGameBackground(
            isInteractive = playGameMode,
            isActive = isCurrentPage,
            onScoreChange = { s, b -> score = s; bestScore = b },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        ) {
            // Top Store Bar + Play/Browse Mode Toggle
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                shape = RoundedCornerShape(18.dp),
                color = TyColors.GlassSurfaceStrong,
                border = BorderStroke(1.dp, TyColors.GlassBorderActive),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Storefront, contentDescription = null, tint = TyColors.AccentRose, modifier = Modifier.size(20.dp))
                            Text(
                                text = "Store",
                                color = TyColors.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            text = if (playGameMode) "Tap anywhere to flap · Score: $score · Best: $bestScore"
                            else "${me.weishu.kernelsu.BuildConfig.MANAGER_DISPLAY_NAME} · Target: ${me.weishu.kernelsu.BuildConfig.TARGET_APP_NAME}",
                            color = if (playGameMode) TyColors.AccentAmber else TyColors.TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Button(
                        onClick = { playGameMode = !playGameMode },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (playGameMode) TyColors.AccentGlow else Color(0xFFD93F87),
                            contentColor = if (playGameMode) Color(0xFF0A0A14) else Color.White,
                        ),
                    ) {
                        Icon(
                            imageVector = if (playGameMode) Icons.Rounded.Storefront else Icons.Rounded.Gamepad,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (playGameMode) "Store" else "Play",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Store Content hidden when playing Flappy Bird so player has the whole screen!
            AnimatedVisibility(visible = !playGameMode, modifier = Modifier.weight(1f)) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    contentPadding = PaddingValues(bottom = bottomInnerPadding + 16.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    // Featured Hero Banner highlighting this flavor's target integration
                    item(key = "hero") {
                        val targetMeta = remember { queryInstalled(context, me.weishu.kernelsu.BuildConfig.TARGET_PACKAGE) }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xCC120D22),
                            border = BorderStroke(
                                1.dp,
                                Brush.linearGradient(listOf(TyColors.AccentRose.copy(alpha = 0.7f), TyColors.AccentGlow.copy(alpha = 0.6f)))
                            ),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "MANAGER VARIANT · v${me.weishu.kernelsu.BuildConfig.VERSION_NAME}",
                                    color = TyColors.AccentRose,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "${me.weishu.kernelsu.BuildConfig.MANAGER_DISPLAY_NAME}",
                                    color = TyColors.TextPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Target: ${me.weishu.kernelsu.BuildConfig.TARGET_APP_NAME} (${me.weishu.kernelsu.BuildConfig.TARGET_PACKAGE}) · " +
                                        (if (targetMeta.installed) "Installed (${targetMeta.versionName})" else "Not installed") +
                                        "\nReal AVC log & kernel diagnostics, compatibility checks, and bootloader safety guides.",
                                    color = TyColors.TextSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                        }
                    }

                    // Search + Category Filter Chips
                    item(key = "search") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                placeholder = { Text("Search apps, packages, categories…", fontSize = 13.sp) },
                                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = TyColors.AccentGlow) },
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = TyColors.AccentRose,
                                    unfocusedBorderColor = TyColors.GlassBorder,
                                    focusedTextColor = TyColors.TextPrimary,
                                    unfocusedTextColor = TyColors.TextPrimary,
                                    focusedContainerColor = TyColors.GlassSurfaceStrong,
                                    unfocusedContainerColor = TyColors.GlassSurfaceStrong,
                                ),
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                categories.forEach { cat ->
                                    val sel = selectedCategory == cat
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (sel) Color(0xFFD93F87) else TyColors.GlassSurfaceStrong,
                                        border = BorderStroke(1.dp, if (sel) Color(0xFFFF8EC7) else TyColors.GlassBorder),
                                        modifier = Modifier.clickable { selectedCategory = cat },
                                    ) {
                                        Text(
                                            text = cat,
                                            color = if (sel) Color.White else TyColors.TextSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // App Integration Directory (5 real apps with real icons)
                    if (filteredApps.isNotEmpty()) {
                        item(key = "apps_header") {
                            Text(
                                text = "Apps & Compatibility (${filteredApps.size})",
                                color = TyColors.AccentSilver,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 2.dp, start = 2.dp),
                            )
                        }
                        items(filteredApps, key = { it.id }) { app ->
                            val meta = remember(app.packageName) { queryInstalled(context, app.packageName) }
                            StoreAppCard(
                                app = app,
                                meta = meta,
                                onOpen = {
                                    val launch = context.packageManager.getLaunchIntentForPackage(app.packageName)
                                    if (launch != null) {
                                        context.startActivity(launch)
                                    } else {
                                        runCatching {
                                            uriHandler.openUri("market://details?id=${app.packageName}")
                                        }.onFailure {
                                            uriHandler.openUri("https://play.google.com/store/apps/details?id=${app.packageName}")
                                        }
                                    }
                                },
                                onAppInfo = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = Uri.parse("package:${app.packageName}")
                                            }
                                        )
                                    }
                                },
                                onCopyPkg = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Package", app.packageName))
                                    Toast.makeText(context, "Copied ${app.packageName}", Toast.LENGTH_SHORT).show()
                                },
                            )
                        }
                    }

                    // Diagnostics & AVC Log Viewer Section
                    if (selectedCategory == "All" || selectedCategory == "Diagnostics") {
                        item(key = "diag_header") {
                            Text(
                                text = "Root Diagnostics & Compatibility",
                                color = TyColors.AccentSilver,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                            )
                        }
                        item(key = "diag_card") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = TyColors.GlassSurfaceStrong,
                                border = BorderStroke(1.dp, TyColors.GlassBorder),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Rounded.Security, null, tint = TyColors.AccentGlow, modifier = Modifier.size(18.dp))
                                            Text("Device Compatibility Checker", color = TyColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        }
                                        TextButton(onClick = ::loadDiagnostics) {
                                            Text("Recheck", color = TyColors.AccentGlow, fontSize = 12.sp)
                                        }
                                    }
                                    compatSummary.forEach { (label, value, ok) ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(label, color = TyColors.TextSecondary, fontSize = 12.sp)
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Icon(
                                                    imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                                                    contentDescription = null,
                                                    tint = if (ok) TyColors.AccentGreen else TyColors.AccentAmber,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                                Text(value, color = TyColors.TextPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = TyColors.Divider, thickness = 0.6.dp)
                                    Button(
                                        onClick = ::fetchAvcLogs,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF1D2240),
                                            contentColor = TyColors.AccentSilver,
                                        ),
                                    ) {
                                        Icon(Icons.Rounded.BugReport, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("View Real AVC / SELinux Logs", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }

                    // Bootloader & Root Service Information Section
                    if (selectedCategory == "All" || selectedCategory == "Services") {
                        item(key = "services_header") {
                            Text(
                                text = "Bootloader & Root Services (Info Guides)",
                                color = TyColors.AccentSilver,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                            )
                        }
                        items(SERVICE_GUIDES, key = { it.id }) { svc ->
                            val isExp = expandedService == svc.id
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { expandedService = if (isExp) null else svc.id },
                                shape = RoundedCornerShape(18.dp),
                                color = TyColors.GlassSurfaceStrong,
                                border = BorderStroke(1.dp, svc.accent.copy(alpha = 0.4f)),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(
                                                imageVector = if (svc.id.startsWith("bl")) Icons.Rounded.LockOpen else Icons.Rounded.Terminal,
                                                contentDescription = null,
                                                tint = svc.accent,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(svc.title, color = TyColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = svc.accent.copy(alpha = 0.18f),
                                        ) {
                                            Text(
                                                svc.badge,
                                                color = svc.accent,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                    Text(svc.summary, color = TyColors.TextSecondary, fontSize = 12.sp)
                                    AnimatedVisibility(visible = isExp) {
                                        Column(
                                            modifier = Modifier.padding(top = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(svc.details, color = TyColors.TextPrimary, fontSize = 12.sp, lineHeight = 18.sp)
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = TyColors.AccentRed.copy(alpha = 0.14f),
                                                border = BorderStroke(1.dp, TyColors.AccentRed.copy(alpha = 0.45f)),
                                            ) {
                                                Text(
                                                    svc.warning,
                                                    color = Color(0xFFFFB5BF),
                                                    fontSize = 11.sp,
                                                    lineHeight = 16.sp,
                                                    modifier = Modifier.padding(10.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Support links footer
                    item(key = "dev_links") {
                        TyDevLinksRow(
                            onOpenUrl = { uriHandler.openUri(it) },
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }

    if (showAvcDialog) {
        AlertDialog(
            onDismissRequest = { showAvcDialog = false },
            containerColor = Color(0xF50B0B15),
            titleContentColor = TyColors.TextPrimary,
            textContentColor = TyColors.TextSecondary,
            title = { Text("Real AVC / SELinux Logs", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 360.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF04040A),
                    border = BorderStroke(1.dp, TyColors.GlassBorder),
                ) {
                    Text(
                        text = if (avcLoading) "Reading logs via root…" else avcLogs,
                        color = Color(0xFF8FFFA8),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        modifier = Modifier
                            .padding(10.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("AVC Logs", avcLogs))
                        Toast.makeText(context, "AVC logs copied", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD93F87), contentColor = Color.White),
                ) { Text("Copy") }
            },
            dismissButton = {
                TextButton(onClick = { showAvcDialog = false }) { Text("Close", color = TyColors.TextSecondary) }
            },
        )
    }
}

@Composable
private fun StoreAppCard(
    app: StoreAppInfo,
    meta: InstalledMeta,
    onOpen: () -> Unit,
    onAppInfo: () -> Unit,
    onCopyPkg: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = TyColors.GlassSurfaceStrong,
        border = BorderStroke(1.dp, if (app.featured) TyColors.AccentGlow.copy(alpha = 0.48f) else TyColors.GlassBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black,
                    border = BorderStroke(1.dp, TyColors.GlassBorder),
                ) {
                    Image(
                        painter = painterResource(id = app.iconRes),
                        contentDescription = app.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(app.name, color = TyColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = if (meta.installed) TyColors.AccentGreen.copy(alpha = 0.16f) else Color(0x289FB4FF),
                        ) {
                            Text(
                                text = if (meta.installed) "v${meta.versionName}" else app.category,
                                color = if (meta.installed) TyColors.AccentGreen else TyColors.AccentSilver,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = app.packageName,
                        color = TyColors.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(app.description, color = TyColors.TextSecondary, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }

            Text(
                text = app.compatibilityNote,
                color = TyColors.AccentSilver.copy(alpha = 0.8f),
                fontSize = 10.sp,
                lineHeight = 14.sp,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onOpen,
                    modifier = Modifier.weight(1f).height(34.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (meta.installed) Color(0xFFD93F87) else Color(0xFF28305C),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (meta.installed) "Open" else "Store", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                if (meta.installed) {
                    OutlinedButton(
                        onClick = onAppInfo,
                        modifier = Modifier.height(34.dp),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        border = BorderStroke(1.dp, TyColors.GlassBorder),
                    ) {
                        Icon(Icons.Rounded.Info, null, tint = TyColors.AccentSilver, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Info", color = TyColors.AccentSilver, fontSize = 11.sp)
                    }
                }
                IconButton(onClick = onCopyPkg, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy package", tint = TyColors.AccentGlow, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
