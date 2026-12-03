package com.smartagent.app.agent

import com.smartagent.app.model.ApiProvider
import com.smartagent.app.model.FreeProviderPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL

object FreeProvidersDiscovery {

    data class ReachabilityResult(
        val preset: FreeProviderPreset,
        val reachable: Boolean,
        val latencyMs: Long
    )

    fun curatedFreeProviders(): List<FreeProviderPreset> = listOf(
        FreeProviderPreset(
            title = "Mistral AI (طبقة مجانية — Experiment)",
            subtitle = "سجّل مجاناً لتحصل على مفتاح API • نموذج mistral-small-latest",
            provider = ApiProvider.MISTRAL,
            model = "mistral-small-latest",
            signupUrl = "https://console.mistral.ai/api-keys/"
        ),
        FreeProviderPreset(
            title = "OpenRouter (أكثر من 25 نموذجاً مجانياً :free)",
            subtitle = "سجّل مجاناً بمفتاح واحد لعدة نماذج DeepSeek وLlama وQwen",
            provider = ApiProvider.OPENROUTER,
            model = "deepseek/deepseek-chat:free",
            signupUrl = "https://openrouter.ai/keys"
        ),
        FreeProviderPreset(
            title = "Google Gemini (مجاني — AI Studio)",
            subtitle = "طبقة مجانية بدون بطاقة • نموذج gemini-2.5-flash",
            provider = ApiProvider.GEMINI,
            model = "gemini-2.5-flash",
            signupUrl = "https://aistudio.google.com/apikey"
        ),
        FreeProviderPreset(
            title = "Groq (مجاني فائق السرعة)",
            subtitle = "سجّل مجاناً واحصل على مفتاح فوري • llama-3.3-70b-versatile",
            provider = ApiProvider.GROQ,
            model = "llama-3.3-70b-versatile",
            signupUrl = "https://console.groq.com/keys"
        ),
        FreeProviderPreset(
            title = "GitHub Models (مجاني بحساب GitHub)",
            subtitle = "بدون بطاقة باستخدام GitHub Token (صلاحية models:read)",
            provider = ApiProvider.GITHUB_MODELS,
            model = "openai/gpt-4o-mini",
            signupUrl = "https://github.com/settings/tokens"
        ),
        FreeProviderPreset(
            title = "Cerebras Inference (مجاني سريع)",
            subtitle = "حصة يومية مجانية بدون بطاقة • متوافق مع OpenAI",
            provider = ApiProvider.CEREBRAS,
            model = "llama-3.3-70b",
            signupUrl = "https://cloud.cerebras.ai/"
        ),
        FreeProviderPreset(
            title = "Hugging Face Router (مجاني)",
            subtitle = "سجّل مجاناً واستخرج Access Token لتشغيل عشرات النماذج المفتوحة",
            provider = ApiProvider.HUGGINGFACE,
            model = "meta-llama/Llama-3.1-8B-Instruct",
            signupUrl = "https://huggingface.co/settings/tokens"
        )
    )

    private fun openConn(urlStr: String, proxyAddress: String): HttpURLConnection {
        val url = URL(urlStr)
        val clean = proxyAddress.trim().removePrefix("http://").removePrefix("https://")
        if (clean.contains(":")) {
            val host = clean.substringBefore(":").trim()
            val port = clean.substringAfter(":").substringBefore("/").trim().toIntOrNull()
            if (host.isNotBlank() && port != null && port in 1..65535) {
                return url.openConnection(Proxy(Proxy.Type.HTTP, InetSocketAddress(host, port))) as HttpURLConnection
            }
        }
        return url.openConnection() as HttpURLConnection
    }

    /**
     * Checks live reachability of every free-tier provider from the user's current network
     * so the user knows immediately which providers work directly and which need a proxy.
     */
    suspend fun checkProvidersReachability(proxyAddress: String = ""): List<ReachabilityResult> = withContext(Dispatchers.IO) {
        curatedFreeProviders().map { preset ->
            val probeUrl = preset.provider.defaultEndpoint
                .replace("{model}", preset.model)
                .substringBefore("/chat/completions")
                .substringBefore(":generateContent")
            val start = System.currentTimeMillis()
            val ok = runCatching {
                val conn = openConn(probeUrl, proxyAddress).apply {
                    requestMethod = "HEAD"
                    connectTimeout = 5_000
                    readTimeout = 5_000
                }
                try {
                    val code = conn.responseCode
                    code in 200..499 && code != 403
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(false)
            ReachabilityResult(preset, ok, (System.currentTimeMillis() - start).coerceAtLeast(1L))
        }
    }

    suspend fun fetchLiveOpenRouterFreeModels(proxyAddress: String = ""): List<String> = withContext(Dispatchers.IO) {
        val conn = openConn("https://openrouter.ai/api/v1/models", proxyAddress).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("فشل جلب القائمة الحية (رمز $code)")
            }
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val data = JSONObject(body).optJSONArray("data") ?: return@withContext emptyList()
            val freeIds = mutableListOf<String>()
            for (i in 0 until data.length()) {
                val obj = data.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val pricing = obj.optJSONObject("pricing")
                val pPrompt = pricing?.optString("prompt")?.toDoubleOrNull()
                val pComp = pricing?.optString("completion")?.toDoubleOrNull()
                if (id.isNotBlank() && ((pPrompt == 0.0 && pComp == 0.0) || id.endsWith(":free"))) {
                    freeIds.add(id)
                }
            }
            freeIds.distinct().take(35)
        } finally {
            conn.disconnect()
        }
    }
}
