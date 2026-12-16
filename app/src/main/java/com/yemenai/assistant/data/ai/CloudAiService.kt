package com.yemenai.assistant.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class CloudAiService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun generateCloudReply(
        apiKey: String,
        modelName: String,
        prompt: String,
        contextSnippet: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("يرجى إدخال مفتاح Gemini API في تبويب الإعدادات أولاً.")
            )
        }

        val resolvedModel = modelName.trim().ifEmpty { "gemini-2.5-flash" }
        val combinedPrompt = buildString {
            if (contextSnippet.isNotBlank()) {
                append("سياق مرجعي من الذاكرة:\n")
                append(contextSnippet.trim())
                append("\n\n")
            }
            append("سؤال المستخدم:\n")
            append(prompt.trim())
        }

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put("text", combinedPrompt)
                            )
                        )
                    }
                )
            )
        }

        val endpoint =
            "https://generativelanguage.googleapis.com/v1beta/models/$resolvedModel:generateContent?key=$trimmedKey"

        val request = Request.Builder()
            .url(endpoint)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errorDetail = parseApiError(rawBody)
                    throw IllegalStateException("فشل الطلب السحابي (${response.code}): $errorDetail")
                }
                val text = parseCandidateText(rawBody)
                if (text.isBlank()) {
                    throw IllegalStateException("تم استلام استجابة فارغة من الخدمة السحابية.")
                }
                text.trim()
            }
        }
    }

    private fun parseCandidateText(rawJson: String): String {
        val root = JSONObject(rawJson)
        val candidates = root.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val partText = parts.optJSONObject(i)?.optString("text", "").orEmpty()
            if (partText.isNotEmpty()) {
                sb.append(partText)
            }
        }
        return sb.toString()
    }

    private fun parseApiError(rawJson: String): String {
        return runCatching {
            val root = JSONObject(rawJson)
            val errObj = root.optJSONObject("error")
            errObj?.optString("message", "").orEmpty().ifBlank { rawJson.take(200) }
        }.getOrDefault(rawJson.take(200).ifBlank { "تعذر الاتصال بالخادم" })
    }
}
