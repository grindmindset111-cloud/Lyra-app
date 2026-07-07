package com.example.ai

import android.content.Context
import com.example.BuildConfig
import com.example.data.MessageEntity
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

interface AiProvider {
    fun name(): String
    
    suspend fun generateResponse(
        prompt: String,
        history: List<MessageEntity>,
        modelName: String,
        systemInstruction: String? = null
    ): String

    fun generateResponseStream(
        prompt: String,
        history: List<MessageEntity>,
        modelName: String,
        systemInstruction: String? = null
    ): Flow<String>
}

class GeminiProvider : AiProvider {
    override fun name(): String = "Google Gemini"

    private fun mapModel(modelName: String): String {
        return when {
            modelName.contains("Pro", ignoreCase = true) -> "gemini-3.1-pro-preview"
            modelName.contains("Flash", ignoreCase = true) -> "gemini-3.5-flash"
            else -> "gemini-3.5-flash"
        }
    }

    override suspend fun generateResponse(
        prompt: String,
        history: List<MessageEntity>,
        modelName: String,
        systemInstruction: String?
    ): String = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            return@withContext "API Key is missing. Please set your GEMINI_API_KEY in the Secrets panel in Google AI Studio to enable real AI responses!"
        }

        val mappedModel = mapModel(modelName)

        val contentsList = mutableListOf<Content>()
        // Add history (limit to last 20 messages to prevent token bloat)
        history.takeLast(20).forEach { msg ->
            val role = if (msg.senderId == "user") "user" else "model"
            contentsList.add(
                Content(
                    parts = listOf(Part(text = msg.content)),
                    role = role
                )
            )
        }
        // Add current prompt
        contentsList.add(
            Content(
                parts = listOf(Part(text = prompt)),
                role = "user"
            )
        )

        val sysInstruction = systemInstruction?.let {
            Content(parts = listOf(Part(text = it)))
        }

        val request = GenerateContentRequest(
            contents = contentsList,
            systemInstruction = sysInstruction
        )

        try {
            val response = RetrofitClient.geminiService.generateContent(mappedModel, apiKey, request)
            response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text 
                ?: "No response from model."
        } catch (e: Exception) {
            "Error calling Gemini: ${e.message}"
        }
    }

    override fun generateResponseStream(
        prompt: String,
        history: List<MessageEntity>,
        modelName: String,
        systemInstruction: String?
    ): Flow<String> = flow {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            emit("API Key is missing. Please set your GEMINI_API_KEY in the Secrets panel in Google AI Studio to enable real streaming AI responses!")
            return@flow
        }

        val mappedModel = mapModel(modelName)

        val contentsList = mutableListOf<Content>()
        history.takeLast(20).forEach { msg ->
            val role = if (msg.senderId == "user") "user" else "model"
            contentsList.add(
                Content(
                    parts = listOf(Part(text = msg.content)),
                    role = role
                )
            )
        }
        contentsList.add(
            Content(
                parts = listOf(Part(text = prompt)),
                role = "user"
            )
        )

        val sysInstruction = systemInstruction?.let {
            Content(parts = listOf(Part(text = it)))
        }

        val request = GenerateContentRequest(
            contents = contentsList,
            systemInstruction = sysInstruction
        )

        try {
            val responseBody = RetrofitClient.geminiService.generateContentStream(mappedModel, apiKey, request)
            responseBody.byteStream().bufferedReader().use { reader ->
                var line: String?
                // Extract text from JSON streaming chunks robustly
                val textPattern = Pattern.compile("\"text\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
                
                while (reader.readLine().also { line = it } != null) {
                    val matcher = textPattern.matcher(line!!)
                    while (matcher.find()) {
                        val rawText = matcher.group(1) ?: ""
                        // Decode escaped unicode and newlines
                        val unescaped = unescapeString(rawText)
                        if (unescaped.isNotEmpty()) {
                            emit(unescaped)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            emit("\n[Streaming Error: ${e.message}]")
        }
    }.flowOn(Dispatchers.IO)

    private fun unescapeString(str: String): String {
        return try {
            // A simple JSON-unescape helper using org.json
            val json = "{\"text\":\"$str\"}"
            JSONObject(json).getString("text")
        } catch (e: Exception) {
            str.replace("\\n", "\n").replace("\\t", "\t").replace("\\\"", "\"")
        }
    }
}

class OpenAiProvider(private val context: Context) : AiProvider {
    override fun name(): String = "OpenAI"

    private fun getSavedOpenAiKey(): String {
        val prefs = context.getSharedPreferences("lyra_prefs", Context.MODE_PRIVATE)
        return prefs.getString("openai_api_key", "") ?: ""
    }

    override suspend fun generateResponse(
        prompt: String,
        history: List<MessageEntity>,
        modelName: String,
        systemInstruction: String?
    ): String {
        val openAiKey = getSavedOpenAiKey()
        if (openAiKey.isBlank()) {
            // Gracefully fall back to Gemini using GEMINI_API_KEY as proxy!
            val systemProxyPrompt = (systemInstruction ?: "") + 
                "\n\n[PROMPT INSTRUCTION: You are emulating the model $modelName by OpenAI. Respond exactly as that model would.]"
            val geminiProxy = GeminiProvider()
            return geminiProxy.generateResponse(prompt, history, "Gemini 2.5 Pro", systemProxyPrompt)
        }

        return callRealOpenAi(prompt, history, modelName, systemInstruction, openAiKey)
    }

    override fun generateResponseStream(
        prompt: String,
        history: List<MessageEntity>,
        modelName: String,
        systemInstruction: String?
    ): Flow<String> {
        val openAiKey = getSavedOpenAiKey()
        if (openAiKey.isBlank()) {
            // Fall back to Gemini proxy for streaming!
            val systemProxyPrompt = (systemInstruction ?: "") + 
                "\n\n[PROMPT INSTRUCTION: You are emulating the model $modelName by OpenAI. Respond exactly as that model would.]"
            val geminiProxy = GeminiProvider()
            return geminiProxy.generateResponseStream(prompt, history, "Gemini 2.5 Pro", systemProxyPrompt)
        }

        return callRealOpenAiStream(prompt, history, modelName, systemInstruction, openAiKey)
    }

    private suspend fun callRealOpenAi(
        prompt: String,
        history: List<MessageEntity>,
        modelName: String,
        systemInstruction: String?,
        apiKey: String
    ): String = withContext(Dispatchers.IO) {
        val mappedModel = when {
            modelName.contains("5-Mini", ignoreCase = true) -> "gpt-5-mini-preview"
            modelName.contains("5", ignoreCase = true) -> "gpt-5-preview"
            modelName.contains("4o-Mini", ignoreCase = true) -> "gpt-4o-mini"
            else -> "gpt-4o"
        }

        val client = OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()

        val messagesJson = JSONArray()
        if (!systemInstruction.isNullOrBlank()) {
            messagesJson.put(JSONObject().apply {
                put("role", "system")
                put("content", systemInstruction)
            })
        }
        history.takeLast(20).forEach { msg ->
            messagesJson.put(JSONObject().apply {
                put("role", if (msg.senderId == "user") "user" else "assistant")
                put("content", msg.content)
            })
        }
        messagesJson.put(JSONObject().apply {
            put("role", "user")
            put("content", prompt)
        })

        val requestBodyJson = JSONObject().apply {
            put("model", mappedModel)
            put("messages", messagesJson)
        }

        val requestBody = requestBodyJson.toString().toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url("https://api.openai.com/v1/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .post(requestBody)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext "OpenAI Error: Code ${response.code} ${response.message}"
                val bodyStr = response.body?.string() ?: return@withContext "Empty response from OpenAI."
                val responseJson = JSONObject(bodyStr)
                responseJson.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
            }
        } catch (e: Exception) {
            "Error calling OpenAI: ${e.message}"
        }
    }

    private fun callRealOpenAiStream(
        prompt: String,
        history: List<MessageEntity>,
        modelName: String,
        systemInstruction: String?,
        apiKey: String
    ): Flow<String> = flow {
        val mappedModel = when {
            modelName.contains("5-Mini", ignoreCase = true) -> "gpt-5-mini-preview"
            modelName.contains("5", ignoreCase = true) -> "gpt-5-preview"
            modelName.contains("4o-Mini", ignoreCase = true) -> "gpt-4o-mini"
            else -> "gpt-4o"
        }

        val client = OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()

        val messagesJson = JSONArray()
        if (!systemInstruction.isNullOrBlank()) {
            messagesJson.put(JSONObject().apply {
                put("role", "system")
                put("content", systemInstruction)
            })
        }
        history.takeLast(20).forEach { msg ->
            messagesJson.put(JSONObject().apply {
                put("role", if (msg.senderId == "user") "user" else "assistant")
                put("content", msg.content)
            })
        }
        messagesJson.put(JSONObject().apply {
            put("role", "user")
            put("content", prompt)
        })

        val requestBodyJson = JSONObject().apply {
            put("model", mappedModel)
            put("messages", messagesJson)
            put("stream", true)
        }

        val requestBody = requestBodyJson.toString().toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url("https://api.openai.com/v1/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .post(requestBody)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    emit("OpenAI Error: Code ${response.code}")
                    return@flow
                }
                response.body?.byteStream()?.bufferedReader()?.use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        if (line!!.startsWith("data: ")) {
                            val data = line!!.substring(6).trim()
                            if (data == "[DONE]") break
                            try {
                                val chunkJson = JSONObject(data)
                                val choices = chunkJson.getJSONArray("choices")
                                if (choices.length() > 0) {
                                    val delta = choices.getJSONObject(0).getJSONObject("delta")
                                    if (delta.has("content")) {
                                        emit(delta.getString("content"))
                                    }
                                }
                            } catch (e: Exception) {
                                // Skip parsing errors for incomplete chunks
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            emit("\n[Streaming Error: ${e.message}]")
        }
    }.flowOn(Dispatchers.IO)
}
