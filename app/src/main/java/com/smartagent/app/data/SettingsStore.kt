package com.smartagent.app.data

import android.content.Context
import com.smartagent.app.model.ApiConfig
import com.smartagent.app.model.ApiProvider
import org.json.JSONArray

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("smart_agent_prefs", Context.MODE_PRIVATE)

    fun load(): ApiConfig {
        val provider = ApiProvider.fromId(prefs.getString("provider", ApiProvider.DEEPSEEK.id))
        return ApiConfig(
            provider = provider,
            apiKey = prefs.getString("api_key", "") ?: "",
            endpoint = prefs.getString("endpoint", provider.defaultEndpoint) ?: provider.defaultEndpoint,
            model = prefs.getString("model", provider.defaultModel) ?: provider.defaultModel,
            systemPrompt = prefs.getString("system_prompt", "") ?: "",
            dockerHost = prefs.getString("docker_host", "") ?: "",
            proxyAddress = prefs.getString("proxy_address", "") ?: "",
            sshTarget = prefs.getString("ssh_target", "") ?: "",
            temperature = prefs.getFloat("temperature", 0.4f).toDouble()
        )
    }

    fun save(config: ApiConfig) {
        prefs.edit()
            .putString("provider", config.provider.id)
            .putString("api_key", config.apiKey.trim())
            .putString("endpoint", config.endpoint.trim())
            .putString("model", config.model.trim())
            .putString("system_prompt", config.systemPrompt.trim())
            .putString("docker_host", config.dockerHost.trim())
            .putString("proxy_address", config.proxyAddress.trim())
            .putString("ssh_target", config.sshTarget.trim())
            .putFloat("temperature", config.temperature.toFloat())
            .apply()
    }

    fun loadSavedModels(): MutableList<String> {
        val raw = prefs.getString("saved_models_json", null) ?: return mutableListOf()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val m = arr.optString(i).trim()
                if (m.isNotBlank()) list.add(m)
            }
            list
        }.getOrDefault(mutableListOf())
    }

    fun saveModels(models: List<String>) {
        val arr = JSONArray()
        models.distinct().take(120).forEach { arr.put(it) }
        prefs.edit().putString("saved_models_json", arr.toString()).apply()
    }
}
