package com.example.data.openrouter

import android.graphics.Bitmap
import android.util.Base64
import com.example.BuildConfig
import com.example.data.model.ArabicStyle
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class OpenRouterClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun isApiKeyConfigured(): Boolean {
        val key = BuildConfig.OPENROUTER_API_KEY.trim()
        return key.isNotEmpty() && key != "MY_OPENROUTER_API_KEY"
    }

    /**
     * Streams indexed translations for a batch of detected non-Arabic screen text blocks.
     * Emits Pair<Index, PartialOrCompleteArabicText> immediately as tokens arrive via SSE.
     */
    fun streamBatchTextTranslations(
        segments: List<Pair<Int, String>>,
        modelId: String,
        arabicStyle: ArabicStyle
    ): Flow<Pair<Int, String>> = flow {
        if (segments.isEmpty()) return@flow
        val apiKey = requireValidApiKey()

        val systemPrompt = buildString {
            append("You are an ultra-fast real-time screen translator. ")
            append("Translate EVERY non-Arabic line below into Arabic. ")
            append(arabicStyle.promptInstruction)
            append(" Output ONLY lines in exact format: ID|ARABIC_TRANSLATION. ")
            append("Do not repeat the source text. Do not output markdown, bullets, or commentary.")
        }

        val userPrompt = buildString {
            segments.forEach { (id, text) ->
                append(id)
                append('|')
                append(text.replace('\n', ' ').trim())
                append('\n')
            }
        }

        val payload = JSONObject().apply {
            put("model", modelId)
            put("stream", true)
            put("temperature", 0.1)
            put("max_tokens", 1024)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }

        val lineBuffer = StringBuilder()
        streamSseContent(apiKey, payload).collect { delta ->
            lineBuffer.append(delta)
            // Emit complete lines immediately and also emit in-progress current line for zero-delay UX
            val content = lineBuffer.toString()
            val lines = content.split('\n')
            for (i in 0 until lines.size - 1) {
                parseIndexedLine(lines[i])?.let { emit(it) }
            }
            // Clear processed complete lines, keep trailing incomplete line
            val lastNewline = content.lastIndexOf('\n')
            if (lastNewline >= 0) {
                val remainder = content.substring(lastNewline + 1)
                lineBuffer.clear()
                lineBuffer.append(remainder)
            }
            // Also stream the currently building line if it already has the pipe separator
            parseIndexedLine(lineBuffer.toString())?.let { emit(it) }
        }

        if (lineBuffer.isNotEmpty()) {
            parseIndexedLine(lineBuffer.toString())?.let { emit(it) }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Streams a live Arabic translation directly from a compressed screen frame using
     * an OpenRouter multimodal Vision model.
     */
    fun streamVisionScreenTranslation(
        bitmap: Bitmap,
        modelId: String,
        arabicStyle: ArabicStyle
    ): Flow<String> = flow {
        val apiKey = requireValidApiKey()
        val base64Jpeg = encodeBitmapForVision(bitmap)

        val systemPrompt = buildString {
            append("You are a live screen translator. Look at the mobile screen image and translate ")
            append("ALL visible non-Arabic texts (UI labels, headings, subtitles, chat, articles, buttons) into Arabic. ")
            append("Ignore texts that are already in Arabic. ")
            append(arabicStyle.promptInstruction)
            append(" Format cleanly with short bullet lines in Arabic only, ordered top to bottom. ")
            append("Be concise and immediate with zero preamble.")
        }

        val payload = JSONObject().apply {
            put("model", modelId)
            put("stream", true)
            put("temperature", 0.15)
            put("max_tokens", 900)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", JSONArray().apply {
                        put(JSONObject().apply {
                            put("type", "text")
                            put("text", "ترجم جميع النصوص غير العربية الظاهرة في هذه الشاشة إلى العربية فوراً:")
                        })
                        put(JSONObject().apply {
                            put("type", "image_url")
                            put("image_url", JSONObject().apply {
                                put("url", "data:image/jpeg;base64,$base64Jpeg")
                            })
                        })
                    })
                })
            })
        }

        val accumulated = StringBuilder()
        streamSseContent(apiKey, payload).collect { delta ->
            accumulated.append(delta)
            emit(accumulated.toString())
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Streams a direct Arabic translation for user-typed or pasted text.
     */
    fun streamQuickTextTranslation(
        sourceText: String,
        modelId: String,
        arabicStyle: ArabicStyle
    ): Flow<String> = flow {
        val apiKey = requireValidApiKey()
        val payload = JSONObject().apply {
            put("model", modelId)
            put("stream", true)
            put("temperature", 0.1)
            put("max_tokens", 1024)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put(
                        "content",
                        "You are an instant translator into Arabic. ${arabicStyle.promptInstruction} Return ONLY the Arabic translation with zero commentary."
                    )
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", sourceText)
                })
            })
        }

        val accumulated = StringBuilder()
        streamSseContent(apiKey, payload).collect { delta ->
            accumulated.append(delta)
            emit(accumulated.toString())
        }
    }.flowOn(Dispatchers.IO)

    private fun streamSseContent(apiKey: String, payload: JSONObject): Flow<String> = flow {
        val request = Request.Builder()
            .url(OPENROUTER_ENDPOINT)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .addHeader("HTTP-Referer", "https://turjuman-ai.aistudio.app")
            .addHeader("X-Title", "Turjuman AI Screen Translator")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty()
                throw OpenRouterException(mapHttpError(response.code, errBody))
            }

            val body = response.body ?: throw OpenRouterException("استجابة فارغة من OpenRouter")
            val source = body.source()

            while (currentCoroutineContext().isActive && !source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (line.isBlank() || line.startsWith(":")) continue
                if (!line.startsWith("data:")) continue

                val data = line.removePrefix("data:").trim()
                if (data == "[DONE]") break

                try {
                    val json = JSONObject(data)
                    val errorObj = json.optJSONObject("error")
                    if (errorObj != null) {
                        val msg = errorObj.optString("message", "خطأ في OpenRouter")
                        throw OpenRouterException(msg)
                    }
                    val choices = json.optJSONArray("choices") ?: continue
                    if (choices.length() == 0) continue
                    val delta = choices.getJSONObject(0).optJSONObject("delta") ?: continue
                    val content = delta.optString("content", "")
                    if (content.isNotEmpty()) {
                        emit(content)
                    }
                } catch (e: OpenRouterException) {
                    throw e
                } catch (_: Exception) {
                    // Skip malformed SSE heartbeat chunk
                }
            }
        }
    }

    private fun parseIndexedLine(line: String): Pair<Int, String>? {
        val trimmed = line.trim()
        val sepIndex = trimmed.indexOf('|')
        if (sepIndex <= 0) return null
        val idPart = trimmed.substring(0, sepIndex).trim().filter { it.isDigit() }
        val id = idPart.toIntOrNull() ?: return null
        val translation = trimmed.substring(sepIndex + 1).trim()
        if (translation.isEmpty()) return null
        return id to translation
    }

    private fun encodeBitmapForVision(bitmap: Bitmap): String {
        val maxDimension = 960f
        val scale = minOf(1f, maxDimension / maxOf(bitmap.width, bitmap.height))
        val targetBitmap = if (scale < 0.99f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }

        val out = ByteArrayOutputStream()
        targetBitmap.compress(Bitmap.CompressFormat.JPEG, 72, out)
        if (targetBitmap !== bitmap) {
            targetBitmap.recycle()
        }
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun requireValidApiKey(): String {
        val key = BuildConfig.OPENROUTER_API_KEY.trim()
        if (key.isEmpty() || key == "MY_OPENROUTER_API_KEY") {
            throw OpenRouterException(
                "مفتاح OpenRouter غير مضاف بعد. أضف OPENROUTER_API_KEY في لوحة الأسرار (Secrets) في AI Studio."
            )
        }
        return key
    }

    private fun mapHttpError(code: Int, body: String): String {
        val apiMessage = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")

        return when (code) {
            401 -> "مفتاح OpenRouter غير صالح (401). تحقق من OPENROUTER_API_KEY في Secrets."
            402 -> "رصيد OpenRouter غير كافٍ (402). يرجى شحن الحساب أو اختيار نموذج مجاني."
            429 -> "تم تجاوز حد الطلبات السريعة (429). جاري التهدئة لحظياً..."
            else -> if (apiMessage.isNotBlank()) "خطأ OpenRouter ($code): $apiMessage" else "فشل الاتصال بـ OpenRouter ($code)"
        }
    }

    companion object {
        private const val OPENROUTER_ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"
    }
}

class OpenRouterException(message: String) : IOException(message)
