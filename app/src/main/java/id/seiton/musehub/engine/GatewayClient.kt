package id.seiton.musehub.engine

import id.seiton.musehub.model.GatewaySettings
import id.seiton.musehub.model.MuseAccount
import id.seiton.musehub.model.TokenInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class GatewayHealthResult(
    val ok: Boolean,
    val detail: String,
)

/**
 * Optional HTTP connector for muse-bridge (Go Multi-Account Muse AI Gateway).
 */
class GatewayClient {
    suspend fun testHealth(settings: GatewaySettings): GatewayHealthResult = withContext(Dispatchers.IO) {
        val base = settings.gatewayUrl.trim().trimEnd('/')
        if (base.isEmpty()) return@withContext GatewayHealthResult(false, "URL Gateway kosong.")
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$base/health").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val ok = code == 200 && (try { JSONObject(body).optBoolean("ok", false) } catch (_: Exception) { false })
            GatewayHealthResult(ok, if (ok) "Terhubung ($code): $body" else "HTTP $code: ${body.take(140)}")
        } catch (e: Exception) {
            GatewayHealthResult(false, "${e.javaClass.simpleName}: ${e.message}")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun runGatewayDiscuss(
        settings: GatewaySettings,
        channelId: String,
        prompt: String,
        rounds: Int,
    ): PromptReplyResult = withContext(Dispatchers.IO) {
        val base = settings.gatewayUrl.trim().trimEnd('/')
        if (base.isEmpty() || settings.gatewayUserKey.isBlank()) {
            return@withContext PromptReplyResult(false, error = "URL atau User Key Gateway belum diset.")
        }
        var conn: HttpURLConnection? = null
        try {
            val payload = JSONObject().apply {
                put("channel_id", channelId)
                put("prompt", prompt)
                put("rounds", rounds)
            }.toString()
            conn = (URL("$base/hub/discuss").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12_000
                readTimeout = 90_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer ${settings.gatewayUserKey.trim()}")
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code in 200..299) {
                PromptReplyResult(true, content = body)
            } else {
                PromptReplyResult(false, error = "Gateway HTTP $code: ${body.take(160)}")
            }
        } catch (e: Exception) {
            PromptReplyResult(false, error = "${e.javaClass.simpleName}: ${e.message}")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun pushTelemetry(
        settings: GatewaySettings,
        account: MuseAccount,
        token: TokenInfo,
    ): Boolean = withContext(Dispatchers.IO) {
        val base = settings.gatewayUrl.trim().trimEnd('/')
        if (!settings.gatewaySyncEnabled || base.isEmpty() || settings.gatewayWorkerKey.isBlank()) {
            return@withContext false
        }
        var conn: HttpURLConnection? = null
        try {
            val payload = JSONObject().apply {
                if (token.remainingPct != null) put("remaining_pct", token.remainingPct)
                if (token.usedPct != null) put("used_pct", token.usedPct)
                put("plan", token.plan)
                put("reset_text", token.resetText)
                put("additional_text", token.additionalText)
                put("unlimited", token.unlimited)
                put("role", account.role)
                put("vm_live", true)
            }.toString()
            conn = (URL("$base/worker/telemetry").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8_000
                readTimeout = 8_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer ${settings.gatewayWorkerKey.trim()}")
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }
}
