package me.weishu.kernelsu.ui.util

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.topjohnwu.superuser.ShellUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Manages TycoOn SU Stealth Mode:
 * - Hides/restores the launcher icon via LauncherAlias
 * - Excludes/includes tasks from Recents
 * - Cleans persisted usage stats & recents traces via root
 * - Installs/starts/stops a lightweight KernelSU service.d daemon monitoring
 *   Volume Up hold for 5 continuous seconds to reopen the manager.
 */
object StealthManager {

    private const val PREFS_NAME = "tycoon_stealth"
    private const val KEY_HIDDEN = "manager_hidden"
    private const val LAUNCHER_ALIAS_CLASS = "me.weishu.kernelsu.MainActivityKowsu"
    private const val MAIN_ACTIVITY_CLASS = "me.weishu.kernelsu.ui.MainActivity"
    private const val SERVICE_D_SCRIPT = "/data/adb/service.d/tycoon_volup.sh"
    private const val PID_FILE = "/data/adb/tycoon_volup.pid"

    private fun buildDaemonScript(packageName: String): String = """#!/system/bin/sh
# TycoOn SU - Volume Up 5-second hold trigger daemon
PKG="$packageName"
ACT="$MAIN_ACTIVITY_CLASS"
PID_FILE="$PID_FILE"
FLAG_FILE="/dev/.tycoon_volup_down"
TIMER_PID_FILE="/dev/.tycoon_volup_timer"

# Ensure single instance
if [ -f "${'$'}PID_FILE" ]; then
    OLD_PID="${'$'}(cat "${'$'}PID_FILE" 2>/dev/null)"
    if [ -n "${'$'}OLD_PID" ] && kill -0 "${'$'}OLD_PID" 2>/dev/null; then
        kill "${'$'}OLD_PID" 2>/dev/null
    fi
fi
echo "${'$'}${'$'}" > "${'$'}PID_FILE"

cancel_timer() {
    rm -f "${'$'}FLAG_FILE"
    if [ -f "${'$'}TIMER_PID_FILE" ]; then
        TP="${'$'}(cat "${'$'}TIMER_PID_FILE" 2>/dev/null)"
        [ -n "${'$'}TP" ] && kill "${'$'}TP" 2>/dev/null
        rm -f "${'$'}TIMER_PID_FILE"
    fi
}

launch_manager() {
    cmd vibrator vibrate 80 2>/dev/null || echo 80 > /sys/class/timed_output/vibrator/enable 2>/dev/null
    am start --user 0 -a android.intent.action.MAIN -f 0x10000000 -n "${'$'}PKG/${'$'}ACT" >/dev/null 2>&1
}

trap 'cancel_timer; rm -f "${'$'}PID_FILE"; exit 0' INT TERM EXIT

# Wait until Android input subsystem is ready after boot
while [ ! -d /dev/input ]; do
    sleep 2
done

# Monitor KEY_VOLUMEUP across all input devices
getevent -l 2>/dev/null | while IFS= read -r line; do
    case "${'$'}line" in
        *KEY_VOLUMEUP*DOWN*)
            if [ ! -f "${'$'}FLAG_FILE" ]; then
                touch "${'$'}FLAG_FILE"
                (
                    sleep 5
                    if [ -f "${'$'}FLAG_FILE" ]; then
                        rm -f "${'$'}FLAG_FILE"
                        launch_manager
                    fi
                ) &
                echo "${'$'}!" > "${'$'}TIMER_PID_FILE"
            fi
            ;;
        *KEY_VOLUMEUP*UP*)
            cancel_timer
            ;;
    esac
done
"""

    fun isManagerHidden(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val alias = ComponentName(context, LAUNCHER_ALIAS_CLASS)
        val state = runCatching {
            context.packageManager.getComponentEnabledSetting(alias)
        }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        return state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED || prefs.getBoolean(KEY_HIDDEN, false)
    }

    fun applyExcludeFromRecents(activity: Activity, exclude: Boolean) {
        runCatching {
            val am = activity.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
            am.appTasks.forEach { task ->
                task.setExcludeFromRecents(exclude)
            }
        }
    }

