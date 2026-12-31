package me.weishu.kernelsu.ui.util

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.weishu.kernelsu.BuildConfig
import me.weishu.kernelsu.Natives
import me.weishu.kernelsu.ksuApp
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

sealed class LicenseResult {
    data class Active(val keyCode: String, val expiresAt: Long, val command: String) : LicenseResult()
    data class Blocked(val status: String, val message: String) : LicenseResult()
    data class Error(val message: String) : LicenseResult()
}

object LicenseManager {
    private const val PREFS_NAME = "tycoon_license_gate"
    private const val KEY_SAVED_CODE = "license_key"
    private const val KEY_LAST_HWID = "bound_hwid"
    private const val KEY_LAST_VERIFIED_MS = "last_verified_ms"
    private const val KEY_EXPIRES_AT = "expires_at"

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val secureRandom = SecureRandom()

    val isConfigured: Boolean
        get() = BuildConfig.LICENSE_API_URL.startsWith("https://") &&
                BuildConfig.LICENSE_PUBLIC_KEY_B64.isNotBlank()

    @SuppressLint("HardwareIds")
    fun getHardwareId(context: Context): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()

        val raw = listOf(
            androidId,
            Build.BOARD,
            Build.HARDWARE,
            Build.DEVICE,
            Build.MANUFACTURER,
            Build.BRAND,
            Build.MODEL,
        ).joinToString("|")

        val digest = MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02X".format(it) }
        return "TY-${hex.substring(0, 4)}-${hex.substring(4, 8)}-${hex.substring(8, 12)}"
    }

    fun getSavedKey(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SAVED_CODE, "")
            .orEmpty()

    fun hasSavedActivation(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = prefs.getString(KEY_SAVED_CODE, "").orEmpty()
        val hwid = prefs.getString(KEY_LAST_HWID, "").orEmpty()
        val exp = prefs.getLong(KEY_EXPIRES_AT, 0L)
        if (key.isBlank() || hwid != getHardwareId(context)) return false
        if (exp > 0L && System.currentTimeMillis() > exp) return false
        return true
    }

    fun clearActivation(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }

    private fun saveActivation(context: Context, keyCode: String, hwid: String, expiresAt: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SAVED_CODE, keyCode)
            .putString(KEY_LAST_HWID, hwid)
            .putLong(KEY_EXPIRES_AT, expiresAt)
            .putLong(KEY_LAST_VERIFIED_MS, System.currentTimeMillis())
            .apply()
    }

    /**
     * Checks APK signing certificate SHA-256 against BuildConfig.EXPECTED_CERT_SHA256
     * when configured by CI so repacked/cracked APKs refuse to pass the gate.
     */
    fun verifyApkIntegrity(context: Context): Boolean {
        val expected = BuildConfig.EXPECTED_CERT_SHA256.trim().lowercase()
        if (expected.isEmpty()) return true
        return runCatching {
            val pm = context.packageManager
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val sigs = info.signingInfo?.apkContentsSigners ?: return false
            val md = MessageDigest.getInstance("SHA-256")
            sigs.any { sig ->
                val hex = md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
                hex == expected
            }
        }.getOrDefault(false)
    }

    private fun generateNonce(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun verifyEcdsaSignature(canonical: String, signatureB64: String): Boolean {
        return runCatching {
            val pubBytes = Base64.decode(BuildConfig.LICENSE_PUBLIC_KEY_B64, Base64.DEFAULT)
            val keySpec = X509EncodedKeySpec(pubBytes)
            val pubKey = KeyFactory.getInstance("EC").generatePublic(keySpec)
            val sigBytes = Base64.decode(signatureB64, Base64.DEFAULT)
            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(pubKey)
            verifier.update(canonical.toByteArray(Charsets.UTF_8))
            verifier.verify(sigBytes)
        }.getOrDefault(false)
    }

    private suspend fun callEndpoint(context: Context, endpoint: String, keyInput: String): LicenseResult =
        withContext(Dispatchers.IO) {
            if (!verifyApkIntegrity(context)) {
                return@withContext LicenseResult.Blocked("tampered", "Modified APK signature detected.")
            }
            if (!isConfigured) {
                return@withContext LicenseResult.Error("License server URL is not configured in this build.")
            }

            val hwid = getHardwareId(context)
            val keyCode = keyInput.trim().uppercase()
            val nonce = generateNonce()

            if (keyCode.isEmpty()) {
                return@withContext LicenseResult.Error("Please enter your license key.")
            }

            val ksuVer = runCatching { Natives.version.toString() }.getOrDefault("none")
            val bodyJson = JSONObject().apply {
                put("keyCode", keyCode)
                put("hwid", hwid)
                put("nonce", nonce)
                put("model", Build.MODEL)
                put("manufacturer", Build.MANUFACTURER)
                put("androidVersion", Build.VERSION.RELEASE)
                put("appVersion", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                put("ksuVersion", ksuVer)
            }

            val url = "${BuildConfig.LICENSE_API_URL}$endpoint"
            val request = Request.Builder()
                .url(url)
                .post(bodyJson.toString().toRequestBody(JSON_MEDIA))
                .build()

            try {
                ksuApp.updateHttpClient.newCall(request).execute().use { response ->
                    val rawText = response.body.string()
                    val json = runCatching { JSONObject(rawText) }.getOrNull()
                        ?: return@withContext LicenseResult.Error("Invalid server response (${response.code})")

                    val status = json.optString("status", "")
                    val respHwid = json.optString("hwid", "")
                    val respKey = json.optString("keyCode", "")
                    val command = json.optString("command", "none")
                    val expiresAt = json.optLong("expiresAt", 0L)
                    val respNonce = json.optString("nonce", "")
                    val serverTime = json.optLong("serverTime", 0L)
                    val signature = json.optString("signature", "")
                    val message = json.optString("message", status)

                    if (respNonce != nonce || respHwid != hwid || signature.isBlank()) {
                        return@withContext LicenseResult.Error("Security verification failed (nonce/HWID mismatch).")
                    }

                    val canonical = listOf(
                        status,
                        respHwid,
                        respKey,
                        command,
                        expiresAt.toString(),
                        respNonce,
                        serverTime.toString(),
                    ).joinToString("|")

                    if (!verifyEcdsaSignature(canonical, signature)) {
                        return@withContext LicenseResult.Error("Invalid server signature! Request rejected.")
                    }

                    // Execute remote reboot command immediately if queued by admin
                    if (command == "reboot" || command == "soft_reboot") {
                        val reason = if (command == "soft_reboot") "soft_reboot" else ""
                        runCatching { reboot(reason) }
                    }

                    if (status == "active" && response.isSuccessful) {
                        saveActivation(context, respKey, hwid, expiresAt)
                        LicenseResult.Active(respKey, expiresAt, command)
                    } else {
                        if (status == "revoked" || status == "expired" || status == "invalid") {
                            clearActivation(context)
                        }
                        LicenseResult.Blocked(status, message.ifBlank { "Access denied ($status)" })
                    }
                }
            } catch (t: Throwable) {
                LicenseResult.Error("Network error: ${t.message ?: "Unable to reach server"}")
            }
        }

    suspend fun activate(context: Context, keyCode: String): LicenseResult =
        callEndpoint(context, "/api/activate", keyCode)

    suspend fun heartbeat(context: Context): LicenseResult {
        val key = getSavedKey(context)
        if (key.isBlank()) return LicenseResult.Blocked("missing", "No license key found.")
        return callEndpoint(context, "/api/heartbeat", key)
    }
}
