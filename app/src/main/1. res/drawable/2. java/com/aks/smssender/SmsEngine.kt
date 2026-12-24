package com.aks.smssender

import android.content.Context
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

enum class DispatchMode { SIM_DUAL, ONLINE_TEXTBEE }

data class TextBeeConfig(
    val apiKey: String = BuildConfig.TEXTBEE_API_KEY,
    val deviceId: String = BuildConfig.TEXTBEE_DEVICE_ID,
    val baseUrl: String = BuildConfig.TEXTBEE_BASE_URL
)

class SmsEngine(private val context: Context) {

    fun parseNumbers(rawText: String): List<String> =
        rawText.split(Regex("[,\\n;\\r\\t]+"))
            .map { it.trim().replace(Regex("[^+0-9]"), "") }
            .filter { it.length >= 10 }
            .distinct()

    suspend fun runQueue(
        numbers: List<String>,
        message: String,
        mode: DispatchMode,
        delaySeconds: Long,
        simSwitchEvery: Int = 88,
        textBeeConfig: TextBeeConfig = TextBeeConfig(),
        isStopped: () -> Boolean,
        onStatus: (index: Int, number: String, status: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val subIds = getActiveSubscriptionIds()
        var simCount = 0
        var simIdx = 0

        numbers.forEachIndexed { idx, number ->
            if (isStopped()) {
                onStatus(idx, number, "STOPPED")
                return@withContext
            }

            when (mode) {
                DispatchMode.SIM_DUAL -> {
                    if (simCount > 0 && simCount % simSwitchEvery == 0 && subIds.isNotEmpty()) {
                        simIdx = (simIdx + 1) % subIds.size
                    }
                    val ok = sendViaSim(number, message, subIds.getOrNull(simIdx))
                    simCount++
                    onStatus(idx, number, if (ok) "SENT SIM ${simIdx + 1}" else "FAILED SIM ${simIdx + 1}")
                }
                DispatchMode.ONLINE_TEXTBEE -> {
                    if (textBeeConfig.apiKey.isBlank() || textBeeConfig.deviceId.isBlank()) {
                        onStatus(idx, number, "SECRET KEYS MISSING")
                        return@withContext
                    }
                    val ok = sendViaTextBee(textBeeConfig, number, message)
                    onStatus(idx, number, if (ok) "SENT ONLINE" else "FAILED ONLINE")
                }
            }

            if (idx < numbers.lastIndex && !isStopped()) {
                delay(delaySeconds * 1000L)
            }
        }
    }

    private fun getActiveSubscriptionIds(): List<Int> = try {
        val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
        sm.activeSubscriptionInfoList?.map { it.subscriptionId } ?: emptyList()
    } catch (_: SecurityException) {
        emptyList()
    }

    private fun sendViaSim(phone: String, text: String, subId: Int?): Boolean = try {
        val mgr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && subId != null) {
            context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)
        } else {
            @Suppress("DEPRECATION")
            if (subId != null) SmsManager.getSmsManagerForSubscriptionId(subId) else SmsManager.getDefault()
        }
        val parts = mgr.divideMessage(text)
        if (parts.size > 1) mgr.sendMultipartTextMessage(phone, null, parts, null, null)
        else mgr.sendTextMessage(phone, null, text, null, null)
        true
    } catch (_: Exception) {
        false
    }

    private fun sendViaTextBee(cfg: TextBeeConfig, phone: String, text: String): Boolean = try {
        val endpoint = "${cfg.baseUrl.trimEnd('/')}/gateway/devices/${cfg.deviceId.trim()}/send-sms"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 15000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-api-key", cfg.apiKey.trim())
        }
        val payload = JSONObject().apply {
            put("recipients", JSONArray().put(phone))
            put("message", text)
        }.toString()
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
        val code = conn.responseCode
        conn.disconnect()
        code in 200..299
    } catch (_: Exception) {
        false
    }
}
