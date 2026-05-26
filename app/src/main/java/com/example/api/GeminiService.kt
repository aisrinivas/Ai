package com.example.api

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object GeminiService {
    private const val TAG = "GeminiService"
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash:generateContent"

    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun getUpgradeResponse(prompt: String): String = withContext(Dispatchers.IO) {
        val apiKey = try {
            BuildConfig.GEMINI_API_KEY
        } catch (e: Exception) {
            ""
        }

        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            Log.w(TAG, "Gemini API key is not configured or placeholder. Falling back to local responder.")
            return@withContext getMockUpgradeResponse(prompt)
        }

        try {
            val systemInstruction = """
                You are the System Upgrade assistant of the Loan Recovery Field Companion application.
                The field agent user is proposing settings upgrades or feature changes.
                Your response must:
                1. Acknowledge and professionally comment on their feature request (keep it friendly, expert, and brief).
                2. Explicitly provide a JSON block of simulated toggle configurations matching their request, so they can immediately toggle these features in their live app interface.
                
                You MUST return your response in the following precise format:
                <YOUR_TEXT_REPLY>
                ---
                {
                  "settings": [
                    {"key": "unique_setting_key", "label": "Label for the Toggle Switch", "value": true}
                  ]
                }
                
                Ensure the JSON block is separated by exactly "---" on a new line and contains a valid array of custom features to let the agent play with! Keep the toggles highly relevant. If they ask for business loans, add business loan toggles. If dark mode, add dark mode toggle, etc.
            """.trimIndent()

            val requestBodyJson = JSONObject().apply {
                val contentsArray = JSONArray().apply {
                    put(JSONObject().apply {
                        put("parts", JSONArray().apply {
                            put(JSONObject().apply {
                                put("text", prompt)
                            })
                        })
                    })
                }
                put("contents", contentsArray)

                val mSystemInstruction = JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("text", systemInstruction)
                        })
                    })
                }
                put("systemInstruction", mSystemInstruction)
            }

            val request = Request.Builder()
                .url("$BASE_URL?key=$apiKey")
                .post(requestBodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string()
                if (response.isSuccessful && body != null) {
                    val rootJson = JSONObject(body)
                    val candidates = rootJson.optJSONArray("candidates")
                    if (candidates != null && candidates.length() > 0) {
                        val firstCandidate = candidates.getJSONObject(0)
                        val content = firstCandidate.optJSONObject("content")
                        if (content != null) {
                            val parts = content.optJSONArray("parts")
                            if (parts != null && parts.length() > 0) {
                                return@withContext parts.getJSONObject(0).optString("text", "No text in reply")
                            }
                        }
                    }
                    return@withContext "Settings request received. Upgrades will be evaluated in the next scheduled release cycle."
                } else {
                    Log.e(TAG, "Request failed code: ${response.code}, message: ${response.message}")
                    return@withContext getMockUpgradeResponse(prompt)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception in Gemini call", e)
            return@withContext getMockUpgradeResponse(prompt)
        }
    }

    private fun getMockUpgradeResponse(prompt: String): String {
        val lower = prompt.lowercase()
        return when {
            lower.contains("business") || lower.contains("portfolio") -> {
                "Smart Proposal: Integrating Business Loans Portfolio\n\nI have parsed your request to expand portfolios. Setting up a dedicated Business Loan recovery stream would allow segmenting merchant cash advances, commercial asset backings, and general retail credits. This can streamline targeted reminders!\n---\n{\n  \"settings\": [\n    {\"key\": \"portfolio_business\", \"label\": \"Enable Business Loans Stream\", \"value\": true},\n    {\"key\": \"high_value_alerts\", \"label\": \"Alert on High-Value Defaults (> ${'$'}50k)\", \"value\": false}\n  ]\n}"
            }
            lower.contains("gps") || lower.contains("map") || lower.contains("location") -> {
                "Smart Proposal: Enhanced Routing & GPS Tracking\n\nUpgrading GPS accuracy settings allows the app to fetch continuous tracking inputs even in low-connectivity areas. I've formulated a high-precision setting and background route auto-saves for your approval!\n---\n{\n  \"settings\": [\n    {\"key\": \"high_precision_gps\", \"label\": \"Continuous High-Precision GPS Tracker\", \"value\": true},\n    {\"key\": \"auto_route_optimize\", \"label\": \"Auto-optimize Route on New Profile Add\", \"value\": true}\n  ]\n}"
            }
            lower.contains("whatsapp") || lower.contains("sms") || lower.contains("reminder") -> {
                "Smart Proposal: Automatic Reminder Broadcaster\n\nSetting up cloud-based SMS and WhatsApp endpoints lets field agents broadcast payment reminders automatically on overdue thresholds. I've designed direct API broadcast controls.\n---\n{\n  \"settings\": [\n    {\"key\": \"sms_auto_broadcast\", \"label\": \"Auto-broadcast SMS on Overdue Alerts\", \"value\": false},\n    {\"key\": \"whatsapp_link_direct\", \"label\": \"Direct-to-WhatsApp Chat Forwarding\", \"value\": true}\n  ]\n}"
            }
            lower.contains("dark") || lower.contains("mode") || lower.contains("theme") -> {
                "Smart Proposal: Battery-Saving Ambiance\n\nImplementing a midnight dark mode helps preserve power in the field. I've prepared deep slate themes for you to try!\n---\n{\n  \"settings\": [\n    {\"key\": \"battery_save_theme\", \"label\": \"AMOLED Midnight Dark Mode\", \"value\": true}\n  ]\n}"
            }
            else -> {
                "Smart Proposal: Settings Expansion Core\n\nI am processing your upgrade request: \"$prompt\". I have generated simulated system configurations that lay the framework for this setting. Feel free to toggle them to try live!\n---\n{\n  \"settings\": [\n    {\"key\": \"custom_agent_toggle\", \"label\": \"Enable Agent Setting: ${prompt.take(24)}\", \"value\": true},\n    {\"key\": \"power_user_dashboard\", \"label\": \"Activate Advanced Telemetry Logs\", \"value\": false}\n  ]\n}"
            }
        }
    }
}
