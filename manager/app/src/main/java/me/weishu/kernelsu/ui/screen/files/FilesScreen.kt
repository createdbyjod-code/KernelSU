package me.weishu.kernelsu.ui.screen.files

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topjohnwu.superuser.CallbackList
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.weishu.kernelsu.ui.screen.home.TyColors
import me.weishu.kernelsu.ui.util.getRootShell
import me.weishu.kernelsu.ui.util.withNewRootShell

private data class RootFileEntry(
    val name: String,
    val fullPath: String,
    val isDir: Boolean,
    val isSymlink: Boolean,
    val perms: String,
    val sizeBytes: Long,
    val modDate: String,
)

private fun String.shQuote(): String = "'" + replace("'", "'\\''") + "'"

private fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format("%.1f MB", mb)
    return String.format("%.2f GB", mb / 1024.0)
}

private fun parentOf(path: String): String {
    val clean = path.trimEnd('/')
    if (clean.isEmpty()) return "/"
    val idx = clean.lastIndexOf('/')
    return if (idx <= 0) "/" else clean.substring(0, idx)
}

private fun joinPath(dir: String, name: String): String {
    val d = dir.trimEnd('/')
    return if (d.isEmpty()) "/$name" else "$d/$name"
}

private fun isTextLike(name: String): Boolean {
    val lower = name.lowercase()
    return listOf(
        ".txt", ".sh", ".prop", ".xml", ".json", ".conf", ".ini", ".cfg",
        ".log", ".md", ".rc", ".yaml", ".yml", ".csv", ".kt", ".java", ".py",
        ".js", ".css", ".html", ".service", ".rules", ".list", ".bak"
    ).any { lower.endsWith(it) } || !lower.contains(".")
}

private fun isShellScript(name: String): Boolean = name.lowercase().endsWith(".sh")

private object RootFsOps {
    suspend fun listDir(dirPath: String): Result<List<RootFileEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val shell = getRootShell()
            val qDir = dirPath.shQuote()
            // Uses toybox/busybox stat per item cleanly delimited by tabs
            val cmd = """
                cd $qDir 2>/dev/null || exit 2
                for f in .* *; do
                    [ "${'$'}f" = "." ] && continue
                    [ "${'$'}f" = ".." ] && continue
                    [ -e "${'$'}f" ] || [ -L "${'$'}f" ] || continue
                    if [ -L "${'$'}f" ]; then L=1; else L=0; fi
                    if [ -d "${'$'}f" ]; then D=1; else D=0; fi
                    P=${'$'}(stat -c '%a' "${'$'}f" 2>/dev/null || echo '---')
                    S=${'$'}(stat -c '%s' "${'$'}f" 2>/dev/null || echo '0')
                    T=${'$'}(stat -c '%y' "${'$'}f" 2>/dev/null | cut -c1-16)
                    printf '%s\t%s\t%s\t%s\t%s\t%s\n' "${'$'}D" "${'$'}L" "${'$'}P" "${'$'}S" "${'$'}T" "${'$'}f"
                done
            """.trimIndent()
            val out = mutableListOf<String>()
            val err = mutableListOf<String>()
            val res = shell.newJob().add(cmd).to(out, err).exec()
            if (!res.isSuccess) {
                throw IllegalStateException(err.joinToString("\n").ifBlank { "Cannot open $dirPath" })
            }
            out.mapNotNull { line ->
                val parts = line.split('\t', limit = 6)
                if (parts.size < 6) return@mapNotNull null
                val name = parts[5]
                RootFileEntry(
                    name = name,
                    fullPath = joinPath(dirPath, name),
                    isDir = parts[0] == "1",
                    isSymlink = parts[1] == "1",
                    perms = parts[2],
                    sizeBytes = parts[3].toLongOrNull() ?: 0L,
                    modDate = parts[4],
                )
            }.sortedWith(compareByDescending<RootFileEntry> { it.isDir }.thenBy { it.name.lowercase() })
        }
    }

    suspend fun runCmd(cmd: String): Shell.Result = withContext(Dispatchers.IO) {
        getRootShell().newJob().add(cmd).to(mutableListOf(), mutableListOf()).exec()
    }

    suspend fun readFile(path: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val out = mutableListOf<String>()
            val err = mutableListOf<String>()
            val res = getRootShell().newJob().add("head -c 262144 ${path.shQuote()}").to(out, err).exec()
            if (!res.isSuccess) throw IllegalStateException(err.joinToString("\n").ifBlank { "Read failed" })
            out.joinToString("\n")
        }
    }

    suspend fun writeFile(path: String, content: String): Shell.Result = withContext(Dispatchers.IO) {
        val b64 = android.util.Base64.encodeToString(content.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
        val cmd = "echo '$b64' | base64 -d > ${path.shQuote()}"
        getRootShell().newJob().add(cmd).to(mutableListOf(), mutableListOf()).exec()
    }
}

