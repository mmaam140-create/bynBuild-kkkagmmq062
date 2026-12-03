package com.smartagent.app.data

import android.content.Context
import android.util.Base64
import java.io.File

class WorkspaceEditorStore(context: Context) {
    private val workspaceDir = File(context.filesDir, "code_workspace").apply {
        if (!exists()) mkdirs()
    }

    fun ensureDefaultFile(): String {
        val files = listFiles()
        if (files.isEmpty()) {
            val starter = "main.py"
            saveFile(
                starter,
                "# SmartAgent Code Workspace\n" +
                    "import os, platform\n\n" +
                    "print('SmartAgent + Termux Ready:', platform.machine())\n"
            )
            return starter
        }
        return files.first()
    }

    fun listFiles(): List<String> =
        workspaceDir.listFiles()
            ?.filter { it.isFile }
            ?.map { it.name }
            ?.sorted()
            ?: emptyList()

    fun readFile(name: String): String {
        val f = safeFile(name)
        return if (f.exists()) f.readText(Charsets.UTF_8) else ""
    }

    fun saveFile(name: String, content: String): String {
        val f = safeFile(name)
        f.writeText(content, Charsets.UTF_8)
        return f.name
    }

    fun deleteFile(name: String): Boolean {
        val f = safeFile(name)
        return f.exists() && f.delete()
    }

    private fun safeFile(rawName: String): File {
        val clean = rawName.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "script.sh" }
        return File(workspaceDir, clean)
    }

    fun buildTermuxRunCommand(fileName: String, content: String, customRunner: String? = null): String {
        val safeName = fileName.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "script.sh" }
        val b64 = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val ext = safeName.substringAfterLast('.', "").lowercase()
        val runCmd = if (!customRunner.isNullOrBlank()) {
            customRunner.replace("{file}", safeName)
        } else {
            when (ext) {
                "py" -> "python3 '$safeName'"
                "sh" -> "bash '$safeName'"
                "js", "mjs" -> "node '$safeName'"
                "c" -> "clang '$safeName' -o out_bin && ./out_bin"
                "cpp", "cc" -> "clang++ '$safeName' -o out_bin && ./out_bin"
                "go" -> "go run '$safeName'"
                "kt" -> "kotlinc '$safeName' -include-runtime -d out.jar && java -jar out.jar"
                "yml", "yaml" -> "docker compose -f '$safeName' config"
                else -> "bash '$safeName'"
            }
        }
        return "mkdir -p ~/smartagent_workspace && cd ~/smartagent_workspace && echo '$b64' | base64 -d > '$safeName' && $runCmd"
    }
}
