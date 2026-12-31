package me.weishu.kernelsu.ui.util

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.weishu.kernelsu.R
import me.weishu.kernelsu.ui.screen.home.TyColors
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

private val ANSI_REGEX = Regex("\\u001B\\[[;?0-9]*[ -/]*[@-~]")

private fun stripAnsi(line: String): String = ANSI_REGEX.replace(line, "")

object BuiltinScriptRunner {
    private const val ASSET_NAME = "tycoOn.sh"

    fun extractScript(context: Context): File {
        val target = File(context.filesDir, ASSET_NAME)
        context.assets.open(ASSET_NAME).use { input ->
            target.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        target.setExecutable(true, false)
        target.setReadable(true, false)
        return target
    }

    fun startInteractiveRootProcess(context: Context): Pair<Process, OutputStreamWriter> {
        val scriptFile = extractScript(context)
        val ksudPath = context.applicationInfo.nativeLibraryDir + File.separator + "libksud.so"
        val cmd = if (File(ksudPath).exists()) {
            listOf(ksudPath, "debug", "su")
        } else {
            listOf("su")
        }
        val proc = ProcessBuilder(cmd)
            .redirectErrorStream(true)
            .start()
        val writer = OutputStreamWriter(proc.outputStream, Charsets.UTF_8)
        writer.write("sh '${scriptFile.absolutePath}'; exit\n")
        writer.flush()
        return proc to writer
    }
}

@Composable
fun TycoOnScriptCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showConfirm by remember { mutableStateOf(false) }
    var showConsole by remember { mutableStateOf(false) }
    var outputText by remember { mutableStateOf("") }
    var isRunning by remember { mutableStateOf(false) }
    var isWaitingInput by remember { mutableStateOf(false) }
    var exitCode by remember { mutableStateOf<Int?>(null) }
    var activeProcess by remember { mutableStateOf<Process?>(null) }
    var activeWriter by remember { mutableStateOf<OutputStreamWriter?>(null) }

    fun killActiveProcess() {
        runCatching { activeWriter?.close() }
        runCatching { activeProcess?.destroyForcibly() }
        activeWriter = null
        activeProcess = null
        isRunning = false
        isWaitingInput = false
    }

    DisposableEffect(Unit) {
        onDispose {
            if (isRunning) {
                killActiveProcess()
            }
        }
    }

    fun startScript() {
        showConfirm = false
        showConsole = true
        outputText = ""
        exitCode = null
        isRunning = true
        isWaitingInput = false

        scope.launch(Dispatchers.IO) {
            try {
                val (proc, writer) = BuiltinScriptRunner.startInteractiveRootProcess(context)
                activeProcess = proc
                activeWriter = writer
                val reader = BufferedReader(InputStreamReader(proc.inputStream))
                val buf = CharArray(256)
                var readCount: Int
                val sb = StringBuilder()
                while (reader.read(buf).also { readCount = it } != -1) {
                    val chunk = stripAnsi(String(buf, 0, readCount))
                    sb.append(chunk)
                    val snapshot = sb.toString()
                    val waiting = snapshot.contains("Enter") || snapshot.contains("wanna go high")
                    withContext(Dispatchers.Main) {
                        outputText = snapshot
                        if (waiting) {
                            isWaitingInput = true
                        }
                    }
                }
                val code = proc.waitFor()
                withContext(Dispatchers.Main) {
                    exitCode = code
                    isRunning = false
                    isWaitingInput = false
                    activeWriter = null
                    activeProcess = null
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) {
                    outputText += "\n[Error] ${t.message ?: t::class.java.simpleName}\n"
                    exitCode = -1
                    isRunning = false
                    isWaitingInput = false
                    activeWriter = null
                    activeProcess = null
                }
            }
        }
    }

    fun sendEnterToProcess() {
        val writer = activeWriter ?: return
        isWaitingInput = false
        scope.launch(Dispatchers.IO) {
            runCatching {
                writer.write("\n")
                writer.write("exit\n")
                writer.flush()
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable { showConfirm = true },
        shape = RoundedCornerShape(22.dp),
        color = TyColors.GlassSurfaceStrong,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    TyColors.AccentRose.copy(alpha = 0.65f),
                    TyColors.AccentGlow.copy(alpha = 0.45f),
                )
            )
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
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
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(TyColors.AccentRose.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = TyColors.AccentRose,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.builtin_script_title),
                                color = TyColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = TyColors.AccentGlow.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, TyColors.AccentGlow.copy(alpha = 0.5f)),
                            ) {
                                Text(
                                    text = stringResource(R.string.builtin_script_badge),
                                    color = TyColors.AccentSilver,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Text(
                            text = "tycoOn.sh · Built-in Module Script",
                            color = TyColors.TextMuted,
                            fontSize = 11.sp,
                        )
                    }
                }
                Button(
                    onClick = { showConfirm = true },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFD93F87),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.builtin_script_run),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Text(
                text = stringResource(R.string.builtin_script_desc),
                color = TyColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            containerColor = Color(0xF00E0E1A),
            titleContentColor = TyColors.TextPrimary,
            textContentColor = TyColors.TextSecondary,
            title = {
                Text(
                    text = stringResource(R.string.builtin_script_confirm_title),
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(text = stringResource(R.string.builtin_script_confirm_msg), fontSize = 13.sp, lineHeight = 19.sp)
            },
            confirmButton = {
                Button(
                    onClick = { startScript() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFD93F87),
                        contentColor = Color.White,
                    ),
                ) {
                    Text(stringResource(R.string.builtin_script_run))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) {
                    Text(stringResource(android.R.string.cancel), color = TyColors.TextSecondary)
                }
            },
        )
    }

    if (showConsole) {
        val scrollState = rememberScrollState()
        LaunchedEffect(outputText) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
        AlertDialog(
            onDismissRequest = {
                if (!isRunning || isWaitingInput) {
                    killActiveProcess()
                    showConsole = false
                }
            },
            containerColor = Color(0xF5090912),
            titleContentColor = TyColors.TextPrimary,
            textContentColor = TyColors.TextSecondary,
            title = {
                Text(
                    text = when {
                        isWaitingInput -> "tycoOn.sh — Waiting"
                        isRunning -> stringResource(R.string.builtin_script_running)
                        exitCode != null -> stringResource(R.string.builtin_script_finished, exitCode ?: 0)
                        else -> stringResource(R.string.builtin_script_title)
                    },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 320.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF04040A),
                        border = BorderStroke(1.dp, TyColors.GlassBorder),
                    ) {
                        Text(
                            text = outputText.ifEmpty { "Starting root shell…" },
                            color = Color(0xFF8FFFA8),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier
                                .padding(12.dp)
                                .verticalScroll(scrollState),
                        )
                    }
                    if (isWaitingInput) {
                        Text(
                            text = stringResource(R.string.builtin_script_waiting),
                            color = TyColors.AccentAmber,
                            fontSize = 12.sp,
                        )
                    }
                }
            },
            confirmButton = {
                if (isWaitingInput) {
                    Button(
                        onClick = { sendEnterToProcess() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFD93F87),
                            contentColor = Color.White,
                        ),
                    ) {
                        Text(stringResource(R.string.builtin_script_restart_zygote))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        killActiveProcess()
                        showConsole = false
                    }
                ) {
                    Text(
                        text = stringResource(R.string.builtin_script_close),
                        color = TyColors.TextSecondary,
                    )
                }
            },
        )
    }
}
