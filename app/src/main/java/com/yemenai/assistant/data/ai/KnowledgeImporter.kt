package com.yemenai.assistant.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class KnowledgeImporter(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {

    fun cleanTextContent(raw: String): String {
        val withoutScripts = raw
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
        val withoutTags = withoutScripts.replace(Regex("<[^>]+>"), " ")
        val decoded = withoutTags
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
        return decoded.replace(Regex("\\s+"), " ").trim()
    }

    suspend fun fetchFromUrl(url: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("يرجى إدخال رابط صحيح أولاً."))
        }

        val normalizedUrl = if (cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
            cleanUrl
        } else {
            "https://$cleanUrl"
        }

        val request = Request.Builder()
            .url(normalizedUrl)
            .header("User-Agent", "YemenAI-Android/1.0")
            .get()
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("تعذر جلب الرابط (رمز ${response.code}).")
                }
                val body = response.body?.string().orEmpty()
                val cleaned = cleanTextContent(body)
                if (cleaned.isEmpty()) {
                    throw IllegalStateException("لم يتم العثور على نص واضح داخل الرابط.")
                }
                cleaned.take(8000)
            }
        }
    }
}
