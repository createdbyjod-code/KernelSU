package me.weishu.kernelsu.ui.screen.tools

import android.content.Context
import android.util.Base64
import com.topjohnwu.superuser.ShellUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.weishu.kernelsu.ui.util.getRootShell

enum class FpsProfile(
    val id: String,
    val label: String,
    val manufacturer: String,
    val model: String,
) {
    OFF("off", "Off", "", ""),
    FPS_120("120", "120 FPS", "realme", "RMX5061"),
    FPS_144("144", "144 FPS", "INFINIX", "Infinix X6891"),
}

data class ToolsConfig(
    val fpsProfile: FpsProfile = FpsProfile.OFF,
    val crashEnabled: Boolean = false,
    val crashPkg: String = "",
    val crashMsg: String = "App keeps stopping.",
    val crashDelaySec: Int = 0,
    val blockEnabled: Boolean = false,
    val blockPkg: String = "",
    val blockMsg: String = "There was a problem while parsing the package.",
    val blackEnabled: Boolean = false,
    val blackPkg: String = "",
    val daemonRunning: Boolean = false,
)

object TycoOnToolsManager {

    const val AUTHOR = "TycoOn 37"
    const val ORG = "Ty.builds"

    private const val PREFS_NAME = "tycoon_tools_prefs"
    private const val FPS_MODULE_DIR = "/data/adb/modules/tycoon_fps"
    private const val FPS_ORIG_PROPS = "$FPS_MODULE_DIR/orig.prop"
    private const val TOOLS_MODULE_DIR = "/data/adb/modules/tycoon_tools"
    private const val TOOLS_CFG = "$TOOLS_MODULE_DIR/config.sh"
    private const val SERVICE_SCRIPT = "/data/adb/service.d/tycoon_tools.sh"
    private const val PID_FILE = "/data/adb/tycoon_tools.pid"
    private const val LOG_FILE = "/data/adb/ksu/log/tycoon_tools.log"

    private val PKG_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

    val CRASH_PRESETS = listOf(
        "App keeps stopping.",
        "There was a problem while parsing the package.",
        "App isn't compatible with your device.",
        "App blocked due to security policy.",
    )

    val INSTALLER_PRESETS = listOf(
        "There was a problem while parsing the package.",
        "App isn't compatible with your device.",
        "App not installed.",
        "Package conflicts with an existing package.",
    )

    fun isValidPackage(pkg: String): Boolean = PKG_REGEX.matches(pkg.trim())

    private fun String.shEsc(): String =
        replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("$", "\\$")
            .replace("`", "\\`")

    private fun String.b64(): String =
        Base64.encodeToString(toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

    fun loadPrefs(context: Context): ToolsConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val fpsId = p.getString("fps_profile", "off") ?: "off"
        return ToolsConfig(
            fpsProfile = FpsProfile.entries.firstOrNull { it.id == fpsId } ?: FpsProfile.OFF,
            crashEnabled = p.getBoolean("crash_enabled", false),
            crashPkg = p.getString("crash_pkg", "").orEmpty(),
            crashMsg = p.getString("crash_msg", CRASH_PRESETS.first()).orEmpty(),
            crashDelaySec = p.getInt("crash_delay", 0),
            blockEnabled = p.getBoolean("block_enabled", false),
            blockPkg = p.getString("block_pkg", "").orEmpty(),
            blockMsg = p.getString("block_msg", INSTALLER_PRESETS.first()).orEmpty(),
            blackEnabled = p.getBoolean("black_enabled", false),
            blackPkg = p.getString("black_pkg", "").orEmpty(),
        )
    }

    private fun savePrefs(context: Context, cfg: ToolsConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("fps_profile", cfg.fpsProfile.id)
            .putBoolean("crash_enabled", cfg.crashEnabled)
            .putString("crash_pkg", cfg.crashPkg)
            .putString("crash_msg", cfg.crashMsg)
            .putInt("crash_delay", cfg.crashDelaySec)
            .putBoolean("block_enabled", cfg.blockEnabled)
            .putString("block_pkg", cfg.blockPkg)
            .putString("block_msg", cfg.blockMsg)
            .putBoolean("black_enabled", cfg.blackEnabled)
            .putString("black_pkg", cfg.blackPkg)
            .apply()
    }

