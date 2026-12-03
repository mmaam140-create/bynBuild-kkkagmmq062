package com.smartagent.app.data

import android.content.Context
import com.smartagent.app.model.LearnedSkill
import com.smartagent.app.model.MemoryEntry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Hermes-style persistent memory & procedural skill store.
 * Saves learned facts and reusable procedures locally inside the app so the agent
 * learns, understands user context, and improves across conversations.
 */
class AgentMemoryStore(context: Context) {
    private val brainDir = File(context.filesDir, "hermes_brain").apply {
        if (!exists()) mkdirs()
    }
    private val memoriesFile = File(brainDir, "memories.json")
    private val skillsFile = File(brainDir, "skills.json")

    fun loadMemories(): MutableList<MemoryEntry> {
        if (!memoriesFile.exists()) return mutableListOf()
        return runCatching {
            val arr = JSONArray(memoriesFile.readText(Charsets.UTF_8))
            val list = mutableListOf<MemoryEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(
                    MemoryEntry(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        category = o.optString("category", "عام"),
                        fact = o.optString("fact"),
                        timestamp = o.optLong("timestamp", System.currentTimeMillis())
                    )
                )
            }
            list
        }.getOrDefault(mutableListOf())
    }

    fun addMemory(category: String, fact: String) {
        val cleanFact = fact.trim()
        if (cleanFact.isBlank()) return
        val list = loadMemories()
        if (list.any { it.fact.equals(cleanFact, ignoreCase = true) }) return
        list.add(0, MemoryEntry(UUID.randomUUID().toString(), category.ifBlank { "عام" }, cleanFact))
        saveMemories(list.take(60))
    }

    fun clearMemories() {
        if (memoriesFile.exists()) memoriesFile.delete()
    }

    private fun saveMemories(list: List<MemoryEntry>) {
        val arr = JSONArray()
        list.forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("category", m.category)
                    .put("fact", m.fact)
                    .put("timestamp", m.timestamp)
            )
        }
        memoriesFile.writeText(arr.toString(2), Charsets.UTF_8)
    }

    fun loadSkills(): MutableList<LearnedSkill> {
        if (!skillsFile.exists()) return mutableListOf()
        return runCatching {
            val arr = JSONArray(skillsFile.readText(Charsets.UTF_8))
            val list = mutableListOf<LearnedSkill>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(
                    LearnedSkill(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        name = o.optString("name"),
                        trigger = o.optString("trigger"),
                        procedure = o.optString("procedure"),
                        timestamp = o.optLong("timestamp", System.currentTimeMillis())
                    )
                )
            }
            list
        }.getOrDefault(mutableListOf())
    }

    fun addOrUpdateSkill(name: String, trigger: String, procedure: String) {
        val cleanName = name.trim()
        val cleanProc = procedure.trim()
        if (cleanName.isBlank() || cleanProc.isBlank()) return
        val list = loadSkills()
        list.removeAll { it.name.equals(cleanName, ignoreCase = true) }
        list.add(0, LearnedSkill(UUID.randomUUID().toString(), cleanName, trigger.trim(), cleanProc))
        saveSkills(list.take(40))
    }

    fun clearSkills() {
        if (skillsFile.exists()) skillsFile.delete()
    }

    private fun saveSkills(list: List<LearnedSkill>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("trigger", s.trigger)
                    .put("procedure", s.procedure)
                    .put("timestamp", s.timestamp)
            )
        }
        skillsFile.writeText(arr.toString(2), Charsets.UTF_8)
    }

    fun buildContextBlock(): String {
        val mems = loadMemories().take(20)
        val skills = loadSkills().take(12)
        if (mems.isEmpty() && skills.isEmpty()) return ""
        return buildString {
            if (mems.isNotEmpty()) {
                append("ذاكرة الوكيل طويلة المدى (حقائق تعلمها عن المستخدم وبيئته):\n")
                mems.forEach { m -> append("- [${m.category}] ${m.fact}\n") }
            }
            if (skills.isNotEmpty()) {
                append("\nالمهارات المكتسبة (إجراءات تعلمها الوكيل سابقاً):\n")
                skills.forEach { s ->
                    append("- مهارة (${s.name}) عند [${s.trigger}]: ${s.procedure}\n")
                }
            }
        }.trim()
    }
}
