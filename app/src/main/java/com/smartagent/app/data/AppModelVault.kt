package com.smartagent.app.data

import android.content.Context
import com.smartagent.app.model.DownloadedModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * In-app local GGUF model vault.
 * Downloads and stores .gguf models directly inside the app's own directory
 * (/sdcard/Android/data/com.smartagent.app/files/models) so the app owns and manages them.
 */
class AppModelVault(context: Context) {
    val modelsDir: File = (context.getExternalFilesDir("models") ?: File(context.filesDir, "models")).apply {
        if (!exists()) mkdirs()
    }

    fun listStoredModels(): List<DownloadedModel> =
        modelsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".gguf", ignoreCase = true) && it.length() > 1_000_000L }
            ?.sortedByDescending { it.lastModified() }
            ?.map {
                DownloadedModel(
                    fileName = it.name,
                    absolutePath = it.absolutePath,
                    sizeMb = (it.length() / (1024L * 1024L)).coerceAtLeast(1L)
                )
            }
            ?: emptyList()

    fun deleteModel(fileName: String): Boolean {
        val f = File(modelsDir, fileName)
        return f.exists() && f.delete()
    }

    /**
     * Resolves a Hugging Face repo spec (e.g. "Qwen/Qwen2.5-1.5B-Instruct-GGUF:Q4_K_M")
     * to a direct .gguf file URL and downloads it directly into the app's local models folder.
     */
    suspend fun downloadGgufIntoApp(
        hfRepoSpec: String,
        onProgress: (percent: Int, downloadedMb: Long, totalMb: Long) -> Unit
    ): DownloadedModel = withContext(Dispatchers.IO) {
        val parts = hfRepoSpec.trim().split(":")
        val repoId = parts[0].trim()
        val preferredQuant = parts.getOrNull(1)?.trim().orEmpty().ifBlank { "Q4_K_M" }

        val ggufPath = resolveBestGgufPath(repoId, preferredQuant)
        val fileName = ggufPath.substringAfterLast('/')
        val downloadUrl = "https://huggingface.co/$repoId/resolve/main/$ggufPath"

        val targetFile = File(modelsDir, fileName)
        val tempFile = File(modelsDir, "$fileName.part")

        val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 20_000
            readTimeout = 60_000
            setRequestProperty("User-Agent", "SmartAgent-Android/1.0")
        }

        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("فشل تنزيل النموذج من Hugging Face (رمز $code)")
            }
            val totalBytes = conn.contentLengthLong
            val totalMb = if (totalBytes > 0) totalBytes / (1024L * 1024L) else 0L
            var downloaded = 0L
            var lastReportedPct = -1

            BufferedInputStream(conn.inputStream, 64 * 1024).use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val pct = if (totalBytes > 0) ((downloaded * 100L) / totalBytes).toInt() else -1
                        if (pct != lastReportedPct || downloaded % (4L * 1024L * 1024L) < 65536L) {
                            lastReportedPct = pct
                            onProgress(pct, downloaded / (1024L * 1024L), totalMb)
                        }
                    }
                    output.flush()
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            DownloadedModel(
                fileName = targetFile.name,
                absolutePath = targetFile.absolutePath,
                sizeMb = (targetFile.length() / (1024L * 1024L)).coerceAtLeast(1L)
            )
        } catch (e: Exception) {
            if (tempFile.exists()) tempFile.delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }

    private fun resolveBestGgufPath(repoId: String, preferredQuant: String): String {
        val treeUrl = "https://huggingface.co/api/models/$repoId/tree/main"
        val conn = (URL(treeUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("تعذر قراءة ملفات المستودع $repoId (رمز $code)")
            }
            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            val arr = JSONArray(body)
            val ggufs = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val path = obj.optString("path").trim()
                if (path.endsWith(".gguf", ignoreCase = true) && !path.contains("mmproj", ignoreCase = true)) {
                    ggufs.add(path)
                }
            }
            if (ggufs.isEmpty()) {
                throw IllegalStateException("لم يُعثر على ملف .gguf داخل المستودع $repoId")
            }
            return ggufs.firstOrNull { it.contains(preferredQuant, ignoreCase = true) }
                ?: ggufs.firstOrNull { it.contains("q4_k_m", ignoreCase = true) }
                ?: ggufs.firstOrNull { it.contains("q4_0", ignoreCase = true) }
                ?: ggufs.first()
        } finally {
            conn.disconnect()
        }
    }

    fun buildServeLocalFileCommand(model: DownloadedModel): String {
        val safePath = model.absolutePath.replace("'", "")
        return listOf(
            "if [ ! -x ~/llama.cpp/build/bin/llama-server ]; then",
            "  echo '[+] جاري تثبيت محرك llama-server لأول مرة...'",
            "  pkg update -y && pkg install -y git cmake clang",
            "  (test -d ~/llama.cpp || git clone https://github.com/ggml-org/llama.cpp.git ~/llama.cpp)",
            "  cmake -S ~/llama.cpp -B ~/llama.cpp/build -DGGML_NATIVE=ON",
            "  cmake --build ~/llama.cpp/build -j\$(nproc) --target llama-server",
            "fi",
            "echo '[+] تشغيل النموذج المحفوظ داخل التطبيق: ${model.fileName}'",
            "~/llama.cpp/build/bin/llama-server -m '$safePath' --host 127.0.0.1 --port 8080 -c 4096"
        ).joinToString("\n")
    }
}
