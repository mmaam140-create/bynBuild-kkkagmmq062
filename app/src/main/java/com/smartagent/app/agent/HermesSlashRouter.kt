package com.smartagent.app.agent

import android.content.Context
import com.smartagent.app.data.AgentMemoryStore
import com.smartagent.app.data.AppModelVault
import com.smartagent.app.model.AgentAction
import com.smartagent.app.model.ApiConfig
import com.smartagent.app.model.ExecutionBackend
import com.smartagent.app.termux.InternalShellEngine
import com.smartagent.app.termux.LinuxEnvManager
import com.smartagent.app.termux.TermuxBridge

object HermesSlashRouter {

    sealed class SlashOutcome {
        data class Reply(val text: String, val action: AgentAction? = null) : SlashOutcome()
        data class InjectSkillPrompt(val expandedPrompt: String) : SlashOutcome()
        data object ClearChat : SlashOutcome()
    }

    fun handle(
        rawInput: String,
        context: Context,
        config: ApiConfig,
        backend: ExecutionBackend,
        memoryStore: AgentMemoryStore,
        modelVault: AppModelVault
    ): SlashOutcome? {
        val trimmed = rawInput.trim()
        if (!trimmed.startsWith("/")) return null

        val cmd = trimmed.substringBefore(" ").lowercase()
        val args = trimmed.substringAfter(" ", "").trim()

        return when (cmd) {
            "/help" -> SlashOutcome.Reply(
                text = listOf(
                    "⚡ أوامر وكيل هرمز الحقيقي (Hermes Slash Commands):",
                    "• /status — حالة النموذج والبيئة المعزولة والذاكرة",
                    "• /doctor — تشخيص شامل لبيئة Ubuntu المعزولة وTermux وHermes",
                    "• /setup-ubuntu — تنزيل وتثبيت Ubuntu + Hermes + كل الأدوات تلقائياً",
                    "• /skills — عرض كل المهارات المكتسبة (أو اكتب /اسم_المهارة لتشغيلها)",
                    "• /memory — عرض الحقائق المحفوظة في ذاكرة هرمز طويلة المدى",
                    "• /clear — مسح سجل المحادثة الحالية"
                ).joinToString("\n")
            )

            "/status" -> {
                val memCount = memoryStore.loadMemories().size
                val skillCount = memoryStore.loadSkills().size
                val modelsCount = modelVault.listStoredModels().size
                val termuxOk = if (TermuxBridge.isTermuxInstalled(context)) "مثبّت ✅" else "غير مثبّت ❌"
                val permOk = if (TermuxBridge.hasRunCommandPermission(context)) "ممنوحة ✅" else "غير ممنوحة ⚠️"
                SlashOutcome.Reply(
                    text = listOf(
                        "📊 حالة وكيل هرمز (v2.4):",
                        "• المزود والنموذج: ${config.provider.displayName} (${config.model})",
                        "• محرك التنفيذ النشط: ${backend.label}",
                        "• Termux: $termuxOk | صلاحية RUN_COMMAND: $permOk",
                        "• Shizuku: ${InternalShellEngine.isShizukuInstalled(context)} | AVF Terminal: ${InternalShellEngine.isAndroidLinuxTerminalInstalled(context)}",
                        "• الذاكرة: $memCount حقيقة | المهارات: $skillCount مهارة | النماذج المحلية: $modelsCount"
                    ).joinToString("\n")
                )
            }

            "/doctor" -> SlashOutcome.Reply(
                text = "🩺 تم تجهيز فحص `hermes doctor` الشامل لبيئة Ubuntu المعزولة وTermux وHermes CLI:",
                action = AgentAction(
                    type = "linux_setup",
                    label = "تشغيل تشخيص هرمز (Doctor)",
                    command = LinuxEnvManager.buildCheckLinuxCommand(),
                    background = true
                )
            )

            "/setup-ubuntu" -> SlashOutcome.Reply(
                text = "🐧 تم تجهيز المثبّت التلقائي الشامل للبيئة المعزولة (Ubuntu proot + Hermes Agent + Go/Python/Security Tools):",
                action = AgentAction(
                    type = "linux_setup",
                    label = "تثبيت البيئة المعزولة الكاملة (Ubuntu + Hermes + الأدوات)",
                    command = LinuxEnvManager.buildAutoSetupUbuntuCommand(),
                    background = false
                )
            )

            "/memory" -> {
                val mems = memoryStore.loadMemories()
                val text = if (mems.isEmpty()) {
                    "🧠 ذاكرة هرمز فارغة حالياً — سيتعلم الوكيل تلقائياً أثناء محادثاتك."
                } else {
                    "🧠 ذاكرة هرمز (${mems.size}):\n" + mems.take(20).joinToString("\n") { "• [${it.category}] ${it.fact}" }
                }
                SlashOutcome.Reply(text = text)
            }

            "/skills" -> {
                val skills = memoryStore.loadSkills()
                val text = if (skills.isEmpty()) {
                    "⚡ لا توجد مهارات مكتسبة بعد — عندما ينجح الوكيل في حل مهمة سيحفظها تلقائياً كمهارة."
                } else {
                    "⚡ مهارات هرمز المكتسبة (${skills.size}):\n" + skills.take(15).joinToString("\n") { "• /${it.name.replace(" ", "-")} — ${it.trigger}: ${it.procedure}" }
                }
                SlashOutcome.Reply(text = text)
            }

            "/clear" -> SlashOutcome.ClearChat

            else -> {
                val slug = cmd.removePrefix("/")
                val matchedSkill = memoryStore.loadSkills().firstOrNull {
                    it.name.replace(" ", "-").equals(slug, ignoreCase = true) ||
                        it.name.equals(slug, ignoreCase = true)
                }
                if (matchedSkill != null) {
                    val prompt = "[تفعيل مهارة هرمز: ${matchedSkill.name}]\nالإجراء المحفوظ: ${matchedSkill.procedure}\nالطلب: ${args.ifBlank { "نفّذ هذه المهارة الآن" }}"
                    SlashOutcome.InjectSkillPrompt(prompt)
                } else {
                    null
                }
            }
        }
    }
}
