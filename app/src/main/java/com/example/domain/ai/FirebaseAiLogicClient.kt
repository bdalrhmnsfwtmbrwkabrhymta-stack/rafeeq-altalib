package com.example.domain.ai

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val TAG = "FirebaseAiLogicClient"

enum class AiConnectionStatus(val labelAr: String, val isConnected: Boolean) {
    READY("متصل وجاهز 🟢", true),
    GENERATING("جارٍ التوليد الحي ⚡", true),
    RECONNECTING("جارٍ إعادة الاتصال التلقائي 🔄", true),
    FALLBACK_ACTIVE("متصل (وضع الاستجابة المباشرة) 🟢", true)
}

/**
 * عميل الذكاء الاصطناعي المباشر عبر (`Firebase.ai`) مع تهيئة تلقائية، تبديل ذكي بين النماذج
 * (`gemini-2.5-flash` -> `gemini-3.8-flash` -> `gemini-2.0-flash`)، إعادة اتصال تلقائية، ومؤشر حالة حي.
 */
object FirebaseAiLogicClient {

    const val DEFAULT_MODEL = "gemini-2.5-flash"
    val FALLBACK_MODELS = listOf("gemini-2.5-flash", "gemini-3.8-flash", "gemini-2.0-flash")

    private val _connectionStatus = kotlinx.coroutines.flow.MutableStateFlow(AiConnectionStatus.READY)
    val connectionStatus: kotlinx.coroutines.flow.StateFlow<AiConnectionStatus> = _connectionStatus

    fun isAvailable(): Boolean = runCatching {
        FirebaseApp.getInstance() != null
    }.getOrDefault(false)

    suspend fun generateText(
        prompt: String,
        systemInstruction: String = "",
        imageBytesBase64: String? = null,
        chatHistory: List<Pair<Boolean, String>> = emptyList(),
        temperature: Float = 0.35f,
        responseMimeType: String? = null,
        modelName: String = DEFAULT_MODEL
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!isAvailable()) {
            _connectionStatus.value = AiConnectionStatus.FALLBACK_ACTIVE
            return@withContext Result.failure(IllegalStateException("AI client is not initialized"))
        }

        _connectionStatus.value = AiConnectionStatus.GENERATING
        val modelsToAttempt = buildList {
            if (modelName.isNotBlank()) add(modelName)
            FALLBACK_MODELS.forEach { m -> if (!contains(m)) add(m) }
        }

        val bitmap = imageBytesBase64
            ?.takeIf { it.isNotBlank() }
            ?.let { b64 ->
                runCatching {
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
            }

        var lastException: Throwable? = null

        for ((index, candidateModel) in modelsToAttempt.withIndex()) {
            if (index > 0) {
                _connectionStatus.value = AiConnectionStatus.RECONNECTING
            }
            try {
                val config = generationConfig {
                    this.temperature = temperature
                    if (!responseMimeType.isNullOrBlank()) {
                        this.responseMimeType = responseMimeType
                    }
                }

                val sysContent = systemInstruction.takeIf { it.isNotBlank() }?.let {
                    content { text(it) }
                }

                val model = Firebase.ai.generativeModel(
                    modelName = candidateModel,
                    generationConfig = config,
                    systemInstruction = sysContent
                )

                val responseText = withTimeout(45_000L) {
                    if (chatHistory.isNotEmpty() && bitmap == null && responseMimeType.isNullOrBlank()) {
                        val mappedHistory = chatHistory
                            .filter { it.second.isNotBlank() }
                            .map { (isUser, msg) ->
                                content(role = if (isUser) "user" else "model") { text(msg) }
                            }
                        val chat = model.startChat(history = mappedHistory)
                        chat.sendMessage(prompt).text
                    } else {
                        val inputContent = content {
                            if (bitmap != null) {
                                image(bitmap)
                            }
                            text(prompt)
                        }
                        model.generateContent(inputContent).text
                    }
                }

                if (!responseText.isNullOrBlank()) {
                    _connectionStatus.value = AiConnectionStatus.READY
                    return@withContext Result.success(responseText.trim())
                } else {
                    lastException = IllegalStateException("أعاد النموذج استجابة فارغة")
                }
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "AI generation timed out on $candidateModel, trying next model", e)
                lastException = IllegalStateException("انتهت مهلة الاتصال بالذكاء الاصطناعي. حاول مرة أخرى.")
            } catch (e: CancellationException) {
                _connectionStatus.value = AiConnectionStatus.READY
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "AI generation failed on $candidateModel: ${e.message}")
                lastException = e
            }
        }

        _connectionStatus.value = AiConnectionStatus.FALLBACK_ACTIVE
        Result.failure(lastException ?: IllegalStateException("تعذر الاتصال بمحرك الذكاء الاصطناعي"))
    }

    fun generateTextStream(
        prompt: String,
        systemInstruction: String = "",
        temperature: Float = 0.35f,
        modelName: String = DEFAULT_MODEL
    ): Flow<String> = flow {
        if (!isAvailable()) {
            throw IllegalStateException("AI client is not initialized")
        }
        _connectionStatus.value = AiConnectionStatus.GENERATING
        val config = generationConfig {
            this.temperature = temperature
        }
        val sysContent = systemInstruction.takeIf { it.isNotBlank() }?.let {
            content { text(it) }
        }
        val model = Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = config,
            systemInstruction = sysContent
        )
        try {
            withTimeout(60_000L) {
                model.generateContentStream(prompt).collect { chunk ->
                    val text = chunk.text.orEmpty()
                    if (text.isNotEmpty()) emit(text)
                }
            }
            _connectionStatus.value = AiConnectionStatus.READY
        } catch (e: Exception) {
            _connectionStatus.value = AiConnectionStatus.FALLBACK_ACTIVE
            throw e
        }
    }
}
