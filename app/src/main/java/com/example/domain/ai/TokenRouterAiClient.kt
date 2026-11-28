package com.example.domain.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * عميل TokenRouter الموحد المتوافق مع OpenAI Chat Completions API (https://api.tokenrouter.com/v1).
 * يعتمد على DeepSeek V4 Flash مع تبديل ذكي تلقائي بين أسماء النموذج المحتملة في حال اختلاف التسمية على الخادم.
 * يقرأ المفتاح بأمان عبر BuildConfig.TOKENROUTER_API_KEY (Secrets Panel) بدون تخزين أي مفتاح صريح في الكود.
 */
class TokenRouterAiClient(
    private val baseUrl: String = FahimAiConfig.TOKENROUTER_BASE_URL,
    private val httpClient: OkHttpClient = defaultHttpClient()
) {

    fun isConfigured(): Boolean = FahimAiConfig.isTokenRouterConfigured()

    suspend fun chatCompletion(
        userPrompt: String,
        systemInstruction: String,
        chatHistory: List<Pair<Boolean, String>> = emptyList(),
        temperature: Double = 0.35,
        maxTokens: Int = 2600,
        expectJsonObject: Boolean = false,
        preferredModel: String = FahimAiConfig.TOKENROUTER_PRIMARY_MODEL
    ): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = FahimAiConfig.resolveTokenRouterApiKey()
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("TOKENROUTER_API_KEY is not configured"))
        }

        val messagesArray = JSONArray().apply {
            if (systemInstruction.isNotBlank()) {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", systemInstruction)
                })
            }
            chatHistory.takeLast(8).forEach { (isUser, content) ->
                val clean = content.trim()
                if (clean.isNotBlank()) {
                    put(JSONObject().apply {
                        put("role", if (isUser) "user" else "assistant")
                        put("content", clean)
                    })
                }
            }
            put(JSONObject().apply {
                put("role", "user")
                put("content", userPrompt)
            })
        }

        val modelsToTry = buildList {
            val cleanPref = preferredModel.trim()
            if (cleanPref.isNotBlank()) add(cleanPref)
            FahimAiConfig.TOKENROUTER_FALLBACK_MODELS.forEach { m ->
                if (!contains(m)) add(m)
            }
        }

        var lastError: Throwable = IllegalStateException("TokenRouter request failed")
        for (idx in modelsToTry.indices) {
            val model = modelsToTry[idx]
            val attempt = executeSingleModelCall(
                apiKey = apiKey,
                model = model,
                messagesArray = messagesArray,
                temperature = temperature,
                maxTokens = maxTokens,
                expectJsonObject = expectJsonObject
            )
            if (attempt.text != null) {
                return@withContext Result.success(attempt.text)
            }
            lastError = attempt.error ?: IllegalStateException("HTTP ${attempt.httpCode}")
            // Retry next model slug on 400/404/422 (model identifier mismatch) or 429/503
            val shouldFallback = attempt.httpCode in setOf(400, 404, 422, 429, 503) && idx < modelsToTry.lastIndex
            if (!shouldFallback) {
                return@withContext Result.failure(lastError)
            }
        }

        Result.failure(lastError)
    }

    private data class SingleAttempt(
        val text: String? = null,
        val httpCode: Int = 0,
        val error: Throwable? = null
    )

    private fun executeSingleModelCall(
        apiKey: String,
        model: String,
        messagesArray: JSONArray,
        temperature: Double,
        maxTokens: Int,
        expectJsonObject: Boolean
    ): SingleAttempt {
        return try {
            val payload = JSONObject().apply {
                put("model", model)
                put("messages", messagesArray)
                put("temperature", temperature)
                put("max_tokens", maxTokens)
                put("stream", false)
                if (expectJsonObject) {
                    put("response_format", JSONObject().put("type", "json_object"))
                }
            }

            val req = Request.Builder()
                .url(baseUrl)
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "application/json")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("")
                    return SingleAttempt(
                        text = null,
                        httpCode = resp.code,
                        error = IllegalStateException("TokenRouter HTTP ${resp.code}: ${errMsg.ifBlank { rawBody.take(140) }}")
                    )
                }

                val root = JSONObject(rawBody)
                val choice = root.optJSONArray("choices")?.optJSONObject(0)
                val msgObj = choice?.optJSONObject("message")
                val content = msgObj?.optString("content")?.trim().orEmpty()
                if (content.isNotBlank()) {
                    SingleAttempt(text = content, httpCode = resp.code)
                } else {
                    SingleAttempt(
                        text = null,
                        httpCode = resp.code,
                        error = IllegalStateException("TokenRouter empty response for $model")
                    )
                }
            }
        } catch (t: Throwable) {
            SingleAttempt(text = null, httpCode = 0, error = t)
        }
    }

    companion object {
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }
}
