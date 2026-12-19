package com.example.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.WakePactApp
import com.example.data.AlertEventType
import com.example.data.AlertLogEntity
import com.example.data.FriendEntity
import com.example.data.SettingsPreferences
import com.example.data.WakePactRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

sealed class AlertDispatchResult {
    data class Sent(
        val logId: Long,
        val detail: String,
        val provider: String = "",
        val messageId: String = "",
    ) : AlertDispatchResult()

    data class Failed(
        val logId: Long,
        val detail: String,
        val provider: String = "",
    ) : AlertDispatchResult()
}

data class ServerHealthResult(
    val ok: Boolean,
    val provider: String,
    val configured: Boolean,
    val message: String,
)

class FriendAlertDispatcher(
    private val context: Context,
    private val repository: WakePactRepository,
    private val settingsPreferences: SettingsPreferences,
) {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    /**
     * Dispatches `{ to, message, alarmLabel, time }` to `POST <baseUrl>/api/send-sms`.
     * Records real `SENT` (with provider + messageId) or `FAILED` status in Activity Log.
     * Never automatically opens the Messages app — `sms:` is kept strictly as a manual retry.
     */
    suspend fun sendAlertMessage(
        alarmId: Long?,
        alarmLabel: String,
        alarmTime: String,
        friend: FriendEntity,
        message: String,
        eventTypeOnSuccess: String = AlertEventType.ALERT_SENT,
    ): AlertDispatchResult = withContext(Dispatchers.IO) {
        val cleanPhone = friend.phone.trim()
        if (cleanPhone.isBlank()) {
            val detail = "No phone number saved for ${friend.name}."
            val logId = repository.logEvent(
                AlertLogEntity(
                    alarmId = alarmId,
                    alarmLabel = alarmLabel,
                    friendName = friend.name,
                    friendPhone = cleanPhone,
                    messageText = message,
                    eventType = AlertEventType.ALERT_FAILED,
                    detail = detail,
                )
            )
            return@withContext AlertDispatchResult.Failed(logId, detail)
        }

        val prefs = settingsPreferences.getSnapshot()
        val rawBaseUrl = prefs.smsApiBaseUrl.trim().trimEnd('/')
        if (rawBaseUrl.isBlank()) {
            val detail = "SMS backend URL not configured. Set it in Settings → SMS Backend API, or retry manually via Messages."
            val logId = repository.logEvent(
                AlertLogEntity(
                    alarmId = alarmId,
                    alarmLabel = alarmLabel,
                    friendName = friend.name,
                    friendPhone = cleanPhone,
                    messageText = message,
                    eventType = AlertEventType.ALERT_FAILED,
                    detail = detail,
                )
            )
            postFallbackNotification(friend, message, alarmLabel, "SMS backend URL not configured")
            return@withContext AlertDispatchResult.Failed(logId, detail)
        }

        if (!isAllowedBackendUrl(rawBaseUrl)) {
            val detail = "Invalid SMS backend URL. Use https:// (or http:// only for local dev hosts)."
            val logId = repository.logEvent(
                AlertLogEntity(
                    alarmId = alarmId,
                    alarmLabel = alarmLabel,
                    friendName = friend.name,
                    friendPhone = cleanPhone,
                    messageText = message,
                    eventType = AlertEventType.ALERT_FAILED,
                    detail = detail,
                )
            )
            return@withContext AlertDispatchResult.Failed(logId, detail)
        }

        val endpoint = "$rawBaseUrl/api/send-sms"
        val jsonPayload = JSONObject().apply {
            put("to", cleanPhone)
            put("message", message)
            put("alarmLabel", alarmLabel)
            put("time", alarmTime)
        }.toString()

        val request = Request.Builder()
            .url(endpoint)
            .post(jsonPayload.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(rawBody) }.getOrNull()
                val provider = json?.optString("provider").orEmpty()
                val messageId = json?.optString("messageId").orEmpty()
                val providerStatus = json?.optString("providerStatus").orEmpty()
                val apiStatus = json?.optString("status").orEmpty()
                val okFlag = json?.optBoolean("ok", false) ?: false

                val succeeded = response.isSuccessful && okFlag &&
                    (apiStatus.isBlank() || apiStatus.equals("SENT", ignoreCase = true))

                if (succeeded) {
                    val detail = buildString {
                        append("SENT via ")
                        append(provider.ifBlank { "backend" }.uppercase())
                        if (providerStatus.isNotBlank()) append(" ($providerStatus)")
                        if (messageId.isNotBlank()) append(" · ID: $messageId")
                    }
                    val logId = repository.logEvent(
                        AlertLogEntity(
                            alarmId = alarmId,
                            alarmLabel = alarmLabel,
                            friendName = friend.name,
                            friendPhone = cleanPhone,
                            messageText = message,
                            eventType = eventTypeOnSuccess,
                            detail = detail,
                            provider = provider,
                            messageId = messageId,
                        )
                    )
                    postStatusNotification(
                        title = "Friend alert sent to ${friend.name}",
                        body = detail,
                        notificationId = (2000 + (logId % 1000)).toInt(),
                    )
                    AlertDispatchResult.Sent(
                        logId = logId,
                        detail = detail,
                        provider = provider,
                        messageId = messageId,
                    )
                } else {
                    val errorMsg = json?.optString("error").orEmpty()
                        .ifBlank { "Backend returned HTTP ${response.code}" }
                    val detail = buildString {
                        append("FAILED")
                        if (provider.isNotBlank()) append(" (${provider.uppercase()})")
                        append(": $errorMsg")
                    }
                    val logId = repository.logEvent(
                        AlertLogEntity(
                            alarmId = alarmId,
                            alarmLabel = alarmLabel,
                            friendName = friend.name,
                            friendPhone = cleanPhone,
                            messageText = message,
                            eventType = AlertEventType.ALERT_FAILED,
                            detail = detail,
                            provider = provider,
                        )
                    )
                    postFallbackNotification(friend, message, alarmLabel, errorMsg)
                    AlertDispatchResult.Failed(logId, detail, provider)
                }
            }
        } catch (ex: Exception) {
            val reason = ex.localizedMessage ?: "Network error contacting /api/send-sms."
            val detail = "FAILED: $reason"
            val logId = repository.logEvent(
                AlertLogEntity(
                    alarmId = alarmId,
                    alarmLabel = alarmLabel,
                    friendName = friend.name,
                    friendPhone = cleanPhone,
                    messageText = message,
                    eventType = AlertEventType.ALERT_FAILED,
                    detail = detail,
                )
            )
            postFallbackNotification(friend, message, alarmLabel, reason)
            AlertDispatchResult.Failed(logId, detail)
        }
    }

    suspend fun checkServerHealth(baseUrl: String): ServerHealthResult = withContext(Dispatchers.IO) {
        val cleaned = baseUrl.trim().trimEnd('/')
        if (cleaned.isBlank()) {
            return@withContext ServerHealthResult(false, "", false, "Enter a backend server URL first.")
        }
        if (!isAllowedBackendUrl(cleaned)) {
            return@withContext ServerHealthResult(
                false,
                "",
                false,
                "Use https:// (or http:// only for localhost / LAN dev).",
            )
        }
        val request = Request.Builder()
            .url("$cleaned/health")
            .get()
            .header("Accept", "application/json")
            .build()

        return@withContext try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (response.isSuccessful && json?.optBoolean("ok", false) == true) {
                    val provider = json.optString("provider", "unconfigured")
                    val configured = json.optBoolean("configured", false)
                    val msg = if (configured) {
                        "Connected · Provider: ${provider.uppercase()} (ready)"
                    } else {
                        "Reachable · Provider: ${provider.uppercase()} (env vars missing on server)"
                    }
                    ServerHealthResult(true, provider, configured, msg)
                } else {
                    ServerHealthResult(false, "", false, "Server returned HTTP ${response.code}")
                }
            }
        } catch (ex: Exception) {
            ServerHealthResult(false, "", false, ex.localizedMessage ?: "Could not reach server")
        }
    }

    private fun isAllowedBackendUrl(url: String): Boolean {
        return runCatching {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase().orEmpty()
            val host = uri.host?.lowercase().orEmpty()
            if (host.isBlank()) return@runCatching false
            when (scheme) {
                "https" -> true
                "http" -> host == "localhost" ||
                    host == "127.0.0.1" ||
                    host == "10.0.2.2" ||
                    host.startsWith("192.168.") ||
                    host.startsWith("10.")
                else -> false
            }
        }.getOrDefault(false)
    }

    private fun postFallbackNotification(
        friend: FriendEntity,
        message: String,
        alarmLabel: String,
        reason: String,
    ) {
        val smsIntent = buildSmsComposerIntent(friend.phone, message)
        val pendingIntent = PendingIntent.getActivity(
            context,
            (System.currentTimeMillis() % 100_000).toInt(),
            smsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, WakePactApp.CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Alert failed for \"$alarmLabel\" (${friend.name})")
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$reason\n\nTap to retry manually via Messages."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(0, "Retry via Messages", pendingIntent)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.notify((3000 + (System.currentTimeMillis() % 500)).toInt(), notification)
        }
    }

    private fun postStatusNotification(
        title: String,
        body: String,
        notificationId: Int,
    ) {
        val notification = NotificationCompat.Builder(context, WakePactApp.CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        runCatching {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.notify(notificationId, notification)
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun buildSmsComposerIntent(phone: String, message: String): Intent {
            return Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("smsto:${Uri.encode(phone.trim())}")
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        fun openSmsComposer(context: Context, phone: String, message: String): Boolean {
            return runCatching {
                context.startActivity(buildSmsComposerIntent(phone, message))
                true
            }.getOrDefault(false)
        }

        fun openDialer(context: Context, phone: String): Boolean {
            return runCatching {
                val intent = Intent(Intent.ACTION_DIAL).apply {
                    data = Uri.parse("tel:${Uri.encode(phone.trim())}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        }

        fun shareMessage(context: Context, message: String): Boolean {
            return runCatching {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, message)
                }
                val chooser = Intent.createChooser(sendIntent, "Send wake-up alert").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
                true
            }.getOrDefault(false)
        }
    }
}
