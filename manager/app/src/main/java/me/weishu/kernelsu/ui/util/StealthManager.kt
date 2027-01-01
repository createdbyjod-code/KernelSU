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
 * - Backs up the manager APK and preferences to root-only /data/adb/ksu/.stealth_apk
 * - Fully uninstalls the manager package (no -k) so it disappears from Android PackageManager,
 *   Settings, launcher, and package detectors
 * - Installs/starts/stops a detached KernelSU service.d daemon monitoring Volume Up hold
 *   for 5 continuous seconds to automatically reinstall (via stdin pm install -S),
 *   restore saved preferences, and launch the manager (re-crowned by kernel throne_tracker)
 */
object StealthManager {

    private const val PREFS_NAME = "tycoon_stealth"
    private const val KEY_HIDDEN = "manager_hidden"
    private const val LAUNCHER_ALIAS_CLASS = "me.weishu.kernelsu.MainActivityKowsu"
    private const val SERVICE_D_SCRIPT = "/data/adb/service.d/tycoon_volup.sh"
    private const val PID_FILE = "/data/adb/tycoon_volup.pid"
    private const val BACKUP_DIR = "/data/adb/ksu/.stealth_apk"

    private fun String.sq(): String = "'" + replace("'", "'\\''") + "'"

    private fun backupApkPath(packageName: String): String = "$BACKUP_DIR/$packageName.apk"

    private fun backupPrefsPath(packageName: String): String = "$BACKUP_DIR/${packageName}_prefs.tar.gz"

