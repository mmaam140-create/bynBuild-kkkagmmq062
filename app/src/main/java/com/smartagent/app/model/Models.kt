package com.smartagent.app.model

enum class ApiProvider(
    val id: String,
    val displayName: String,
    val defaultEndpoint: String,
    val defaultModel: String,
    val isGemini: Boolean = false,
    val isLocal: Boolean = false
) {
    DEEPSEEK(
        id = "deepseek",
        displayName = "DeepSeek",
        defaultEndpoint = "https://api.deepseek.com/chat/completions",
        defaultModel = "deepseek-chat"
    ),
    LOCAL_LLAMA(
        id = "local_llama",
        displayName = "نموذج محلي (مخزن التطبيق / llama.cpp)",
        defaultEndpoint = "http://127.0.0.1:8080/v1/chat/completions",
        defaultModel = "local-model",
        isLocal = true
    ),
    OLLAMA_LOCAL(
        id = "ollama_local",
        displayName = "Ollama محلي (127.0.0.1:11434)",
        defaultEndpoint = "http://127.0.0.1:11434/v1/chat/completions",
        defaultModel = "dolphin-mistral",
        isLocal = true
    ),
    GEMINI(
        id = "gemini",
        displayName = "Google Gemini (مجاني)",
        defaultEndpoint = "https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent",
        defaultModel = "gemini-2.5-flash",
        isGemini = true
    ),
    GROQ(
        id = "groq",
        displayName = "Groq (مجاني سريع)",
        defaultEndpoint = "https://api.groq.com/openai/v1/chat/completions",
        defaultModel = "llama-3.3-70b-versatile"
    ),
    OPENROUTER(
        id = "openrouter",
        displayName = "OpenRouter (نماذج :free)",
        defaultEndpoint = "https://openrouter.ai/api/v1/chat/completions",
        defaultModel = "deepseek/deepseek-chat:free"
    ),
    GITHUB_MODELS(
        id = "github_models",
        displayName = "GitHub Models (مجاني)",
        defaultEndpoint = "https://models.github.ai/inference/chat/completions",
        defaultModel = "openai/gpt-4o-mini"
    ),
    MISTRAL(
        id = "mistral",
        displayName = "Mistral AI (طبقة مجانية)",
        defaultEndpoint = "https://api.mistral.ai/v1/chat/completions",
        defaultModel = "mistral-small-latest"
    ),
    HUGGINGFACE(
        id = "huggingface",
        displayName = "Hugging Face Router (مجاني)",
        defaultEndpoint = "https://router.huggingface.co/v1/chat/completions",
        defaultModel = "meta-llama/Llama-3.1-8B-Instruct"
    ),
    CEREBRAS(
        id = "cerebras",
        displayName = "Cerebras (مجاني فائق السرعة)",
        defaultEndpoint = "https://api.cerebras.ai/v1/chat/completions",
        defaultModel = "llama-3.3-70b"
    ),
    OPENAI(
        id = "openai",
        displayName = "OpenAI",
        defaultEndpoint = "https://api.openai.com/v1/chat/completions",
        defaultModel = "gpt-4o-mini"
    ),
    CUSTOM(
        id = "custom",
        displayName = "مخصص (OpenAI-Compatible)",
        defaultEndpoint = "https://api.example.com/v1/chat/completions",
        defaultModel = "gpt-4o-mini"
    );

    companion object {
        fun fromId(id: String?): ApiProvider =
            entries.firstOrNull { it.id == id } ?: DEEPSEEK
    }
}

data class FreeProviderPreset(
    val title: String,
    val subtitle: String,
    val provider: ApiProvider,
    val model: String,
    val signupUrl: String
)

data class LocalModelSpec(
    val name: String,
    val sizeTier: String,
    val approxSize: String,
    val hfRepoSpec: String,
    val notes: String
)

data class DownloadedModel(
    val fileName: String,
    val absolutePath: String,
    val sizeMb: Long
)

data class MemoryEntry(
    val id: String,
    val category: String,
    val fact: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class LearnedSkill(
    val id: String,
    val name: String,
    val trigger: String,
    val procedure: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class ApiConfig(
    val provider: ApiProvider = ApiProvider.DEEPSEEK,
    val apiKey: String = "",
    val endpoint: String = ApiProvider.DEEPSEEK.defaultEndpoint,
    val model: String = ApiProvider.DEEPSEEK.defaultModel,
    val systemPrompt: String = "",
    val dockerHost: String = "",
    val proxyAddress: String = "",
    val sshTarget: String = "",
    val temperature: Double = 0.4
)

enum class MessageRole { USER, ASSISTANT, SYSTEM_LOG }

data class AgentAction(
    val type: String,
    val label: String,
    val command: String,
    val background: Boolean = false,
    val executed: Boolean = false
)

data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val content: String,
    val thought: String = "",
    val action: AgentAction? = null,
    val timestamp: Long = System.currentTimeMillis()
)

enum class ToolState { UNKNOWN, INSTALLED, MISSING }

data class ToolSpec(
    val name: String,
    val binary: String,
    val category: String,
    val description: String,
    val installCommand: String,
    val dockerFallback: String? = null,
    var state: ToolState = ToolState.UNKNOWN
)

data class CommandResult(
    val requestId: Int,
    val stdout: String,
    val stderr: String,
    val exitCode: Int
)

enum class ExecutionBackend(val label: String) {
    TERMUX("Termux الأصلي"),
    PROOT_UBUNTU("Linux Ubuntu (proot)"),
    INTERNAL_SHELL("الطرفية المدمجة داخل التطبيق"),
    REMOTE_SSH("خادم لينكس بعيد (SSH)")
}