    suspend fun syncStatus(context: Context): ToolsConfig = withContext(Dispatchers.IO) {
        val saved = loadPrefs(context)
        val daemonUp = runCatching {
            ShellUtils.fastCmdResult(
                getRootShell(true),
                "test -f $PID_FILE && kill -0 $(cat $PID_FILE 2>/dev/null) 2>/dev/null"
            )
        }.getOrDefault(false)
        val fpsMode = runCatching {
            ShellUtils.fastCmd(getRootShell(true), "cat $FPS_MODULE_DIR/profile 2>/dev/null").trim()
        }.getOrDefault("")
        val resolvedFps = when (fpsMode) {
            "120" -> FpsProfile.FPS_120
            "144" -> FpsProfile.FPS_144
            "" -> if (saved.fpsProfile != FpsProfile.OFF) FpsProfile.OFF else saved.fpsProfile
            else -> saved.fpsProfile
        }
        saved.copy(fpsProfile = resolvedFps, daemonRunning = daemonUp)
    }

    suspend fun applyFpsProfile(context: Context, profile: FpsProfile): Boolean = withContext(Dispatchers.IO) {
        val ok = runCatching {
            val shell = getRootShell(true)
            if (profile == FpsProfile.OFF) {
                val cmd = """
                    export PATH="/data/adb/ksu/bin:/system/bin:/system/xbin:${'$'}PATH"
                    if [ -f $FPS_ORIG_PROPS ]; then
                        while IFS='=' read -r k v; do
                            [ -n "${'$'}k" ] && [ -n "${'$'}v" ] && resetprop -n "${'$'}k" "${'$'}v" 2>/dev/null || true
                        done < $FPS_ORIG_PROPS
                    fi
                    rm -rf $FPS_MODULE_DIR
                    true
                """.trimIndent()
                ShellUtils.fastCmdResult(shell, cmd)
            } else {
                val moduleProp = """
                    id=tycoon_fps
                    name=TycoOn ${profile.label} Unlocker
                    version=v37
                    versionCode=37
                    author=$AUTHOR
                    description=Free Fire ${profile.label} profile (${profile.manufacturer} ${profile.model}) | Org: $ORG
                """.trimIndent()
                val sysProp = """
                    # Generated by TycoOn 37 ($ORG)
                    ro.product.manufacturer=${profile.manufacturer}
                    ro.product.model=${profile.model}
                    ro.product.odm.model=${profile.model}
                    ro.product.system.model=${profile.model}
                    ro.product.vendor.model=${profile.model}
                """.trimIndent()
                val cmd = """
                    export PATH="/data/adb/ksu/bin:/system/bin:/system/xbin:${'$'}PATH"
                    mkdir -p $FPS_MODULE_DIR
                    if [ ! -f $FPS_ORIG_PROPS ]; then
                        : > $FPS_ORIG_PROPS
                        for p in ro.product.manufacturer ro.product.model ro.product.odm.model ro.product.system.model ro.product.vendor.model; do
                            v="${'$'}(getprop "${'$'}p" 2>/dev/null)"
                            [ -n "${'$'}v" ] && echo "${'$'}p=${'$'}v" >> $FPS_ORIG_PROPS
                        done
                    fi
                    echo '${moduleProp.b64()}' | base64 -d > $FPS_MODULE_DIR/module.prop
                    echo '${sysProp.b64()}' | base64 -d > $FPS_MODULE_DIR/system.prop
                    printf '%s' '${profile.id}' > $FPS_MODULE_DIR/profile
                    chmod 644 $FPS_MODULE_DIR/module.prop $FPS_MODULE_DIR/system.prop $FPS_MODULE_DIR/profile
                    resetprop -n ro.product.manufacturer "${profile.manufacturer}"
                    resetprop -n ro.product.model "${profile.model}"
                    resetprop -n ro.product.odm.model "${profile.model}"
                    resetprop -n ro.product.system.model "${profile.model}"
                    resetprop -n ro.product.vendor.model "${profile.model}"
                    true
                """.trimIndent()
                ShellUtils.fastCmdResult(shell, cmd)
            }
        }.getOrDefault(false)

        if (ok) {
            savePrefs(context, loadPrefs(context).copy(fpsProfile = profile))
        }
        ok
    }