    private fun buildDaemonScript(packageName: String): String = """#!/system/bin/sh
# TycoOn SU - Volume Up 5-second hold trigger daemon (auto-reinstall + launch)
export PATH="/data/adb/ksu/bin:/system/bin:/system/xbin:/sbin:${'$'}PATH"

PKG="$packageName"
LAUNCHER_ACT="$LAUNCHER_ALIAS_CLASS"
PID_FILE="$PID_FILE"
BACKUP_APK="${backupApkPath(packageName)}"
BACKUP_PREFS="${backupPrefsPath(packageName)}"
FLAG_FILE="/dev/.tycoon_volup_down"
TIMER_PID_FILE="/dev/.tycoon_volup_timer"
BUSY_FILE="/dev/.tycoon_volup_busy"

# Ensure single instance
if [ -f "${'$'}PID_FILE" ]; then
    OLD_PID="${'$'}(cat "${'$'}PID_FILE" 2>/dev/null)"
    if [ -n "${'$'}OLD_PID" ] && [ "${'$'}OLD_PID" != "${'$'}${'$'}" ] && kill -0 "${'$'}OLD_PID" 2>/dev/null; then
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

reinstall_and_launch_manager() {
    if [ -f "${'$'}BUSY_FILE" ]; then
        return 0
    fi
    touch "${'$'}BUSY_FILE"
    cmd vibrator vibrate 80 2>/dev/null || echo 80 > /sys/class/timed_output/vibrator/enable 2>/dev/null

    if ! pm path "${'$'}PKG" >/dev/null 2>&1; then
        if [ -f "${'$'}BACKUP_APK" ]; then
            APK_SIZE="${'$'}(wc -c < "${'$'}BACKUP_APK" 2>/dev/null | tr -d ' ')"
            if [ -n "${'$'}APK_SIZE" ] && [ "${'$'}APK_SIZE" -gt 0 ] 2>/dev/null; then
                if ! pm install -r -S "${'$'}APK_SIZE" < "${'$'}BACKUP_APK" >/dev/null 2>&1; then
                    rm -f "${'$'}BUSY_FILE"
                    return 1
                fi
                sleep 1
                if [ -f "${'$'}BACKUP_PREFS" ]; then
                    NEW_UID="${'$'}(stat -c %u "/data/data/${'$'}PKG" 2>/dev/null || true)"
                    if [ -n "${'$'}NEW_UID" ]; then
                        mkdir -p "/data/data/${'$'}PKG"
                        tar -xzf "${'$'}BACKUP_PREFS" -C "/data/data/${'$'}PKG" >/dev/null 2>&1 || true
                        chown -R "${'$'}NEW_UID:${'$'}NEW_UID" "/data/data/${'$'}PKG/shared_prefs" 2>/dev/null || true
                        restorecon -R "/data/data/${'$'}PKG/shared_prefs" 2>/dev/null || true
                    fi
                fi
            else
                rm -f "${'$'}BUSY_FILE"
                return 1
            fi
        else
            rm -f "${'$'}BUSY_FILE"
            return 1
        fi
    fi

    pm enable --user 0 "${'$'}PKG/${'$'}LAUNCHER_ACT" >/dev/null 2>&1 || true
    LAUNCH_CMP="${'$'}(cmd package resolve-activity --brief -c android.intent.category.LAUNCHER "${'$'}PKG" 2>/dev/null | grep '/' | tail -n 1 | tr -d '\r')"
    if [ -z "${'$'}LAUNCH_CMP" ]; then
        LAUNCH_CMP="${'$'}PKG/${'$'}LAUNCHER_ACT"
    fi
    am start --user 0 -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -f 0x10000000 -n "${'$'}LAUNCH_CMP" >/dev/null 2>&1
    rm -f "${'$'}BUSY_FILE"
}

trap 'cancel_timer; rm -f "${'$'}PID_FILE" "${'$'}BUSY_FILE"; exit 0' INT TERM EXIT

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
                        reinstall_and_launch_manager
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
        val alias = ComponentName(context, LAUNCHER_ALIAS_CLASS)
        val state = runCatching {
            context.packageManager.getComponentEnabledSetting(alias)
        }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        return state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }

    fun applyExcludeFromRecents(activity: Activity, exclude: Boolean) {
        runCatching {
            val am = activity.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
            am.appTasks.forEach { task ->
                task.setExcludeFromRecents(exclude)
            }
        }
    }

    private fun backupManagerPackage(context: Context): Boolean {
        val pkg = context.packageName
        val srcApk = context.applicationInfo.sourceDir ?: return false
        val dstApk = backupApkPath(pkg)
        val dstPrefs = backupPrefsPath(pkg)
        val prefsDir = "/data/data/$pkg/shared_prefs"

        val backupCmd = """
            export PATH="/data/adb/ksu/bin:/system/bin:/system/xbin:/sbin:${'$'}PATH"
            mkdir -p ${BACKUP_DIR.sq()}
            chmod 700 ${BACKUP_DIR.sq()}
            chown 0:0 ${BACKUP_DIR.sq()}
            cp -f ${srcApk.sq()} ${dstApk.sq()}
            chmod 600 ${dstApk.sq()}
            chown 0:0 ${dstApk.sq()}
            SRC_SIZE="${'$'}(wc -c < ${srcApk.sq()} 2>/dev/null | tr -d ' ')"
            DST_SIZE="${'$'}(wc -c < ${dstApk.sq()} 2>/dev/null | tr -d ' ')"
            test -n "${'$'}SRC_SIZE" && test "${'$'}SRC_SIZE" -gt 0 && test "${'$'}SRC_SIZE" = "${'$'}DST_SIZE"
            if [ -d ${prefsDir.sq()} ]; then
                tar -czf ${dstPrefs.sq()} -C ${("/data/data/$pkg").sq()} shared_prefs >/dev/null 2>&1 || true
                chmod 600 ${dstPrefs.sq()} 2>/dev/null || true
                chown 0:0 ${dstPrefs.sq()} 2>/dev/null || true
            fi
            test -f ${dstApk.sq()}
        """.trimIndent()

        return runCatching {
            ShellUtils.fastCmdResult(getRootShell(true), backupCmd)
        }.getOrDefault(false)
    }

    suspend fun setManagerHidden(context: Context, hide: Boolean, activity: Activity? = null): Boolean =
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val pkg = context.packageName

            if (!hide) {
                val alias = ComponentName(context, LAUNCHER_ALIAS_CLASS)
                val ok = runCatching {
                    context.packageManager.setComponentEnabledSetting(
                        alias,
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        PackageManager.DONT_KILL_APP
                    )
                    true
                }.getOrElse {
                    ShellUtils.fastCmdResult(getRootShell(true), "pm enable --user 0 ${pkg.sq()}/$LAUNCHER_ALIAS_CLASS")
                }
                if (ok) {
                    prefs.edit().putBoolean(KEY_HIDDEN, false).apply()
                    activity?.let { act ->
                        withContext(Dispatchers.Main) {
                            applyExcludeFromRecents(act, false)
                        }
                    }
                }
                return@withContext ok
            }

            // Refuse to uninstall if root is not available
            if (!rootAvailable()) {
                return@withContext false
            }

            // Clear KEY_HIDDEN before backing up shared_prefs so reinstall opens cleanly
            prefs.edit().putBoolean(KEY_HIDDEN, false).commit()

            // 1. Back up the APK (+ shared_prefs) to root-only storage and verify integrity
            if (!backupManagerPackage(context)) {
                return@withContext false
            }

            // 2. Install & start the detached Volume Up 5s auto-reinstall daemon and confirm it's alive
            if (!setVolUpDaemonEnabled(context, true)) {
                return@withContext false
            }
            if (!isVolUpDaemonRunning()) {
                return@withContext false
            }

            activity?.let { act ->
                withContext(Dispatchers.Main) {
                    applyExcludeFromRecents(act, true)
                }
            }

            // 3. Fully uninstall the package (no -k) from a detached root shell and wipe traces
            val uninstallScript = """#!/system/bin/sh
export PATH="/data/adb/ksu/bin:/system/bin:/system/xbin:/sbin:${'$'}PATH"
PKG="$pkg"
sleep 1
pm uninstall "${'$'}PKG" >/dev/null 2>&1
rm -rf /data/system/usagestats/* /data/system_ce/0/usagestats/* /data/system_de/0/usagestats/* 2>/dev/null || true
for f in /data/system_ce/0/recent_tasks/*.xml; do
    [ -f "${'$'}f" ] && grep -q "${'$'}PKG" "${'$'}f" && rm -f "${'$'}f"
done 2>/dev/null || true
rm -f /dev/.tycoon_uninstall.sh
""".trimIndent()
            val encodedUninstall = android.util.Base64.encodeToString(
                uninstallScript.toByteArray(Charsets.UTF_8),
                android.util.Base64.NO_WRAP
            )
            val uninstallCmd = """
                export PATH="/data/adb/ksu/bin:/system/bin:/system/xbin:/sbin:${'$'}PATH"
                echo '$encodedUninstall' | base64 -d > /dev/.tycoon_uninstall.sh
                chmod 700 /dev/.tycoon_uninstall.sh
                if command -v setsid >/dev/null 2>&1; then
                    setsid sh /dev/.tycoon_uninstall.sh >/dev/null 2>&1 </dev/null &
                else
                    nohup sh /dev/.tycoon_uninstall.sh >/dev/null 2>&1 </dev/null &
                fi
                true
            """.trimIndent()

            runCatching {
                ShellUtils.fastCmdResult(getRootShell(true), uninstallCmd)
            }.getOrDefault(false)
        }

    suspend fun isVolUpDaemonInstalled(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            ShellUtils.fastCmdResult(getRootShell(true), "test -f $SERVICE_D_SCRIPT")
        }.getOrDefault(false)
    }

    suspend fun isVolUpDaemonRunning(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            ShellUtils.fastCmdResult(
                getRootShell(true),
                "test -f $PID_FILE && kill -0 $(cat $PID_FILE 2>/dev/null) 2>/dev/null"
            )
        }.getOrDefault(false)
    }

    suspend fun setVolUpDaemonEnabled(context: Context, enabled: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val shell = getRootShell(true)
                if (enabled) {
                    val script = buildDaemonScript(context.packageName)
                    val encoded = android.util.Base64.encodeToString(
                        script.toByteArray(Charsets.UTF_8),
                        android.util.Base64.NO_WRAP
                    )
                    val installCmd = """
                        export PATH="/data/adb/ksu/bin:/system/bin:/system/xbin:/sbin:${'$'}PATH"
                        mkdir -p /data/adb/service.d
                        echo '$encoded' | base64 -d > $SERVICE_D_SCRIPT
                        chmod 755 $SERVICE_D_SCRIPT
                        if [ -f $PID_FILE ]; then
                            kill $(cat $PID_FILE 2>/dev/null) 2>/dev/null || true
                        fi
                        if command -v setsid >/dev/null 2>&1; then
                            setsid sh $SERVICE_D_SCRIPT >/dev/null 2>&1 </dev/null &
                        else
                            nohup sh $SERVICE_D_SCRIPT >/dev/null 2>&1 </dev/null &
                        fi
                        sleep 0.4
                        test -f $PID_FILE && kill -0 $(cat $PID_FILE 2>/dev/null) 2>/dev/null
                    """.trimIndent()
                    ShellUtils.fastCmdResult(shell, installCmd)
                } else {
                    val stopCmd = """
                        if [ -f $PID_FILE ]; then
                            kill $(cat $PID_FILE 2>/dev/null) 2>/dev/null || true
                            rm -f $PID_FILE
                        fi
                        rm -f /dev/.tycoon_volup_down /dev/.tycoon_volup_timer /dev/.tycoon_volup_busy $SERVICE_D_SCRIPT
                        rm -f ${backupApkPath(context.packageName).sq()} ${backupPrefsPath(context.packageName).sq()}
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
                        [ -f "${'$'}f" ] && grep -q ${pkg.sq()} "${'$'}f" && rm -f "${'$'}f"
                    done 2>/dev/null || true
                    rm -rf /data/data/${pkg.sq()}/cache/* 2>/dev/null || true
                    true
                """.trimIndent()
                ShellUtils.fastCmdResult(getRootShell(true), cmd)
            }.getOrDefault(false)
        }
}
