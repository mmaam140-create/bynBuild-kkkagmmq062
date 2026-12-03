package com.smartagent.app.data

import android.content.Context
import com.smartagent.app.model.ToolSpec
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class CustomToolsStore(context: Context) {
    private val file = File(context.filesDir, "custom_tools.json")

    fun load(): List<ToolSpec> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            val out = mutableListOf<ToolSpec>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val bin = o.optString("binary").trim()
                if (bin.isBlank()) continue
                out.add(
                    ToolSpec(
                        name = o.optString("name", bin),
                        binary = bin,
                        category = o.optString("category", "مخصص"),
                        description = o.optString("description", "أداة مضافة ديناميكياً"),
                        installCommand = o.optString("installCommand", "pkg install -y $bin"),
                        dockerFallback = o.optString("dockerFallback").ifBlank { null }
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    fun addTool(tool: ToolSpec) {
        val current = load().filterNot { it.binary.equals(tool.binary, ignoreCase = true) }.toMutableList()
        current.add(0, tool)
        val arr = JSONArray()
        current.forEach { t ->
            arr.put(
                JSONObject()
                    .put("name", t.name)
                    .put("binary", t.binary)
                    .put("category", t.category)
                    .put("description", t.description)
                    .put("installCommand", t.installCommand)
                    .put("dockerFallback", t.dockerFallback ?: "")
            )
        }
        file.writeText(arr.toString(2), Charsets.UTF_8)
    }
}
