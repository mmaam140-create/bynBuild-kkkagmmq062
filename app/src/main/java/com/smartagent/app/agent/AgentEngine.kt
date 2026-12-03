package com.smartagent.app.agent

import com.smartagent.app.data.ToolCatalog
import com.smartagent.app.data.WorkspaceEditorStore
import com.smartagent.app.model.AgentAction
import org.json.JSONObject

object AgentEngine {

    data class MemoryUpdate(val category: String, val fact: String)
    data class SkillUpdate(val name: String, val trigger: String, val procedure: String)

    data class ParsedResponse(
        val thought: String,
        val cleanText: String,
        val action: AgentAction?,
        val memoriesToSave: List<MemoryUpdate>,
        val skillsToSave: List<SkillUpdate>
    )

    fun buildSystemPrompt(
        userExtraPrompt: String,
        missingSummary: String,
        dockerHost: String,
        hermesMemoryBlock: String
    ): String {
        val base = """
أنت «وكيل هرمز» على أندرويد (Termux + Ubuntu proot + Docker). أجب بالعربية بدقة واقتصاد في الكلمات.
المنهج:
1) حلّل باختصار داخل <thought>...</thought> (تحديد الهدف، الأداة الأنسب، التحقق).
2) احفظ الحقائق المهمة بـ ```save_memory
{"category":"...","fact":"..."}``` والمهارات بـ ```save_skill
{"name":"...","trigger":"...","procedure":"..."}```.
3) عند الحاجة للتنفيذ أضف كتلة ```agent_action``` واحدة فقط:
- فحص: {"action":"check_tools","label":"...","tools":["rg","git","python3"]}
- تثبيت: {"action":"install_tool","label":"...","command":"..."}
- كود: {"action":"write_and_run","label":"...","filename":"task.py","code":"...","background":true}
- Docker: {"action":"docker_status","label":"فحص Docker"} أو {"action":"docker_run","label":"...","command":"..."}
- أمر: {"action":"run_command","label":"...","command":"...","background":true}
استخدم `rg` للبحث السريع في الكود بدل قراءة ملفات كاملة لتوفير التوكن، ولا تقترح أوامر تدميرية.
        """.trimIndent()

        val parts = mutableListOf(base)
        if (hermesMemoryBlock.isNotBlank()) parts.add(hermesMemoryBlock)
        if (dockerHost.isNotBlank()) parts.add("خادم Docker المُعدّ (DOCKER_HOST): $dockerHost")
        if (missingSummary.isNotBlank()) parts.add("حالة الأدوات الحالية على الجهاز:\n$missingSummary")
        if (userExtraPrompt.isNotBlank()) parts.add("توجيهات إضافية من المستخدم:\n$userExtraPrompt")
        return parts.joinToString("\n\n")
    }

    fun parseResponse(raw: String, dockerHost: String, editorStore: WorkspaceEditorStore? = null): ParsedResponse {
        var working = raw

        // 1. Extract <thought>...</thought> or <think>...</think>
        val thoughtRegex = Regex("<(?:thought|think)>([\\s\\S]*?)</(?:thought|think)>", RegexOption.IGNORE_CASE)
        val thoughts = mutableListOf<String>()
        thoughtRegex.findAll(working).forEach { m ->
            val t = m.groupValues[1].trim()
            if (t.isNotBlank()) thoughts.add(t)
        }
        working = working.replace(thoughtRegex, "").trim()

        // 2. Extract save_memory blocks
        val memories = mutableListOf<MemoryUpdate>()
        val memRegex = Regex("```save_memory\\s*([\\s\\S]*?)```")
        memRegex.findAll(working).forEach { m ->
            runCatching {
                val obj = JSONObject(m.groupValues[1].trim())
                val fact = obj.optString("fact").trim()
                if (fact.isNotBlank()) {
                    memories.add(MemoryUpdate(obj.optString("category", "عام"), fact))
                }
            }
        }
        working = working.replace(memRegex, "").trim()

        // 3. Extract save_skill blocks
        val skills = mutableListOf<SkillUpdate>()
        val skillRegex = Regex("```save_skill\\s*([\\s\\S]*?)```")
        skillRegex.findAll(working).forEach { m ->
            runCatching {
                val obj = JSONObject(m.groupValues[1].trim())
                val name = obj.optString("name").trim()
                val proc = obj.optString("procedure").trim()
                if (name.isNotBlank() && proc.isNotBlank()) {
                    skills.add(SkillUpdate(name, obj.optString("trigger", "عام"), proc))
                }
            }
        }
        working = working.replace(skillRegex, "").trim()

        // 4. Extract agent_action block
        val actRegex = Regex("```agent_action\\s*([\\s\\S]*?)```")
        val actMatch = actRegex.find(working)
        var action: AgentAction? = null
        if (actMatch != null) {
            val jsonStr = actMatch.groupValues[1].trim()
            working = working.replace(actMatch.value, "").trim()
            action = runCatching {
                val obj = JSONObject(jsonStr)
                val type = obj.optString("action", "run_command")
                val label = obj.optString("label", "تنفيذ إجراء الوكيل")
                when (type) {
                    "check_tools" -> {
                        val arr = obj.optJSONArray("tools")
                        val tools = mutableListOf<String>()
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val item = arr.optString(i).trim()
                                if (item.isNotBlank()) tools.add(item)
                            }
                        }
                        val cmd = ToolCatalog.buildAuditScript(
                            if (tools.isNotEmpty()) tools else listOf("docker", "git", "python3", "nuclei"),
                            dockerHost
                        )
                        AgentAction(type = type, label = label, command = cmd, background = true)
                    }
                    "docker_status" -> AgentAction(
                        type = type,
                        label = label,
                        command = ToolCatalog.buildDockerHealthScript(dockerHost),
                        background = true
                    )
                    "docker_run", "docker_pull" -> {
                        val rawCmd = obj.optString("command").trim()
                        if (rawCmd.isBlank()) null
                        else AgentAction(
                            type = type,
                            label = label,
                            command = ToolCatalog.withDockerEnv(rawCmd, dockerHost),
                            background = false
                        )
                    }
                    "write_and_run" -> {
                        val fname = obj.optString("filename", "agent_script.sh").trim()
                        val code = obj.optString("code").trim()
                        val runner = obj.optString("runner").trim().ifBlank { null }
                        if (code.isBlank() || editorStore == null) null
                        else {
                            val saved = editorStore.saveFile(fname, code)
                            val runCmd = editorStore.buildTermuxRunCommand(saved, code, runner)
                            AgentAction(
                                type = "write_and_run",
                                label = "$label ($saved)",
                                command = ToolCatalog.withDockerEnv(runCmd, dockerHost),
                                background = obj.optBoolean("background", false)
                            )
                        }
                    }
                    "install_tool" -> {
                        val cmd = obj.optString("command").trim()
                        if (cmd.isBlank()) null
                        else AgentAction(type = type, label = label, command = cmd, background = false)
                    }
                    else -> {
                        val cmd = obj.optString("command").trim()
                        val bg = obj.optBoolean("background", false)
                        if (cmd.isBlank()) null
                        else AgentAction(type = "run_command", label = label, command = cmd, background = bg)
                    }
                }
            }.getOrNull()
        }

        return ParsedResponse(
            thought = thoughts.joinToString("\n\n"),
            cleanText = working.ifBlank { "تم تحليل الطلب وتجهيز الخطوة التالية:" },
            action = action,
            memoriesToSave = memories,
            skillsToSave = skills
        )
    }
}
