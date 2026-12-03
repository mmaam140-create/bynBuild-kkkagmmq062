package com.smartagent.app.agent

import com.smartagent.app.model.LocalModelSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object LocalModelsManager {

    fun curatedModels(): List<LocalModelSpec> = listOf(
        // خفيفة جداً — تعمل بسلاسة على أي هاتف (4GB+ RAM)
        LocalModelSpec(
            name = "Qwen2.5 0.5B Instruct",
            sizeTier = "صغير جداً",
            approxSize = "~400 MB",
            hfRepoSpec = "Qwen/Qwen2.5-0.5B-Instruct-GGUF:Q4_K_M",
            notes = "أخف نموذج سريع للتجربة الفورية على الهواتف الضعيفة"
        ),
        LocalModelSpec(
            name = "Qwen2.5 1.5B Instruct",
            sizeTier = "صغير",
            approxSize = "~1.0 GB",
            hfRepoSpec = "Qwen/Qwen2.5-1.5B-Instruct-GGUF:Q4_K_M",
            notes = "يدعم العربية والبرمجة بكفاءة ممتازة مقابل حجمه الصغير"
        ),
        LocalModelSpec(
            name = "SmolLM2 1.7B Instruct",
            sizeTier = "صغير",
            approxSize = "~1.1 GB",
            hfRepoSpec = "HuggingFaceTB/SmolLM2-1.7B-Instruct-GGUF:Q4_K_M",
            notes = "نموذج مدمج وسريع جداً للموبايل من Hugging Face"
        ),
        LocalModelSpec(
            name = "Dolphin 2.9.4 Gemma2 2B (غير مقيّد)",
            sizeTier = "صغير",
            approxSize = "~1.6 GB",
            hfRepoSpec = "itlwas/dolphin-2.9.4-gemma2-2b-Q4_K_M-GGUF",
            notes = "نسخة Dolphin مفتوحة بدون قيود سحابية بحجم مناسب للهاتف"
        ),

        // متوسطة — متوازنة للهواتف الحديثة (6GB-8GB RAM)
        LocalModelSpec(
            name = "Llama 3.2 3B Instruct",
            sizeTier = "متوسط",
            approxSize = "~2.0 GB",
            hfRepoSpec = "bartowski/Llama-3.2-3B-Instruct-GGUF:Q4_K_M",
            notes = "توازن رائع بين السرعة والذكاء على الهواتف"
        ),
        LocalModelSpec(
            name = "Qwen2.5 Coder 3B",
            sizeTier = "متوسط (برمجة)",
            approxSize = "~2.0 GB",
            hfRepoSpec = "Qwen/Qwen2.5-Coder-3B-Instruct-GGUF:Q4_K_M",
            notes = "مخصص لكتابة وتصحيح الأكواد أوفلاين مع محرر الأكواد"
        ),
        LocalModelSpec(
            name = "Phi-3.5 Mini 3.8B",
            sizeTier = "متوسط",
            approxSize = "~2.4 GB",
            hfRepoSpec = "bartowski/Phi-3.5-mini-instruct-GGUF:Q4_K_M",
            notes = "قوي في المنطق والتحليل بحجم متوسط"
        ),

        // كبيرة وقوية — للهواتف 12GB+ RAM أو اللابتوب
        LocalModelSpec(
            name = "Dolphin 2.9.2 Qwen2 7B (غير مقيّد)",
            sizeTier = "كبير",
            approxSize = "~4.7 GB",
            hfRepoSpec = "itlwas/dolphin-2.9.2-qwen2-7b-Q4_K_M-GGUF",
            notes = "عربي ممتاز + بدون قيود سحابية"
        ),
        LocalModelSpec(
            name = "Dolphin 2.9.3 Mistral 7B 32K (غير مقيّد)",
            sizeTier = "كبير",
            approxSize = "~4.4 GB",
            hfRepoSpec = "itlwas/dolphin-2.9.3-mistral-7B-32k-Q4_K_M-GGUF",
            notes = "سياق طويل 32K وأداء قوي في التحليل والبرمجة"
        ),
        LocalModelSpec(
            name = "Dolphin 2.9 Llama3 8B (غير مقيّد)",
            sizeTier = "كبير",
            approxSize = "~4.9 GB",
            hfRepoSpec = "bartowski/dolphin-2.9-llama3-8b-GGUF:Q4_K_M",
            notes = "أحد أقوى نماذج Dolphin المحلية المفتوحة"
        )
    )

    fun buildInstallLlamaCppCommand(): String = listOf(
        "pkg update -y && pkg install -y git cmake clang libcurl",
        "(test -d ~/llama.cpp || git clone https://github.com/ggml-org/llama.cpp.git ~/llama.cpp)",
        "cmake -S ~/llama.cpp -B ~/llama.cpp/build -DLLAMA_CURL=ON",
        "cmake --build ~/llama.cpp/build -j\$(nproc) --target llama-server llama-cli",
        "echo '[✓] llama-server جاهز في ~/llama.cpp/build/bin/llama-server'"
    ).joinToString(" && ")

    fun buildDownloadAndServeCommand(hfRepoSpec: String): String {
        val safeSpec = hfRepoSpec.trim().replace("'", "")
        return listOf(
            "if [ ! -x ~/llama.cpp/build/bin/llama-server ]; then",
            "  echo '[+] جاري تثبيت وبناء llama.cpp لأول مرة...'",
            "  pkg update -y && pkg install -y git cmake clang libcurl",
            "  (test -d ~/llama.cpp || git clone https://github.com/ggml-org/llama.cpp.git ~/llama.cpp)",
            "  cmake -S ~/llama.cpp -B ~/llama.cpp/build -DLLAMA_CURL=ON",
            "  cmake --build ~/llama.cpp/build -j\$(nproc) --target llama-server",
            "fi",
            "echo '[+] جاري تحميل وتشغيل النموذج المحلي على http://127.0.0.1:8080 ...'",
            "~/llama.cpp/build/bin/llama-server -hf '$safeSpec' --host 127.0.0.1 --port 8080 -c 4096"
        ).joinToString("\n")
    }

    /**
     * Live search on Hugging Face Hub for public GGUF models (no API key required).
     */
    suspend fun searchHuggingFaceGguf(query: String): List<String> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim().ifBlank { "dolphin gguf" }, "UTF-8")
        val url = "https://huggingface.co/api/models?search=$q&filter=gguf&sort=downloads&direction=-1&limit=25"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("فشل البحث في Hugging Face (رمز $code)")
            }
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val arr = JSONArray(body)
            val ids = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val gated = obj.optBoolean("gated", false)
                if (id.isNotBlank() && !gated) {
                    ids.add(id)
                }
            }
            ids.distinct()
        } finally {
            conn.disconnect()
        }
    }
}
