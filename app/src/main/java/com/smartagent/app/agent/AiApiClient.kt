package com.smartagent.app.agent

import com.smartagent.app.model.ApiConfig
import com.smartagent.app.model.ChatMessage
import com.smartagent.app.model.MessageRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.net.URLEncoder

class AiApiClient {

    suspend fun complete(
        config: ApiConfig,
        systemPrompt: String,
        history: List<ChatMessage>
    ): String = withContext(Dispatchers.IO) {
        val isLocalEndpoint = config.provider.isLocal ||
            config.endpoint.startsWith("http://127.0.0.1") ||
            config.endpoint.startsWith("http://localhost") ||
            config.endpoint.startsWith("http://192.168.") ||
            config.endpoint.startsWith("http://10.")
        if (!isLocalEndpoint) {
            require(config.apiKey.isNotBlank()) { "يرجى إدخال مفتاح API من الإعدادات أولاً." }
            require(config.endpoint.startsWith("https://")) { "يجب أن يبدأ رابط نقطة النهاية السحابي بـ https://" }
        }

        if (config.provider.isGemini) {
            callGemini(config, systemPrompt, history)
        } else {
            callOpenAiCompatible(config, systemPrompt, history)
        }
    }

    private fun openConn(url: URL, proxyAddress: String): HttpURLConnection {
        val clean = proxyAddress.trim().removePrefix("http://").removePrefix("https://")
        if (clean.contains(":")) {
            val host = clean.substringBefore(":").trim()
            val port = clean.substringAfter(":").substringBefore("/").trim().toIntOrNull()
            if (host.isNotBlank() && port != null && port in 1..65535) {
                val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress(host, port))
                return url.openConnection(proxy) as HttpURLConnection
            }
        }
        return url.openConnection() as HttpURLConnection
    }

    private fun callOpenAiCompatible(
        config: ApiConfig,
        systemPrompt: String,
        history: List<ChatMessage>
    ): String {
        val url = URL(config.endpoint)
        val conn = openConn(url, config.proxyAddress).apply {
            requestMethod = "POST"
            connectTimeout = 25_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (config.apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer ${config.apiKey}")
            if (config.provider.id == "openrouter") {
                setRequestProperty("X-Title", "SmartAgent Android")
            }
        }

        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        TokenOptimizer.compactHistoryForApi(history).forEach { (msgRole, text) ->
            val role = when (msgRole) {
                MessageRole.USER -> "user"
                MessageRole.ASSISTANT -> "assistant"
                MessageRole.SYSTEM_LOG -> "user"
            }
            messages.put(JSONObject().put("role", role).put("content", text))
        }

        val payload = JSONObject()
            .put("model", config.model)
            .put("messages", messages)
            .put("temperature", config.temperature)
            .put("stream", false)

        return executeJsonRequest(conn, payload.toString()) { body ->
            val root = JSONObject(body)
            val choices = root.optJSONArray("choices")
            val first = choices?.optJSONObject(0)
            val msgObj = first?.optJSONObject("message")
            val content = msgObj?.optString("content").orEmpty()
            val reasoning = msgObj?.optString("reasoning_content").orEmpty()
            if (reasoning.isNotBlank() && content.isNotBlank()) {
                "【ملخص التفكير】\n$reasoning\n\n$content"
            } else {
                content.ifBlank { reasoning }
            }
        }
    }

    private fun callGemini(
        config: ApiConfig,
        systemPrompt: String,
        history: List<ChatMessage>
    ): String {
        val encodedModel = URLEncoder.encode(config.model, "UTF-8")
        val encodedKey = URLEncoder.encode(config.apiKey, "UTF-8")
        val base = config.endpoint.replace("{model}", encodedModel)
        val fullUrl = if (base.contains("?")) "$base&key=$encodedKey" else "$base?key=$encodedKey"

        val conn = openConn(URL(fullUrl), config.proxyAddress).apply {
            requestMethod = "POST"
            connectTimeout = 25_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }

        val contents = JSONArray()
        TokenOptimizer.compactHistoryForApi(history).forEach { (msgRole, text) ->
            val role = if (msgRole == MessageRole.ASSISTANT) "model" else "user"
            val parts = JSONArray().put(JSONObject().put("text", text))
            contents.put(JSONObject().put("role", role).put("parts", parts))
        }

        val payload = JSONObject()
            .put("contents", contents)
            .put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
            .put(
                "generationConfig",
                JSONObject().put("temperature", config.temperature)
            )

        return executeJsonRequest(conn, payload.toString()) { body ->
            val root = JSONObject(body)
            val parts = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
            buildString {
                if (parts != null) {
                    for (i in 0 until parts.length()) {
                        append(parts.optJSONObject(i)?.optString("text").orEmpty())
                    }
                }
            }
        }
    }

    suspend fun fetchAvailableModels(config: ApiConfig): List<String> = withContext(Dispatchers.IO) {
        if (config.provider.isGemini) {
            val key = URLEncoder.encode(config.apiKey.trim(), "UTF-8")
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models?key=$key")
            val conn = openConn(url, config.proxyAddress).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode !in 200..299) return@withContext emptyList()
                val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                val arr = JSONObject(body).optJSONArray("models") ?: return@withContext emptyList()
                val list = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").removePrefix("models/").trim()
                    val methods = obj.optJSONArray("supportedGenerationMethods")?.toString().orEmpty()
                    if (name.isNotBlank() && (methods.isBlank() || methods.contains("generateContent"))) {
                        list.add(name)
                    }
                }
                return@withContext list.distinct().sorted()
            } finally {
                conn.disconnect()
            }
        }

        // OpenAI-compatible /models discovery
        val ep = config.endpoint.trim()
        val modelsUrlStr = when {
            ep.endsWith("/chat/completions") -> ep.removeSuffix("/chat/completions") + "/models"
            ep.contains("/v1/") -> ep.substringBefore("/v1/") + "/v1/models"
            else -> ep.trimEnd('/') + "/models"
        }
        val conn = openConn(URL(modelsUrlStr), config.proxyAddress).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            if (config.apiKey.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer ${config.apiKey.trim()}")
            }
        }
        try {
            if (conn.responseCode !in 200..299) return@withContext emptyList()
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val data = JSONObject(body).optJSONArray("data") ?: return@withContext emptyList()
            val list = mutableListOf<String>()
            for (i in 0 until data.length()) {
                val id = data.optJSONObject(i)?.optString("id")?.trim().orEmpty()
                if (id.isNotBlank()) list.add(id)
            }
            list.distinct().sorted()
        } finally {
            conn.disconnect()
        }
    }

    private fun executeJsonRequest(
        conn: HttpURLConnection,
        bodyJson: String,
        parser: (String) -> String
    ): String {
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(bodyJson)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { br -> br.readText() }
            }.orEmpty()

            if (code !in 200..299) {
                val errMsg = runCatching {
                    val obj = JSONObject(text)
                    obj.optJSONObject("error")?.optString("message")
                        ?.takeIf { it.isNotBlank() }
                        ?: obj.optString("message")
                }.getOrNull()
                throw IllegalStateException("خطأ من الخادم ($code): ${errMsg ?: text.take(200)}")
            }

            val reply = parser(text).trim()
            if (reply.isBlank()) throw IllegalStateException("استجابة فارغة من النموذج.")
            return reply
        } finally {
            conn.disconnect()
        }
    }
}