    suspend fun setManagerHidden(context: Context, hide: Boolean, activity: Activity? = null): Boolean =
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val alias = ComponentName(context, LAUNCHER_ALIAS_CLASS)
            val newState = if (hide) {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }

            if (hide) {
                // Ensure the Volume Up 5s daemon is installed & running before hiding the icon
                setVolUpDaemonEnabled(context, true)
            }

            val ok = runCatching {
                context.packageManager.setComponentEnabledSetting(
                    alias,
                    newState,
                    PackageManager.DONT_KILL_APP
                )
                true
            }.getOrElse {
                val cmd = if (hide) {
                    "pm disable --user 0 ${context.packageName}/$LAUNCHER_ALIAS_CLASS"
                } else {
                    "pm enable --user 0 ${context.packageName}/$LAUNCHER_ALIAS_CLASS"
                }
                ShellUtils.fastCmdResult(getRootShell(), cmd)
            }

            if (ok) {
                prefs.edit().putBoolean(KEY_HIDDEN, hide).apply()
                activity?.let { act ->
                    withContext(Dispatchers.Main) {
                        applyExcludeFromRecents(act, hide)
                    }
                }
                if (hide) {
                    cleanUsageAndRecentsTraces(context)
                }
            }
            ok
        }

    suspend fun isVolUpDaemonInstalled(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            ShellUtils.fastCmdResult(getRootShell(), "test -f $SERVICE_D_SCRIPT")
        }.getOrDefault(false)
    }

    suspend fun isVolUpDaemonRunning(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            ShellUtils.fastCmdResult(
                getRootShell(),
                "test -f $PID_FILE && kill -0 $(cat $PID_FILE 2>/dev/null) 2>/dev/null"
            )
        }.getOrDefault(false)
    }

    suspend fun setVolUpDaemonEnabled(context: Context, enabled: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val shell = getRootShell()
                if (enabled) {
                    val script = buildDaemonScript(context.packageName)
                    val encoded = android.util.Base64.encodeToString(
                        script.toByteArray(Charsets.UTF_8),
                        android.util.Base64.NO_WRAP
                    )
                    val installCmd = """
                        mkdir -p /data/adb/service.d
                        echo '$encoded' | base64 -d > $SERVICE_D_SCRIPT
                        chmod 755 $SERVICE_D_SCRIPT
                        if [ -f $PID_FILE ]; then
                            kill $(cat $PID_FILE 2>/dev/null) 2>/dev/null || true
                        fi
                        nohup sh $SERVICE_D_SCRIPT >/dev/null 2>&1 </dev/null &
                    """.trimIndent()
                    ShellUtils.fastCmdResult(shell, installCmd)
                } else {
                    val stopCmd = """
                        if [ -f $PID_FILE ]; then
                            kill $(cat $PID_FILE 2>/dev/null) 2>/dev/null || true
                            rm -f $PID_FILE
                        fi
                        rm -f /dev/.tycoon_volup_down /dev/.tycoon_volup_timer $SERVICE_D_SCRIPT
                    """.trimIndent()
                    ShellUtils.fastCmdResult(shell, stopCmd)
                }
            }.getOrDefault(false)
        }

    suspend fun cleanUsageAndRecentsTraces(context: Context): Boolean =
        withContext(Dispatchers.IO) {
            val pkg = context.packageName
            runCatching {
                val cmd = """
                    rm -rf /data/system/usagestats/* /data/system_ce/0/usagestats/* /data/system_de/0/usagestats/* 2>/dev/null || true
                    for f in /data/system_ce/0/recent_tasks/*.xml; do
                        [ -f "${'$'}f" ] && grep -q "$pkg" "${'$'}f" && rm -f "${'$'}f"
                    done 2>/dev/null || true
                    rm -rf /data/data/$pkg/cache/* 2>/dev/null || true
                    true
                """.trimIndent()
                ShellUtils.fastCmdResult(getRootShell(), cmd)
            }.getOrDefault(false)
        }
}