    private fun buildToolsConfig(cfg: ToolsConfig, managerPkg: String): String = """
        MANAGER_PKG="${managerPkg.shEsc()}"
        CRASH_ENABLED="${if (cfg.crashEnabled) 1 else 0}"
        CRASH_PKG="${cfg.crashPkg.trim().shEsc()}"
        CRASH_MSG="${cfg.crashMsg.shEsc()}"
        CRASH_DELAY="${cfg.crashDelaySec.coerceIn(0, 15)}"
        BLOCK_ENABLED="${if (cfg.blockEnabled) 1 else 0}"
        BLOCK_PKG="${cfg.blockPkg.trim().shEsc()}"
        BLOCK_MSG="${cfg.blockMsg.shEsc()}"
        BLACK_ENABLED="${if (cfg.blackEnabled) 1 else 0}"
        BLACK_PKG="${cfg.blackPkg.trim().shEsc()}"
    """.trimIndent()

    private fun buildToolsDaemonScript(): String = """#!/system/bin/sh
# TycoOn 37 / Ty.builds - Fixed App Crasher, Installer Blocker & Black Screen daemon
export PATH="/data/adb/ksu/bin:/system/bin:/system/xbin:/sbin:${'$'}PATH"

M="$TOOLS_MODULE_DIR"
CFG="$TOOLS_CFG"
PID_FILE="$PID_FILE"
LOG="$LOG_FILE"

mkdir -p /data/adb/ksu/log "${'$'}M" 2>/dev/null || true
log() {
    echo "${'$'}(date '+%H:%M:%S' 2>/dev/null) ${'$'}*" >> "${'$'}LOG" 2>/dev/null || true
    chmod 600 "${'$'}LOG" 2>/dev/null || true
}

# Escape app cgroups so daemon survives manager uninstall and background kills
for cg in /acct/cgroup.procs /dev/cg2_bpf/cgroup.procs /sys/fs/cgroup/cgroup.procs /dev/cpuctl/cgroup.procs /dev/stune/cgroup.procs; do
    [ -w "${'$'}cg" ] && echo "${'$'}${'$'}" > "${'$'}cg" 2>/dev/null || true
done

if [ -f "${'$'}PID_FILE" ]; then
    OLD_PID="${'$'}(cat "${'$'}PID_FILE" 2>/dev/null)"
    if [ -n "${'$'}OLD_PID" ] && [ "${'$'}OLD_PID" != "${'$'}${'$'}" ] && kill -0 "${'$'}OLD_PID" 2>/dev/null; then
        kill "${'$'}OLD_PID" 2>/dev/null || true
        sleep 0.2
    fi
fi
echo "${'$'}${'$'}" > "${'$'}PID_FILE"
log "tycoon_tools daemon up pid=${'$'}${'$'}"

show_error_dialog() {
    TARGET_PKG="${'$'}1"
    ERR_MSG="${'$'}2"
    SHOW_NOTIF="${'$'}3"
    DLG_OK=0
    for p in com.google.android.packageinstaller com.android.packageinstaller com.miui.packageinstaller; do
        if pm path "${'$'}p" >/dev/null 2>&1; then
            am start --user 0 -f 0x10000000 \
                -n "${'$'}p/com.android.packageinstaller.InstallFailed" \
                --es android.content.extra.PACKAGE_NAME "${'$'}TARGET_PKG" \
                --ei android.content.extra.INSTALL_STATUS -2 \
                --es android.content.extra.INSTALL_STATUS_MESSAGE "${'$'}ERR_MSG" >/dev/null 2>&1
            if [ ${'$'}? -eq 0 ]; then
                DLG_OK=1
                break
            fi
        fi
    done
    if [ "${'$'}SHOW_NOTIF" = "1" ] || [ "${'$'}DLG_OK" = "0" ]; then
        cmd notification post -t "Package Installer" tycoon_tools "${'$'}ERR_MSG" >/dev/null 2>&1 || true
    fi
    log "popup pkg=${'$'}TARGET_PKG dlg_ok=${'$'}DLG_OK msg=${'$'}ERR_MSG"
}

get_top_fg() {
    OUT="${'$'}(dumpsys activity activities 2>/dev/null | grep -m1 -E 'topResumedActivity|mResumedActivity|ResumedActivity:')"
    if [ -z "${'$'}OUT" ]; then
        OUT="${'$'}(dumpsys window 2>/dev/null | grep -m1 -E 'mCurrentFocus|mFocusedApp')"
    fi
    printf '%s' "${'$'}OUT"
}

CRASH_WAS=0
BLACK_WAS=0
BLOCK_COOLDOWN=0

while [ -f "${'$'}CFG" ]; do
    MANAGER_PKG=""
    CRASH_ENABLED=0; CRASH_PKG=""; CRASH_MSG=""; CRASH_DELAY=0
    BLOCK_ENABLED=0; BLOCK_PKG=""; BLOCK_MSG=""
    BLACK_ENABLED=0; BLACK_PKG=""
    # shellcheck disable=SC1090
    . "${'$'}CFG"

    if [ "${'$'}CRASH_ENABLED" != "1" ] && [ "${'$'}BLOCK_ENABLED" != "1" ] && [ "${'$'}BLACK_ENABLED" != "1" ]; then
        log "no tools enabled, exiting"
        rm -f "${'$'}PID_FILE"
        exit 0
    fi

    FG="${'$'}(get_top_fg)"
    FG_LC="${'$'}(printf '%s' "${'$'}FG" | tr 'A-Z' 'a-z')"

    # 1. Fixed Installer Blocker: removes target immediately if installed & shows Package Installer error
    if [ "${'$'}BLOCK_ENABLED" = "1" ] && [ -n "${'$'}BLOCK_PKG" ]; then
        if [ "${'$'}BLOCK_COOLDOWN" -gt 0 ]; then
            BLOCK_COOLDOWN=${'$'}((BLOCK_COOLDOWN - 1))
        fi
        if pm path "${'$'}BLOCK_PKG" >/dev/null 2>&1; then
            OUT="${'$'}(pm uninstall "${'$'}BLOCK_PKG" 2>&1)"
            case "${'$'}OUT" in
                *Success*)
                    log "blocked install pkg=${'$'}BLOCK_PKG"
                    show_error_dialog "${'$'}BLOCK_PKG" "${'$'}BLOCK_MSG" "0"
                    BLOCK_COOLDOWN=4
                    ;;
                *)
                    pm uninstall --user 0 "${'$'}BLOCK_PKG" >/dev/null 2>&1 || true
                    log "blocked install user0 pkg=${'$'}BLOCK_PKG"
                    show_error_dialog "${'$'}BLOCK_PKG" "${'$'}BLOCK_MSG" "0"
                    BLOCK_COOLDOWN=4
                    ;;
            esac
        else
            case "${'$'}FG_LC" in
                *packageinstaller*|*vending*|*apkinstaller*)
                    if [ "${'$'}BLOCK_COOLDOWN" -eq 0 ]; then
                        # Poll tightly while installer UI is foreground so target disappears immediately
                        t=0
                        while [ "${'$'}t" -lt 10 ]; do
                            if pm path "${'$'}BLOCK_PKG" >/dev/null 2>&1; then
                                pm uninstall "${'$'}BLOCK_PKG" >/dev/null 2>&1 || pm uninstall --user 0 "${'$'}BLOCK_PKG" >/dev/null 2>&1 || true
                                log "tight-blocked pkg=${'$'}BLOCK_PKG"
                                show_error_dialog "${'$'}BLOCK_PKG" "${'$'}BLOCK_MSG" "0"
                                BLOCK_COOLDOWN=4
                                break
                            fi
                            sleep 0.25
                            t=${'$'}((t + 1))
                        done
                    fi
                    ;;
            esac
        fi
    fi

    # 2. Fixed App Crasher: exact match against top resumed activity, am crash + force-stop
    if [ "${'$'}CRASH_ENABLED" = "1" ] && [ -n "${'$'}CRASH_PKG" ]; then
        case "${'$'}FG" in
            *" ${'$'}CRASH_PKG/"*|*"/${'$'}CRASH_PKG/"*)
                if [ "${'$'}CRASH_WAS" = "0" ]; then
                    CRASH_WAS=1
                    if [ "${'$'}CRASH_DELAY" -gt 0 ] 2>/dev/null; then
                        sleep "${'$'}CRASH_DELAY"
                    fi
                    am crash "${'$'}CRASH_PKG" >/dev/null 2>&1 || true
                    sleep 0.2
                    am force-stop "${'$'}CRASH_PKG" >/dev/null 2>&1 || true
                    log "crashed pkg=${'$'}CRASH_PKG"
                    if [ -n "${'$'}CRASH_MSG" ]; then
                        show_error_dialog "${'$'}CRASH_PKG" "${'$'}CRASH_MSG" "1"
                    fi
                fi
                ;;
            *)
                CRASH_WAS=0
                ;;
        esac
    else
        CRASH_WAS=0
    fi

    # 3. Black Screen Module: launches non-FLAG_SECURE pure-black activity (screenshare-visible)
    if [ "${'$'}BLACK_ENABLED" = "1" ] && [ -n "${'$'}BLACK_PKG" ] && [ -n "${'$'}MANAGER_PKG" ]; then
        case "${'$'}FG" in
            *" ${'$'}BLACK_PKG/"*|*"/${'$'}BLACK_PKG/"*)
                if [ "${'$'}BLACK_WAS" = "0" ]; then
                    BLACK_WAS=1
                    if pm path "${'$'}MANAGER_PKG" >/dev/null 2>&1; then
                        am start --user 0 -f 0x10800000 -n "${'$'}MANAGER_PKG/me.weishu.kernelsu.ui.screen.tools.BlackScreenActivity" >/dev/null 2>&1 || true
                        log "black screen engaged pkg=${'$'}BLACK_PKG"
                    else
                        log "black screen skipped: manager ${'$'}MANAGER_PKG is uninstalled"
                    fi
                fi
                ;;
            *"${'$'}MANAGER_PKG/me.weishu.kernelsu.ui.screen.tools.BlackScreenActivity"*)
                BLACK_WAS=1
                ;;
            *)
                BLACK_WAS=0
                ;;
        esac
    else
        BLACK_WAS=0
    fi

    sleep 0.5
done

rm -f "${'$'}PID_FILE"
"""