@Composable
fun FilesPager(
    bottomInnerPadding: Dp,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var dualPane by remember { mutableStateOf(true) }
    var activePane by remember { mutableIntStateOf(0) }
    var leftPath by remember { mutableStateOf("/") }
    var rightPath by remember { mutableStateOf("/storage/emulated/0") }
    var leftRefreshTick by remember { mutableIntStateOf(0) }
    var rightRefreshTick by remember { mutableIntStateOf(0) }

    // Editor dialog state
    var editorTarget by remember { mutableStateOf<RootFileEntry?>(null) }
    var editorContent by remember { mutableStateOf("") }
    var editorLoading by remember { mutableStateOf(false) }

    // Rename / Chmod / Delete / Create dialogs
    var renameTarget by remember { mutableStateOf<RootFileEntry?>(null) }
    var chmodTarget by remember { mutableStateOf<RootFileEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<RootFileEntry?>(null) }
    var createMode by remember { mutableStateOf<String?>(null) } // "file" | "dir"

    // Script execution console dialog state
    var execTitle by remember { mutableStateOf<String?>(null) }
    var execOutput by remember { mutableStateOf("") }
    var execRunning by remember { mutableStateOf(false) }
    var execExitCode by remember { mutableStateOf<Int?>(null) }

    fun refreshBoth() {
        leftRefreshTick++
        rightRefreshTick++
    }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun copyOrMove(entry: RootFileEntry, destDir: String, move: Boolean) {
        scope.launch {
            val dest = joinPath(destDir, entry.name)
            val cmd = if (move) {
                "mv -f ${entry.fullPath.shQuote()} ${dest.shQuote()}"
            } else {
                "rm -rf ${dest.shQuote()} && cp -af ${entry.fullPath.shQuote()} ${dest.shQuote()}"
            }
            val res = RootFsOps.runCmd(cmd)
            if (res.isSuccess) {
                toast(if (move) "Moved → $destDir" else "Copied/Replaced → $destDir")
                refreshBoth()
            } else {
                toast(res.err.joinToString(" ").ifBlank { "Operation failed (RO filesystem?)" })
            }
        }
    }

    fun openEditor(entry: RootFileEntry) {
        editorTarget = entry
        editorLoading = true
        scope.launch {
            val res = RootFsOps.readFile(entry.fullPath)
            editorContent = res.getOrElse { "[Error] ${it.message}" }
            editorLoading = false
        }
    }

    fun runShellScript(entry: RootFileEntry, moveToTmp: Boolean) {
        val targetPath = if (moveToTmp) joinPath("/data/local/tmp", entry.name) else entry.fullPath
        execTitle = if (moveToTmp) "${entry.name} → /data/local/tmp" else entry.name
        execOutput = if (moveToTmp) "$ moving to $targetPath & executing...\n" else "$ sh $targetPath\n"
        execExitCode = null
        execRunning = true

        scope.launch(Dispatchers.IO) {
            val sb = StringBuilder(execOutput)
            val stdoutCb = object : CallbackList<String?>() {
                override fun onAddElement(s: String?) {
                    if (s != null) {
                        sb.append(s).append('\n')
                        val snap = sb.toString()
                        scope.launch(Dispatchers.Main) { execOutput = snap }
                    }
                }
            }
            val stderrCb = object : CallbackList<String?>() {
                override fun onAddElement(s: String?) {
                    if (s != null) {
                        sb.append("[err] ").append(s).append('\n')
                        val snap = sb.toString()
                        scope.launch(Dispatchers.Main) { execOutput = snap }
                    }
                }
            }
            val code = runCatching {
                val qSrc = entry.fullPath.shQuote()
                val qDst = targetPath.shQuote()
                val cmd = if (moveToTmp) {
                    """
                    mkdir -p /data/local/tmp
                    mv -f $qSrc $qDst || { cp -f $qSrc $qDst && rm -f $qSrc; }
                    chmod 755 $qDst
                    cd /data/local/tmp && /system/bin/sh $qDst
                    """.trimIndent()
                } else {
                    """
                    cd ${parentOf(targetPath).shQuote()} 2>/dev/null || true
                    /system/bin/sh $qDst
                    """.trimIndent()
                }
                withNewRootShell(true) {
                    newJob().add(cmd).to(stdoutCb, stderrCb).exec().code
                }
            }.getOrElse { t ->
                sb.append("\n[error] ${t.message ?: t::class.java.simpleName}\n")
                -1
            }
            val finalOut = sb.toString()
            withContext(Dispatchers.Main) {
                execOutput = finalOut
                execExitCode = code
                execRunning = false
                refreshBoth()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = 10.dp)
            .padding(bottom = bottomInnerPadding + 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Header Toolbar (MT-Manager style)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            shape = RoundedCornerShape(16.dp),
            color = TyColors.GlassSurfaceStrong,
            border = BorderStroke(1.dp, TyColors.GlassBorder),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "Root Files",
                        color = TyColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (dualPane) "Dual Pane · Root ↔ Storage" else "Single Pane",
                        color = TyColors.TextSecondary,
                        fontSize = 11.sp,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { createMode = "dir" }) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New Folder", tint = TyColors.AccentAmber, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { createMode = "file" }) {
                        Icon(Icons.Rounded.NoteAdd, contentDescription = "New File", tint = TyColors.AccentGlow, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { dualPane = !dualPane }) {
                        Icon(
                            Icons.Rounded.Splitscreen,
                            contentDescription = "Toggle Dual Pane",
                            tint = if (dualPane) TyColors.AccentRose else TyColors.TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = ::refreshBoth) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = TyColors.AccentSilver, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        // Dual or Single Pane Area
        if (dualPane) {
            FilePane(
                modifier = Modifier.weight(1f),
                title = "ROOT",
                path = leftPath,
                otherDir = rightPath,
                isActive = activePane == 0,
                refreshTick = leftRefreshTick,
                onActivate = { activePane = 0 },
                onPathChange = { leftPath = it; activePane = 0 },
                onCopyToOther = { copyOrMove(it, rightPath, move = false) },
                onMoveToOther = { copyOrMove(it, rightPath, move = true) },
                onRename = { renameTarget = it },
                onChmod = { chmodTarget = it },
                onDelete = { deleteTarget = it },
                onEditFile = ::openEditor,
                onExecute = { runShellScript(it, moveToTmp = false) },
                onMoveTmpExecute = { runShellScript(it, moveToTmp = true) },
            )
            FilePane(
                modifier = Modifier.weight(1f),
                title = "STORAGE",
                path = rightPath,
                otherDir = leftPath,
                isActive = activePane == 1,
                refreshTick = rightRefreshTick,
                onActivate = { activePane = 1 },
                onPathChange = { rightPath = it; activePane = 1 },
                onCopyToOther = { copyOrMove(it, leftPath, move = false) },
                onMoveToOther = { copyOrMove(it, leftPath, move = true) },
                onRename = { renameTarget = it },
                onChmod = { chmodTarget = it },
                onDelete = { deleteTarget = it },
                onEditFile = ::openEditor,
                onExecute = { runShellScript(it, moveToTmp = false) },
                onMoveTmpExecute = { runShellScript(it, moveToTmp = true) },
            )
        } else {
            val isLeft = activePane == 0
            FilePane(
                modifier = Modifier.weight(1f),
                title = if (isLeft) "ROOT" else "STORAGE",
                path = if (isLeft) leftPath else rightPath,
                otherDir = if (isLeft) rightPath else leftPath,
                isActive = true,
                refreshTick = if (isLeft) leftRefreshTick else rightRefreshTick,
                onActivate = {},
                onPathChange = { if (isLeft) leftPath = it else rightPath = it },
                onCopyToOther = { copyOrMove(it, if (isLeft) rightPath else leftPath, move = false) },
                onMoveToOther = { copyOrMove(it, if (isLeft) rightPath else leftPath, move = true) },
                onRename = { renameTarget = it },
                onChmod = { chmodTarget = it },
                onDelete = { deleteTarget = it },
                onEditFile = ::openEditor,
                onExecute = { runShellScript(it, moveToTmp = false) },
                onMoveTmpExecute = { runShellScript(it, moveToTmp = true) },
            )
        }
    }

    // Text Viewer / Editor Dialog
    editorTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { editorTarget = null },
            containerColor = Color(0xF50B0B15),
            titleContentColor = TyColors.TextPrimary,
            textContentColor = TyColors.TextSecondary,
            title = {
                Column {
                    Text(entry.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(entry.fullPath, fontSize = 10.sp, color = TyColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            text = {
                if (editorLoading) {
                    Text("Loading…", color = TyColors.TextSecondary)
                } else {
                    OutlinedTextField(
                        value = editorContent,
                        onValueChange = { editorContent = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp, max = 380.dp)
                            .verticalScroll(rememberScrollState()),
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = Color(0xFFB5FFA0),
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TyColors.AccentGlow,
                            unfocusedBorderColor = TyColors.GlassBorder,
                            focusedContainerColor = Color(0xAA05050A),
                            unfocusedContainerColor = Color(0xAA05050A),
                        ),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val res = RootFsOps.writeFile(entry.fullPath, editorContent)
                            if (res.isSuccess) {
                                toast("Saved ${entry.name}")
                                editorTarget = null
                                refreshBoth()
                            } else {
                                toast(res.err.joinToString(" ").ifBlank { "Save failed" })
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD93F87), contentColor = Color.White),
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editorTarget = null }) { Text("Close", color = TyColors.TextSecondary) }
            },
        )
    }

    // Rename Dialog
    renameTarget?.let { entry ->
        var newName by remember(entry) { mutableStateOf(entry.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = Color(0xF50B0B15),
            titleContentColor = TyColors.TextPrimary,
            title = { Text("Rename", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    label = { Text("New name") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TyColors.AccentGlow,
                        unfocusedBorderColor = TyColors.GlassBorder,
                        focusedTextColor = TyColors.TextPrimary,
                        unfocusedTextColor = TyColors.TextPrimary,
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newName.trim()
                        if (trimmed.isNotEmpty() && !trimmed.contains('/')) {
                            scope.launch {
                                val target = joinPath(parentOf(entry.fullPath), trimmed)
                                val res = RootFsOps.runCmd("mv -f ${entry.fullPath.shQuote()} ${target.shQuote()}")
                                toast(if (res.isSuccess) "Renamed" else res.err.joinToString(" ").ifBlank { "Rename failed" })
                                renameTarget = null
                                refreshBoth()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD93F87), contentColor = Color.White),
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel", color = TyColors.TextSecondary) }
            },
        )
    }

    // Chmod Dialog
    chmodTarget?.let { entry ->
        var mode by remember(entry) { mutableStateOf(entry.perms.takeIf { it.all(Char::isDigit) } ?: "0644") }
        AlertDialog(
            onDismissRequest = { chmodTarget = null },
            containerColor = Color(0xF50B0B15),
            titleContentColor = TyColors.TextPrimary,
            title = { Text("Permissions (${entry.name})", fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = mode,
                        onValueChange = { mode = it.filter(Char::isDigit).take(4) },
                        singleLine = true,
                        label = { Text("Octal mode (e.g. 0755)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TyColors.AccentGlow,
                            unfocusedBorderColor = TyColors.GlassBorder,
                            focusedTextColor = TyColors.TextPrimary,
                            unfocusedTextColor = TyColors.TextPrimary,
                        ),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("0755", "0644", "0600", "0777").forEach { preset ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0x339FB4FF),
                                modifier = Modifier.clickable { mode = preset },
                            ) {
                                Text(preset, color = TyColors.AccentSilver, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val res = RootFsOps.runCmd("chmod $mode ${entry.fullPath.shQuote()}")
                            toast(if (res.isSuccess) "chmod $mode OK" else "chmod failed")
                            chmodTarget = null
                            refreshBoth()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD93F87), contentColor = Color.White),
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { chmodTarget = null }) { Text("Cancel", color = TyColors.TextSecondary) }
            },
        )
    }

    // Delete Confirm Dialog
    deleteTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = Color(0xF50B0B15),
            titleContentColor = TyColors.TextPrimary,
            textContentColor = TyColors.TextSecondary,
            title = { Text("Delete ${if (entry.isDir) "Folder" else "File"}?", fontWeight = FontWeight.Bold) },
            text = { Text(entry.fullPath, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val res = RootFsOps.runCmd("rm -rf ${entry.fullPath.shQuote()}")
                            toast(if (res.isSuccess) "Deleted" else "Delete failed")
                            deleteTarget = null
                            refreshBoth()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TyColors.AccentRed, contentColor = Color.White),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel", color = TyColors.TextSecondary) }
            },
        )
    }

    // Create File / Folder Dialog
    createMode?.let { mode ->
        var name by remember(mode) { mutableStateOf("") }
        val targetDir = if (activePane == 0) leftPath else rightPath
        AlertDialog(
            onDismissRequest = { createMode = null },
            containerColor = Color(0xF50B0B15),
            titleContentColor = TyColors.TextPrimary,
            title = { Text(if (mode == "dir") "New Folder" else "New File", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("In: $targetDir", color = TyColors.TextMuted, fontSize = 11.sp)
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        label = { Text("Name") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TyColors.AccentGlow,
                            unfocusedBorderColor = TyColors.GlassBorder,
                            focusedTextColor = TyColors.TextPrimary,
                            unfocusedTextColor = TyColors.TextPrimary,
                        ),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isNotEmpty() && !trimmed.contains('/')) {
                            scope.launch {
                                val p = joinPath(targetDir, trimmed)
                                val cmd = if (mode == "dir") "mkdir -p ${p.shQuote()}" else "touch ${p.shQuote()}"
                                val res = RootFsOps.runCmd(cmd)
                                toast(if (res.isSuccess) "Created $trimmed" else "Create failed")
                                createMode = null
                                refreshBoth()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD93F87), contentColor = Color.White),
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { createMode = null }) { Text("Cancel", color = TyColors.TextSecondary) }
            },
        )
    }

    // Script Execution Console Dialog
    execTitle?.let { title ->
        val scrollState = rememberScrollState()
        LaunchedEffect(execOutput) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
        AlertDialog(
            onDismissRequest = { if (!execRunning) execTitle = null },
            containerColor = Color(0xF50B0E14),
            titleContentColor = TyColors.TextPrimary,
            textContentColor = TyColors.TextSecondary,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Terminal, contentDescription = null, tint = TyColors.AccentGreen, modifier = Modifier.size(18.dp))
                    Column {
                        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = when {
                                execRunning -> "Running as root…"
                                execExitCode != null -> "Finished (exit code $execExitCode)"
                                else -> "Ready"
                            },
                            fontSize = 11.sp,
                            color = when {
                                execRunning -> TyColors.AccentAmber
                                execExitCode == 0 -> TyColors.AccentGreen
                                else -> TyColors.AccentRed
                            },
                        )
                    }
                }
            },
            text = {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 360.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF05070A),
                    border = BorderStroke(1.dp, TyColors.GlassBorder),
                ) {
                    Text(
                        text = execOutput.ifEmpty { "Waiting for output…" },
                        color = Color(0xFFB5FFA0),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier
                            .padding(10.dp)
                            .verticalScroll(scrollState),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Script Output", execOutput))
                        toast("Output copied")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2937), contentColor = Color.White),
                ) { Text("Copy") }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!execRunning) execTitle = null },
                    enabled = !execRunning,
                ) { Text(if (execRunning) "Running…" else "Close", color = TyColors.TextSecondary) }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilePane(
    modifier: Modifier = Modifier,
    title: String,
    path: String,
    otherDir: String,
    isActive: Boolean,
    refreshTick: Int,
    onActivate: () -> Unit,
    onPathChange: (String) -> Unit,
    onCopyToOther: (RootFileEntry) -> Unit,
    onMoveToOther: (RootFileEntry) -> Unit,
    onRename: (RootFileEntry) -> Unit,
    onChmod: (RootFileEntry) -> Unit,
    onDelete: (RootFileEntry) -> Unit,
    onEditFile: (RootFileEntry) -> Unit,
    onExecute: (RootFileEntry) -> Unit,
    onMoveTmpExecute: (RootFileEntry) -> Unit,
) {
    val context = LocalContext.current
    var entries by remember { mutableStateOf<List<RootFileEntry>>(emptyList()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    LaunchedEffect(path, refreshTick) {
        isLoading = true
        errorMsg = null
        val res = RootFsOps.listDir(path)
        res.onSuccess { entries = it }.onFailure { errorMsg = it.message }
        isLoading = false
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onActivate),
        shape = RoundedCornerShape(16.dp),
        color = TyColors.GlassSurfaceStrong,
        border = BorderStroke(
            width = if (isActive) 1.2.dp else 0.8.dp,
            color = if (isActive) TyColors.AccentRose.copy(alpha = 0.72f) else TyColors.GlassBorder,
        ),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Pane path bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xAA070712))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = if (isActive) TyColors.AccentRose.copy(alpha = 0.25f) else Color(0x339FB4FF),
                ) {
                    Text(
                        text = title,
                        color = if (isActive) Color(0xFFFFCBE5) else TyColors.AccentSilver,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                IconButton(
                    onClick = { onPathChange(parentOf(path)) },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Up", tint = TyColors.AccentSilver, modifier = Modifier.size(16.dp))
                }
                Text(
                    text = path,
                    color = TyColors.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            // Quick bookmarks row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                listOf(
                    "/" to "/",
                    "adb" to "/data/adb",
                    "modules" to "/data/adb/modules",
                    "tmp" to "/data/local/tmp",
                    "data" to "/data",
                    "sdcard" to "/storage/emulated/0",
                    "Download" to "/storage/emulated/0/Download",
                ).forEach { (label, target) ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (path == target) TyColors.AccentGlow.copy(alpha = 0.28f) else Color(0x22FFFFFF),
                        modifier = Modifier.clickable { onPathChange(target) },
                    ) {
                        Text(
                            text = label,
                            color = if (path == target) TyColors.TextPrimary else TyColors.TextSecondary,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            HorizontalDivider(color = TyColors.Divider, thickness = 0.6.dp)

            when {
                errorMsg != null -> {
                    Box(modifier = Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
                        Text(errorMsg ?: "", color = TyColors.AccentRed, fontSize = 12.sp)
                    }
                }
                isLoading && entries.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Loading…", color = TyColors.TextMuted, fontSize = 12.sp)
                    }
                }
                entries.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Empty folder", color = TyColors.TextMuted, fontSize = 12.sp)
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        items(entries, key = { it.fullPath }) { entry ->
                            var menuExpanded by remember { mutableStateOf(false) }
                            Box {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = {
                                                onActivate()
                                                if (entry.isDir) {
                                                    onPathChange(entry.fullPath)
                                                } else if (isTextLike(entry.name)) {
                                                    onEditFile(entry)
                                                } else {
                                                    menuExpanded = true
                                                }
                                            },
                                            onLongClick = {
                                                onActivate()
                                                menuExpanded = true
                                            },
                                        )
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = when {
                                            entry.isSymlink -> Icons.Rounded.Link
                                            entry.isDir -> Icons.Rounded.Folder
                                            isTextLike(entry.name) -> Icons.Rounded.Code
                                            else -> Icons.Rounded.Description
                                        },
                                        contentDescription = null,
                                        tint = when {
                                            entry.isDir -> TyColors.AccentAmber
                                            entry.isSymlink -> TyColors.AccentGlow
                                            else -> TyColors.AccentSilver
                                        },
                                        modifier = Modifier.size(19.dp),
                                    )
                                    Spacer(Modifier.width(9.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.name,
                                            color = TyColors.TextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = if (entry.isDir) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = buildString {
                                                append(entry.perms)
                                                if (!entry.isDir) {
                                                    append(" · ")
                                                    append(formatFileSize(entry.sizeBytes))
                                                }
                                                if (entry.modDate.isNotBlank()) {
                                                    append(" · ")
                                                    append(entry.modDate)
                                                }
                                            },
                                            color = TyColors.TextMuted,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(
                                        onClick = { onActivate(); menuExpanded = true },
                                        modifier = Modifier.size(26.dp),
                                    ) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "Options", tint = TyColors.TextMuted, modifier = Modifier.size(16.dp))
                                    }
                                }

                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                    modifier = Modifier.background(Color(0xFF141425)),
                                ) {
                                    if (!entry.isDir && isShellScript(entry.name)) {
                                        DropdownMenuItem(
                                            text = { Text("Execute (.sh)", color = TyColors.AccentGreen, fontSize = 12.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, tint = TyColors.AccentGreen) },
                                            onClick = { menuExpanded = false; onExecute(entry) },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Move to /data/local/tmp & Run", color = TyColors.AccentAmber, fontSize = 12.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.Terminal, null, tint = TyColors.AccentAmber) },
                                            onClick = { menuExpanded = false; onMoveTmpExecute(entry) },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Copy/Replace → $otherDir", color = TyColors.TextPrimary, fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, tint = TyColors.AccentGlow) },
                                        onClick = { menuExpanded = false; onCopyToOther(entry) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Move → $otherDir", color = TyColors.TextPrimary, fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.DriveFileMove, null, tint = TyColors.AccentSilver) },
                                        onClick = { menuExpanded = false; onMoveToOther(entry) },
                                    )
                                    if (!entry.isDir) {
                                        DropdownMenuItem(
                                            text = { Text("Edit / View", color = TyColors.TextPrimary, fontSize = 12.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.Code, null, tint = TyColors.AccentGreen) },
                                            onClick = { menuExpanded = false; onEditFile(entry) },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Rename", color = TyColors.TextPrimary, fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null, tint = TyColors.AccentAmber) },
                                        onClick = { menuExpanded = false; onRename(entry) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Permissions (chmod)", color = TyColors.TextPrimary, fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.Security, null, tint = TyColors.AccentGlow) },
                                        onClick = { menuExpanded = false; onChmod(entry) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Copy Path", color = TyColors.TextPrimary, fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, tint = TyColors.TextSecondary) },
                                        onClick = {
                                            menuExpanded = false
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("Path", entry.fullPath))
                                            Toast.makeText(context, "Copied path", Toast.LENGTH_SHORT).show()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete", color = TyColors.AccentRed, fontSize = 12.sp) },
                                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = TyColors.AccentRed) },
                                        onClick = { menuExpanded = false; onDelete(entry) },
                                    )
                                }
                            }
                            HorizontalDivider(color = TyColors.Divider, thickness = 0.4.dp)
                        }
                    }
                }
            }
        }
    }
}