    suspend fun saveAndApplyTools(context: Context, cfg: ToolsConfig): ToolsConfig = withContext(Dispatchers.IO) {
        val clean = cfg.copy(
            crashPkg = cfg.crashPkg.trim(),
            crashMsg = cfg.crashMsg.trim(),
            blockPkg = cfg.blockPkg.trim(),
            blockMsg = cfg.blockMsg.trim(),
            blackPkg = cfg.blackPkg.trim(),
        )
        savePrefs(context, clean)

        val anyActive = (clean.crashEnabled && clean.crashPkg.isNotEmpty()) ||
            (clean.blockEnabled && clean.blockPkg.isNotEmpty()) ||
            (clean.blackEnabled && clean.blackPkg.isNotEmpty())

        val shell = getRootShell(true)
        if (!anyActive) {
            val stopCmd = """
                if [ -f $PID_FILE ]; then
                    kill $(cat $PID_FILE 2>/dev/null) 2>/dev/null || true
                    rm -f $PID_FILE
                fi
                rm -f $SERVICE_SCRIPT $TOOLS_CFG
                rm -rf $TOOLS_MODULE_DIR
                true
            """.trimIndent()
            runCatching { ShellUtils.fastCmdResult(shell, stopCmd) }
            return@withContext clean.copy(daemonRunning = false)
        }

        val moduleProp = """
            id=tycoon_tools
            name=TycoOn 37 Tools Suite
            version=v37
            versionCode=37
            author=$AUTHOR
            description=App Crasher, Installer Blocker & Black Screen watcher | Org: $ORG
        """.trimIndent()
        val cfgText = buildToolsConfig(clean, context.packageName)
        val daemonScript = buildToolsDaemonScript()

        val cmd = """
            export PATH="/data/adb/ksu/bin:/system/bin:/system/xbin:/sbin:${'$'}PATH"
            mkdir -p $TOOLS_MODULE_DIR /data/adb/service.d /data/adb/ksu/log
            echo '${moduleProp.b64()}' | base64 -d > $TOOLS_MODULE_DIR/module.prop
            echo '${cfgText.b64()}' | base64 -d > $TOOLS_CFG
            echo '${daemonScript.b64()}' | base64 -d > $SERVICE_SCRIPT
            chmod 644 $TOOLS_MODULE_DIR/module.prop $TOOLS_CFG
            chmod 755 $SERVICE_SCRIPT
            if [ -f $PID_FILE ]; then
                kill $(cat $PID_FILE 2>/dev/null) 2>/dev/null || true
                sleep 0.2
            fi
            if command -v setsid >/dev/null 2>&1; then
                setsid /system/bin/sh $SERVICE_SCRIPT >/dev/null 2>&1 </dev/null &
            else
                nohup /system/bin/sh $SERVICE_SCRIPT >/dev/null 2>&1 </dev/null &
            fi
            sleep 0.5
            test -f $PID_FILE && kill -0 $(cat $PID_FILE 2>/dev/null) 2>/dev/null
        """.trimIndent()

        val running = runCatching { ShellUtils.fastCmdResult(shell, cmd) }.getOrDefault(false)
        clean.copy(daemonRunning = running)
    }
}
