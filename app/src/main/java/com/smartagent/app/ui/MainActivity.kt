package com.smartagent.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.smartagent.app.R
import com.smartagent.app.agent.AgentEngine
import com.smartagent.app.agent.AiApiClient
import com.smartagent.app.agent.FreeProvidersDiscovery
import com.smartagent.app.agent.HermesSlashRouter
import com.smartagent.app.agent.TokenOptimizer
import com.smartagent.app.agent.LocalModelsManager
import com.smartagent.app.data.SettingsStore
import com.smartagent.app.data.ToolCatalog
import com.smartagent.app.data.AgentMemoryStore
import com.smartagent.app.data.ChatHistoryDb
import com.smartagent.app.data.CustomToolsStore
import com.smartagent.app.data.AppModelVault
import com.smartagent.app.data.WorkspaceEditorStore
import com.smartagent.app.model.AgentAction
import com.smartagent.app.model.ApiConfig
import com.smartagent.app.model.ApiProvider
import com.smartagent.app.model.ExecutionBackend
import com.smartagent.app.model.ChatMessage
import com.smartagent.app.model.MessageRole
import com.smartagent.app.model.ToolSpec
import com.smartagent.app.model.ToolState
import com.smartagent.app.termux.InternalShellEngine
import com.smartagent.app.termux.LinuxEnvManager
import com.smartagent.app.termux.TermuxBridge
import com.smartagent.app.termux.TermuxResultReceiver
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private lateinit var settingsStore: SettingsStore
    private lateinit var editorStore: WorkspaceEditorStore
    private lateinit var memoryStore: AgentMemoryStore
    private lateinit var historyDb: ChatHistoryDb
    private lateinit var customToolsStore: CustomToolsStore
    private var activeBackend: ExecutionBackend = ExecutionBackend.TERMUX
    private lateinit var modelVault: AppModelVault
    private lateinit var downloadBannerTv: TextView
    private lateinit var apiConfig: ApiConfig
    private val aiClient = AiApiClient()

    private val messages = mutableListOf<ChatMessage>()
    private val tools = ToolCatalog.defaultTools()

    private lateinit var chatAdapter: ChatAdapter
    private lateinit var toolsAdapter: ToolsAdapter

    private lateinit var chatPanel: View
    private lateinit var editorPanel: View
    private lateinit var toolsPanel: View
    private lateinit var localModelsPanel: View
    private lateinit var localModelsStatusTv: TextView
    private lateinit var localModelsContainer: LinearLayout
    private lateinit var hfSearchEt: EditText
    private lateinit var bottomNav: BottomNavigationView

    private lateinit var chatRecycler: RecyclerView
    private lateinit var toolsRecycler: RecyclerView
    private lateinit var inputEt: EditText
    private lateinit var sendBtn: MaterialButton
    private lateinit var progressBar: ProgressBar
    private lateinit var statusBarText: TextView
    private lateinit var toolsSummaryText: TextView
    private lateinit var termuxLiveBarTv: TextView
    private var currentToolsFilter: String = "ALL"
    private lateinit var customToolEt: EditText

    // Code Editor views
    private lateinit var fileNameEt: EditText
    private lateinit var codeEditorEt: EditText
    private lateinit var lineNumbersTv: TextView
    private lateinit var editorStatsTv: TextView
    private lateinit var symbolsBar: LinearLayout

    private var activeAuditRequestId: Int = -1
    private var activeAgentRequestId: Int = -1
    private var activeTermuxPingRequestId: Int = -1
    private var lastDispatchedActionLabel: String = ""
    private var lastDispatchedStartMs: Long = 0L
    private var activeMcpTestRequestId: Int = -1
    private var mcpTestCallback: ((String) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        settingsStore = SettingsStore(this)
        editorStore = WorkspaceEditorStore(this)
        memoryStore = AgentMemoryStore(this)
        historyDb = ChatHistoryDb(this)
        customToolsStore = CustomToolsStore(this)
        tools.addAll(0, customToolsStore.load())
        messages.addAll(historyDb.loadRecent(100))
        modelVault = AppModelVault(this)
        apiConfig = settingsStore.load()

        chatPanel = findViewById(R.id.chatPanel)
        editorPanel = findViewById(R.id.editorPanel)
        toolsPanel = findViewById(R.id.toolsPanel)
        localModelsPanel = findViewById(R.id.localModelsPanel)
        localModelsStatusTv = findViewById(R.id.tvLocalModelsStatus)
        localModelsContainer = findViewById(R.id.localModelsListContainer)
        hfSearchEt = findViewById(R.id.etHfSearch)
        bottomNav = findViewById(R.id.bottomNav)

        downloadBannerTv = findViewById(R.id.tvDownloadBanner)
        chatRecycler = findViewById(R.id.chatRecycler)
        toolsRecycler = findViewById(R.id.toolsRecycler)
        inputEt = findViewById(R.id.etMessage)
        sendBtn = findViewById(R.id.btnSend)
        progressBar = findViewById(R.id.progressLoading)
        statusBarText = findViewById(R.id.tvApiStatus)
        toolsSummaryText = findViewById(R.id.tvToolsSummary)
        termuxLiveBarTv = findViewById(R.id.tvTermuxLiveBar)
        customToolEt = findViewById(R.id.etCustomTool)

        fileNameEt = findViewById(R.id.etFileName)
        codeEditorEt = findViewById(R.id.etCodeEditor)
        lineNumbersTv = findViewById(R.id.tvLineNumbers)
        editorStatsTv = findViewById(R.id.tvEditorStats)
        symbolsBar = findViewById(R.id.symbolsBar)

        setupChatList()
        setupToolsList()
        setupCodeEditor()
        setupTopAndBottomControls()
        observeTermuxResults()
        statusBarText.setOnClickListener { showDiscoveredModelsDialog() }
        setupLocalModelsTab()
        updateHeaderStatus()
        updateTermuxLiveBar()
        refreshToolsListView()

        if (messages.isEmpty()) {
            addMessage(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = MessageRole.ASSISTANT,
                    content = "أهلاً بك في الوكيل الذكي المفتوح المصدر المدمج مع Docker وreNgine ومحرر الأكواد! أدخل مفتاح API للبدء، أو افتح «محرر الأكواد» للكتابة والتشغيل المباشر عبر Termux، أو «فاحص الأدوات» لفحص وتثبيت الأدوات الناقصة."
                )
            )
        }
    }

    private fun setupChatList() {
        chatAdapter = ChatAdapter(
            items = messages,
            onRunAction = { msg, action ->
                confirmAndRunAction(action) {
                    val idx = messages.indexOfFirst { it.id == msg.id }
                    if (idx >= 0) {
                        messages[idx] = msg.copy(action = action.copy(executed = true))
                        chatAdapter.notifyItemChanged(idx)
                    }
                }
            },
            onCopyCommand = { cmd -> copyToClipboard(cmd) }
        )
        chatRecycler.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        chatRecycler.adapter = chatAdapter
    }

    private fun setupToolsList() {
        toolsAdapter = ToolsAdapter(
            items = tools,
            onInstallClick = { tool -> showInstallOrDockerChoice(tool) }
        )
        toolsRecycler.layoutManager = LinearLayoutManager(this)
        toolsRecycler.adapter = toolsAdapter
    }

    private fun setupCodeEditor() {
        val initialFile = editorStore.ensureDefaultFile()
        fileNameEt.setText(initialFile)
        codeEditorEt.setText(editorStore.readFile(initialFile))
        updateEditorGutterAndStats()

        codeEditorEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                updateEditorGutterAndStats()
            }
        })

        // Quick programming symbols toolbar
        val symbols = listOf("TAB", "{", "}", "(", ")", "[", "]", ";", "\"", "'", "\$", "|", "&&", "=", "/", "\\")
        symbolsBar.removeAllViews()
        symbols.forEach { sym ->
            val btn = MaterialButton(this).apply {
                text = sym
                textSize = 12f
                minWidth = 0
                minimumWidth = 0
                setPadding(24, 6, 24, 6)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.marginEnd = 8
                layoutParams = lp
                setOnClickListener {
                    val insertText = if (sym == "TAB") "    " else sym
                    val start = codeEditorEt.selectionStart.coerceAtLeast(0)
                    val end = codeEditorEt.selectionEnd.coerceAtLeast(0)
                    codeEditorEt.text.replace(minOf(start, end), maxOf(start, end), insertText)
                }
            }
            symbolsBar.addView(btn)
        }

        findViewById<MaterialButton>(R.id.btnEditorSave).setOnClickListener {
            val savedName = editorStore.saveFile(fileNameEt.text.toString(), codeEditorEt.text.toString())
            fileNameEt.setText(savedName)
            toast("تم حفظ الملف: $savedName")
        }

        findViewById<MaterialButton>(R.id.btnEditorFiles).setOnClickListener {
            showWorkspaceFilesDialog()
        }

        findViewById<MaterialButton>(R.id.btnEditorCopy).setOnClickListener {
            copyToClipboard(codeEditorEt.text.toString())
        }

        findViewById<MaterialButton>(R.id.btnEditorRun).setOnClickListener {
            val name = editorStore.saveFile(fileNameEt.text.toString(), codeEditorEt.text.toString())
            fileNameEt.setText(name)
            val cmd = editorStore.buildTermuxRunCommand(name, codeEditorEt.text.toString())
            confirmAndRunAction(
                AgentAction(
                    type = "run_command",
                    label = "تشغيل $name في Termux",
                    command = ToolCatalog.withDockerEnv(cmd, apiConfig.dockerHost),
                    background = false
                )
            )
        }

        findViewById<MaterialButton>(R.id.btnEditorCustomRun).setOnClickListener {
            val name = editorStore.saveFile(fileNameEt.text.toString(), codeEditorEt.text.toString())
            fileNameEt.setText(name)
            val cmdEt = EditText(this).apply {
                hint = "مثال: python3 {file} أو gcc {file} -o app && ./app"
                textDirection = View.TEXT_DIRECTION_LTR
            }
            MaterialAlertDialogBuilder(this)
                .setTitle("أمر تشغيل مخصص")
                .setMessage("استخدم {file} للإشارة إلى اسم الملف الحالي ($name):")
                .setView(cmdEt)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("تشغيل") { _, _ ->
                    val custom = cmdEt.text.toString().trim()
                    if (custom.isNotBlank()) {
                        val fullCmd = editorStore.buildTermuxRunCommand(name, codeEditorEt.text.toString(), custom)
                        confirmAndRunAction(
                            AgentAction(
                                type = "run_command",
                                label = "تشغيل مخصص لـ $name",
                                command = ToolCatalog.withDockerEnv(fullCmd, apiConfig.dockerHost),
                                background = false
                            )
                        )
                    }
                }
                .show()
        }

        findViewById<MaterialButton>(R.id.btnEditorAskAgent).setOnClickListener {
            val name = fileNameEt.text.toString().ifBlank { "script" }
            val code = codeEditorEt.text.toString()
            if (code.isBlank()) {
                toast("المحرر فارغ حالياً")
                return@setOnClickListener
            }
            bottomNav.selectedItemId = R.id.nav_chat
            sendUserPrompt("راجع هذا الكود في الملف `$name` وأخبرني بأي أخطاء أو تحسينات أو مكتبات ناقصة:\n```\n$code\n```")
        }
    }

    private fun updateEditorGutterAndStats() {
        val text = codeEditorEt.text?.toString().orEmpty()
        val lineCount = (text.count { it == '\n' } + 1).coerceAtLeast(1)
        val gutter = buildString {
            for (i in 1..lineCount) {
                if (i > 1) append('\n')
                append(i)
            }
        }
        lineNumbersTv.text = gutter
        editorStatsTv.text = "الأسطر: $lineCount  •  الأحرف: ${text.length}"
    }

    private fun showWorkspaceFilesDialog() {
        val files = editorStore.listFiles()
        val items = (files + "+ إنشاء ملف جديد").toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("ملفات محرر الأكواد")
            .setItems(items) { _, which ->
                if (which == files.size) {
                    val nameEt = EditText(this).apply {
                        hint = "مثال: recon.sh أو tool.py أو main.c"
                        textDirection = View.TEXT_DIRECTION_LTR
                    }
                    MaterialAlertDialogBuilder(this)
                        .setTitle("إنشاء ملف جديد")
                        .setView(nameEt)
                        .setNegativeButton("إلغاء", null)
                        .setPositiveButton("إنشاء") { _, _ ->
                            val newName = editorStore.saveFile(nameEt.text.toString(), "")
                            fileNameEt.setText(newName)
                            codeEditorEt.setText("")
                            updateEditorGutterAndStats()
                        }
                        .show()
                } else {
                    val chosen = files[which]
                    fileNameEt.setText(chosen)
                    codeEditorEt.setText(editorStore.readFile(chosen))
                    updateEditorGutterAndStats()
                }
            }
            .setNeutralButton("حذف الملف الحالي") { _, _ ->
                val cur = fileNameEt.text.toString().trim()
                if (editorStore.deleteFile(cur)) {
                    val next = editorStore.ensureDefaultFile()
                    fileNameEt.setText(next)
                    codeEditorEt.setText(editorStore.readFile(next))
                    updateEditorGutterAndStats()
                    toast("تم حذف $cur")
                }
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun showInstallOrDockerChoice(tool: ToolSpec) {
        val dockerCmd = tool.dockerFallback
        if (dockerCmd.isNullOrBlank()) {
            confirmAndRunAction(
                AgentAction(
                    type = "install_tool",
                    label = "تثبيت ${tool.name} في Termux",
                    command = tool.installCommand,
                    background = false
                )
            )
            return
        }

        val options = arrayOf("تثبيت مباشر في Termux", "تشغيل عبر حاوية Docker")
        MaterialAlertDialogBuilder(this)
            .setTitle("طريقة تشغيل ${tool.name}")
            .setItems(options) { _, which ->
                if (which == 0) {
                    confirmAndRunAction(
                        AgentAction(
                            type = "install_tool",
                            label = "تثبيت ${tool.name} في Termux",
                            command = tool.installCommand,
                            background = false
                        )
                    )
                } else {
                    confirmAndRunAction(
                        AgentAction(
                            type = "docker_run",
                            label = "تشغيل ${tool.name} عبر Docker",
                            command = ToolCatalog.withDockerEnv(dockerCmd, apiConfig.dockerHost),
                            background = false
                        )
                    )
                }
            }
            .show()
    }

    private fun setupTopAndBottomControls() {
        findViewById<MaterialButton>(R.id.btnSettings).setOnClickListener {
            openSettingsWithTests()
        }

        findViewById<MaterialButton>(R.id.btnTermuxCheck).setOnClickListener {
            showTermuxSetupDialog()
        }

        sendBtn.setOnClickListener {
            val text = inputEt.text.toString().trim()
            if (text.isNotEmpty()) {
                inputEt.setText("")
                sendUserPrompt(text)
            }
        }

        findViewById<MaterialButton>(R.id.btnFreeProviders).setOnClickListener {
            showFreeProvidersDialog()
        }

        findViewById<MaterialButton>(R.id.btnLocalModels).setOnClickListener {
            bottomNav.selectedItemId = R.id.nav_local_models
        }

        findViewById<MaterialButton>(R.id.btnHermesMemory).setOnClickListener {
            showHermesBrainDialog()
        }

        findViewById<MaterialButton>(R.id.btnLinuxEnv).setOnClickListener {
            showLinuxEnvDialog()
        }

        findViewById<MaterialButton>(R.id.btnHistorySearch).setOnClickListener {
            showHistorySearchDialog()
        }

        findViewById<MaterialButton>(R.id.btnDevMode).setOnClickListener {
            showDeveloperDiagnosticsDialog()
        }

        findViewById<MaterialButton>(R.id.btnQuickAudit).setOnClickListener {
            sendUserPrompt("افحص الأدوات الناقصة عندي في Termux (بما فيها Docker وreNgine وأدوات أمن الويب) واقترح ما يجب تثبيته.")
        }

        findViewById<MaterialButton>(R.id.btnQuickDocker).setOnClickListener {
            val action = AgentAction(
                type = "docker_status",
                label = "فحص حالة Docker والحاويات",
                command = ToolCatalog.buildDockerHealthScript(apiConfig.dockerHost),
                background = true
            )
            confirmAndRunAction(action)
        }

        termuxLiveBarTv.setOnClickListener { showTermuxSetupDialog() }

        findViewById<MaterialButton>(R.id.btnFilterAll).setOnClickListener {
            currentToolsFilter = "ALL"
            refreshToolsListView()
        }
        findViewById<MaterialButton>(R.id.btnFilterInstalled).setOnClickListener {
            currentToolsFilter = "INSTALLED"
            refreshToolsListView()
        }
        findViewById<MaterialButton>(R.id.btnFilterMissing).setOnClickListener {
            currentToolsFilter = "MISSING"
            refreshToolsListView()
        }

        findViewById<MaterialButton>(R.id.btnScanTools).setOnClickListener {
            runFullToolsAudit()
        }

        findViewById<MaterialButton>(R.id.btnInstallAllMissing).setOnClickListener {
            val missing = tools.filter { it.state == ToolState.MISSING }
            if (missing.isEmpty()) {
                toast("لا توجد أدوات ناقصة حالياً — اضغط «فحص الأدوات» أولاً.")
                return@setOnClickListener
            }
            val combined = missing.joinToString(" && ") { "(${it.installCommand})" }
            confirmAndRunAction(
                AgentAction(
                    type = "install_tool",
                    label = "تثبيت ${missing.size} أدوات ناقصة",
                    command = combined,
                    background = false
                )
            )
        }

        findViewById<MaterialButton>(R.id.btnAddCustomTool).setOnClickListener {
            val raw = customToolEt.text.toString().trim()
            val clean = raw.replace(Regex("[^a-zA-Z0-9._-]"), "")
            if (clean.isBlank()) {
                toast("أدخل اسم الأداة (مثل: hydra أو tmux)")
                return@setOnClickListener
            }
            customToolEt.setText("")
            val newSpec = ToolSpec(
                name = clean,
                binary = clean,
                category = "مخصص",
                description = "أداة مضافة ديناميكياً (محفوظة)",
                installCommand = "pkg update -y && pkg install -y $clean"
            )
            customToolsStore.addTool(newSpec)
            tools.add(0, newSpec)
            refreshToolsListView()
            toolsRecycler.scrollToPosition(0)
            runFullToolsAudit()
        }

        bottomNav.setOnItemSelectedListener { item ->
            chatPanel.visibility = if (item.itemId == R.id.nav_chat) View.VISIBLE else View.GONE
            editorPanel.visibility = View.GONE
            localModelsPanel.visibility = if (item.itemId == R.id.nav_local_models) View.VISIBLE else View.GONE
            toolsPanel.visibility = if (item.itemId == R.id.nav_tools) View.VISIBLE else View.GONE
            if (item.itemId == R.id.nav_local_models) renderLocalModelsTab()
            if (item.itemId == R.id.nav_tools) { updateTermuxLiveBar(); refreshToolsListView() }
            true
        }
    }

    private fun setupLocalModelsTab() {
        findViewById<MaterialButton>(R.id.btnTabStoredModels).setOnClickListener {
            showStoredModelsVaultDialog()
        }
        findViewById<MaterialButton>(R.id.btnTabInstallLlama).setOnClickListener {
            confirmAndRunAction(
                AgentAction(
                    type = "install_tool",
                    label = "تثبيت وبناء llama.cpp في Termux",
                    command = LocalModelsManager.buildInstallLlamaCppCommand(),
                    background = false
                )
            )
        }
        findViewById<MaterialButton>(R.id.btnHfSearchGo).setOnClickListener {
            val query = hfSearchEt.text.toString().trim()
            setLoading(true)
            val qLabel = query.ifBlank { "dolphin gguf" }
            localModelsStatusTv.text = "🔎 جاري البحث في Hugging Face عن: $qLabel..."
            lifecycleScope.launch {
                try {
                    val results = LocalModelsManager.searchHuggingFaceGguf(query)
                    if (results.isEmpty()) {
                        localModelsStatusTv.text = "لم يتم العثور على نتائج لهذا البحث."
                        return@launch
                    }
                    localModelsStatusTv.text = "✅ تم العثور على ${results.size} نموذج GGUF — اختر لتحميله داخل التطبيق"
                    MaterialAlertDialogBuilder(this@MainActivity)
                        .setTitle("نتائج Hugging Face GGUF (${results.size})")
                        .setItems(results.toTypedArray()) { _, idx ->
                            val repo = results[idx]
                            startInAppModelDownload(repo.substringAfterLast('/'), repo)
                        }
                        .setNegativeButton("إغلاق", null)
                        .show()
                } catch (e: Exception) {
                    localModelsStatusTv.text = "❌ تعذر البحث: ${e.message}"
                } finally {
                    setLoading(false)
                }
            }
        }
        renderLocalModelsTab()
    }

    private fun renderLocalModelsTab() {
        val stored = modelVault.listStoredModels()
        localModelsStatusTv.text = "مخزن التطبيق: ${stored.size} نموذج محفوظ • المسار: ${modelVault.modelsDir.name}/"
        localModelsContainer.removeAllViews()

        if (stored.isNotEmpty()) {
            val header = TextView(this).apply {
                text = "📦 النماذج المحفوظة داخل التطبيق (اضغط للتشغيل)"
                setTextColor(this@MainActivity.getColor(R.color.status_ok))
                textSize = 13f
                setPadding(4, 6, 4, 8)
            }
            localModelsContainer.addView(header)
            stored.forEach { m ->
                val btn = MaterialButton(this).apply {
                    text = "▶ ${m.fileName} (${m.sizeMb} MB)"
                    textSize = 12f
                    setOnClickListener {
                        apiConfig = apiConfig.copy(
                            provider = ApiProvider.LOCAL_LLAMA,
                            endpoint = ApiProvider.LOCAL_LLAMA.defaultEndpoint,
                            model = m.fileName
                        )
                        settingsStore.save(apiConfig)
                        updateHeaderStatus()
                        confirmAndRunAction(
                            AgentAction(
                                type = "run_command",
                                label = "تشغيل النموذج المحفوظ: ${m.fileName}",
                                command = modelVault.buildServeLocalFileCommand(m),
                                background = false
                            )
                        )
                    }
                }
                localModelsContainer.addView(btn)
            }
        }

        val catalogHeader = TextView(this).apply {
            text = "⬇️ نماذج GGUF جاهزة للتحميل داخل التطبيق (صغير ← كبير)"
            setTextColor(this@MainActivity.getColor(R.color.text_primary))
            textSize = 13f
            setPadding(4, 14, 4, 8)
        }
        localModelsContainer.addView(catalogHeader)

        LocalModelsManager.curatedModels().forEach { spec ->
            val btn = MaterialButton(this).apply {
                text = "[${spec.sizeTier} • ${spec.approxSize}] ${spec.name}"
                textSize = 12f
                setOnClickListener {
                    startInAppModelDownload(spec.name, spec.hfRepoSpec)
                }
            }
            localModelsContainer.addView(btn)
        }
    }

    private fun autoDiscoverAndAddModels(config: ApiConfig) {
        lifecycleScope.launch {
            try {
                val found = aiClient.fetchAvailableModels(config)
                if (found.isEmpty()) return@launch
                val merged = (listOf(config.model) + found + settingsStore.loadSavedModels()).distinct()
                settingsStore.saveModels(merged)
                toast("✅ تم اكتشاف ${found.size} نموذجاً من مفتاحك وإضافتها (اضغط شريط النموذج أعلى الشاشة للتبديل)")
                addMessage(
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = MessageRole.SYSTEM_LOG,
                        content = "🔎 تم اكتشاف ${found.size} نموذجاً متاحاً على مفتاح ${config.provider.displayName} وإضافتها تلقائياً:\n" +
                            found.take(15).joinToString(" • ") +
                            if (found.size > 15) "\n... (+${found.size - 15} نموذج إضافي)" else ""
                    )
                )
            } catch (_: Exception) {
                // Silent fallback if provider doesn't expose /models
            }
        }
    }

    private fun showDiscoveredModelsDialog() {
        val saved = settingsStore.loadSavedModels()
        val list = (listOf(apiConfig.model) + saved).distinct()
        MaterialAlertDialogBuilder(this)
            .setTitle("النماذج المكتشفة والمضافة (${list.size})")
            .setItems(list.toTypedArray()) { _, idx ->
                val picked = list[idx]
                apiConfig = apiConfig.copy(model = picked)
                settingsStore.save(apiConfig)
                updateHeaderStatus()
                toast("تم التبديل إلى النموذج: $picked")
            }
            .setPositiveButton("إعادة البحث بالمفتاح") { _, _ ->
                toast("جاري جلب النماذج المتاحة...")
                autoDiscoverAndAddModels(apiConfig)
            }
            .setNeutralButton("إضافة نموذج يدوياً") { _, _ ->
                val et = EditText(this).apply {
                    hint = "اكتب اسم النموذج لإضافته..."
                    textDirection = View.TEXT_DIRECTION_LTR
                }
                MaterialAlertDialogBuilder(this)
                    .setTitle("إضافة نموذج إضافي")
                    .setView(et)
                    .setNegativeButton("إلغاء", null)
                    .setPositiveButton("إضافة وتفعيل") { _, _ ->
                        val custom = et.text.toString().trim()
                        if (custom.isNotBlank()) {
                            val updated = (listOf(custom) + settingsStore.loadSavedModels()).distinct()
                            settingsStore.saveModels(updated)
                            apiConfig = apiConfig.copy(model = custom)
                            settingsStore.save(apiConfig)
                            updateHeaderStatus()
                            toast("تمت إضافة وتفعيل النموذج: $custom")
                        }
                    }
                    .show()
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun showLocalModelsDialog() {
        val stored = modelVault.listStoredModels()
        val options = mutableListOf<String>()
        options.add("📦 النماذج المحفوظة داخل التطبيق (${stored.size})")
        options.add("⬇️ تحميل نموذج جديد داخل التطبيق (قائمة مصنّفة)")
        options.add("🔎 بحث حي في Hugging Face وتحميل داخل التطبيق")
        options.add("⚙️ تثبيت محرك llama.cpp في Termux")

        MaterialAlertDialogBuilder(this)
            .setTitle("مخزن النماذج المحلية داخل التطبيق")
            .setItems(options.toTypedArray()) { _, which ->
                when (which) {
                    0 -> showStoredModelsVaultDialog()
                    1 -> showCuratedDownloadDialog()
                    2 -> promptHuggingFaceSearch()
                    3 -> confirmAndRunAction(
                        AgentAction(
                            type = "install_tool",
                            label = "تثبيت وبناء llama.cpp في Termux",
                            command = LocalModelsManager.buildInstallLlamaCppCommand(),
                            background = false
                        )
                    )
                }
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun showStoredModelsVaultDialog() {
        val stored = modelVault.listStoredModels()
        if (stored.isEmpty()) {
            toast("لا توجد نماذج محفوظة داخل التطبيق بعد — اختر تحميل نموذج جديد.")
            showCuratedDownloadDialog()
            return
        }
        val labels = stored.map { "${it.fileName} (${it.sizeMb} MB)" }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("النماذج المحفوظة محلياً داخل التطبيق")
            .setItems(labels) { _, idx ->
                val model = stored[idx]
                MaterialAlertDialogBuilder(this)
                    .setTitle(model.fileName)
                    .setMessage("المسار داخل التطبيق:\n${model.absolutePath}\nالحجم: ${model.sizeMb} MB")
                    .setPositiveButton("تشغيل وربط بالتطبيق") { _, _ ->
                        apiConfig = apiConfig.copy(
                            provider = ApiProvider.LOCAL_LLAMA,
                            endpoint = ApiProvider.LOCAL_LLAMA.defaultEndpoint,
                            model = model.fileName
                        )
                        settingsStore.save(apiConfig)
                        updateHeaderStatus()
        updateTermuxLiveBar()
        refreshToolsListView()
                        confirmAndRunAction(
                            AgentAction(
                                type = "run_command",
                                label = "تشغيل النموذج المحفوظ: ${model.fileName}",
                                command = modelVault.buildServeLocalFileCommand(model),
                                background = false
                            )
                        )
                    }
                    .setNeutralButton("حذف من التخزين") { _, _ ->
                        if (modelVault.deleteModel(model.fileName)) {
                            toast("تم حذف ${model.fileName}")
                        }
                    }
                    .setNegativeButton("إلغاء", null)
                    .show()
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun showCuratedDownloadDialog() {
        val curated = LocalModelsManager.curatedModels()
        val labels = curated.map {
            "[${it.sizeTier} • ${it.approxSize}] ${it.name}\n${it.notes}"
        }.toTypedArray()

        MaterialAlertDialogBuilder(this)
            .setTitle("تحميل وحفظ نموذج GGUF داخل التطبيق")
            .setItems(labels) { _, which ->
                val chosen = curated[which]
                startInAppModelDownload(chosen.name, chosen.hfRepoSpec)
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun promptHuggingFaceSearch() {
        val searchEt = EditText(this).apply {
            hint = "مثال: dolphin أو qwen 1.5b أو smollm أو uncensored"
            textDirection = View.TEXT_DIRECTION_LTR
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("بحث حي في Hugging Face GGUF")
            .setMessage("اكتب اسم النموذج أو حجمه ليتم تحميله وحفظه داخل التطبيق:")
            .setView(searchEt)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("بحث الآن") { _, _ ->
                val query = searchEt.text.toString().trim()
                setLoading(true)
                toast("جاري البحث في Hugging Face...")
                lifecycleScope.launch {
                    try {
                        val results = LocalModelsManager.searchHuggingFaceGguf(query)
                        if (results.isEmpty()) {
                            toast("لم يتم العثور على نتائج لهذا البحث.")
                            return@launch
                        }
                        MaterialAlertDialogBuilder(this@MainActivity)
                            .setTitle("نتائج GGUF الحية (${results.size})")
                            .setItems(results.toTypedArray()) { _, idx ->
                                val repo = results[idx]
                                startInAppModelDownload(repo.substringAfterLast('/'), repo)
                            }
                            .setNegativeButton("إغلاق", null)
                            .show()
                    } catch (e: Exception) {
                        toast("تعذر البحث: ${e.message}")
                    } finally {
                        setLoading(false)
                    }
                }
            }
            .show()
    }

    private fun startInAppModelDownload(title: String, hfRepoSpec: String) {
        downloadBannerTv.visibility = View.VISIBLE
        downloadBannerTv.text = "⬇️ جاري تجهيز تحميل $title داخل مخزن التطبيق..."
        lifecycleScope.launch {
            try {
                val downloaded = modelVault.downloadGgufIntoApp(hfRepoSpec) { pct, doneMb, totalMb ->
                    runOnUiThread {
                        val info = if (pct >= 0) "$pct% ($doneMb / $totalMb MB)" else "$doneMb MB"
                        downloadBannerTv.text = "⬇️ تحميل $title داخل التطبيق: $info"
                        localModelsStatusTv.text = "⬇️ جاري التحميل داخل التطبيق: $title ($info)"
                    }
                }
                downloadBannerTv.text = "✅ تم حفظ ${downloaded.fileName} (${downloaded.sizeMb} MB) داخل التطبيق"
                localModelsStatusTv.text = "✅ تم حفظ ${downloaded.fileName} (${downloaded.sizeMb} MB) في مخزن التطبيق"
                renderLocalModelsTab()
                apiConfig = apiConfig.copy(
                    provider = ApiProvider.LOCAL_LLAMA,
                    endpoint = ApiProvider.LOCAL_LLAMA.defaultEndpoint,
                    model = downloaded.fileName
                )
                settingsStore.save(apiConfig)
                updateHeaderStatus()
        updateTermuxLiveBar()
        refreshToolsListView()
                memoryStore.addMemory("النماذج المحلية", "تم حفظ النموذج ${downloaded.fileName} محلياً في ${downloaded.absolutePath}")
                confirmAndRunAction(
                    AgentAction(
                        type = "run_command",
                        label = "تشغيل النموذج المحفوظ: ${downloaded.fileName}",
                        command = modelVault.buildServeLocalFileCommand(downloaded),
                        background = false
                    )
                )
            } catch (e: Exception) {
                downloadBannerTv.text = "❌ فشل التحميل داخل التطبيق: ${e.message}"
                toast("تعذر التحميل: ${e.message}")
            }
        }
    }

    private fun showLinuxEnvDialog() {
        val avf = if (InternalShellEngine.isAndroidLinuxTerminalInstalled(this)) "متوفر ✅" else "غير متوفر"
        val shizuku = if (InternalShellEngine.isShizukuInstalled(this)) "مثبّت ✅" else "غير مثبّت"
        val options = arrayOf(
            "1) Termux الأصلي (الأسرع لأدوات الهاتف)",
            "2) بيئة Linux Ubuntu المعزولة (proot fake-root)",
            "3) الطرفية المدمجة داخل التطبيق (تعمل بدون Termux)",
            "4) خادم لينكس بعيد عبر SSH (" + apiConfig.sshTarget.ifBlank { "أضفه في الإعدادات" } + ")",
            "🚀 تنزيل وتثبيت البيئة المعزولة الكاملة (Ubuntu + Hermes + الأدوات)",
            "🔎 فحص بيئة Linux و Shizuku ($shizuku) و AVF ($avf)"
        )
        MaterialAlertDialogBuilder(this)
            .setTitle("محرك التنفيذ والبيئات (${activeBackend.label})")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> { activeBackend = ExecutionBackend.TERMUX; updateHeaderStatus(); toast("تم التبديل إلى Termux الأصلي") }
                    1 -> { activeBackend = ExecutionBackend.PROOT_UBUNTU; updateHeaderStatus(); toast("تم التبديل إلى Linux Ubuntu (proot)") }
                    2 -> { activeBackend = ExecutionBackend.INTERNAL_SHELL; updateHeaderStatus(); toast("تم تفعيل الطرفية المدمجة داخل التطبيق") }
                    3 -> {
                        if (apiConfig.sshTarget.isBlank()) {
                            toast("أدخل خادم SSH (مثل kali@192.168.1.10) في الإعدادات أولاً")
                            openSettingsWithTests()
                        } else {
                            activeBackend = ExecutionBackend.REMOTE_SSH
                            updateHeaderStatus()
                            toast("تم التبديل إلى خادم SSH: ${apiConfig.sshTarget}")
                        }
                    }
                    4 -> confirmAndRunAction(
                        AgentAction(
                            type = "linux_setup",
                            label = "تهيئة Ubuntu المعزولة + Hermes + كل الأدوات تلقائياً",
                            command = LinuxEnvManager.buildInstallUbuntuCommand(),
                            background = false
                        )
                    )
                    5 -> confirmAndRunAction(
                        AgentAction(
                            type = "linux_setup",
                            label = "فحص حالة Linux Ubuntu",
                            command = LinuxEnvManager.buildCheckLinuxCommand(),
                            background = true
                        )
                    )
                }
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun showHistorySearchDialog() {
        val searchEt = EditText(this).apply {
            hint = "ابحث في سجل المحادثات والنتائج المحفوظة (SQLite)..."
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("سجل المحادثات والبحث المحلي (SQLite)")
            .setMessage("عدد الرسائل المحفوظة حالياً: ${messages.size}")
            .setView(searchEt)
            .setPositiveButton("بحث") { _, _ ->
                val q = searchEt.text.toString().trim()
                if (q.isNotBlank()) {
                    val found = historyDb.search(q)
                    val summary = if (found.isEmpty()) {
                        "لا توجد نتائج مطابقة لـ: $q"
                    } else {
                        found.take(10).joinToString("\n---\n") { "[${it.role.name}] ${it.content.take(180)}" }
                    }
                    MaterialAlertDialogBuilder(this)
                        .setTitle("نتائج البحث (${found.size})")
                        .setMessage(summary)
                        .setPositiveButton("إغلاق", null)
                        .show()
                }
            }
            .setNeutralButton("مسح السجل") { _, _ ->
                historyDb.clearAll()
                messages.clear()
                chatAdapter.notifyDataSetChanged()
                toast("تم مسح سجل المحادثات")
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun showDeveloperDiagnosticsDialog() {
        val storedModels = modelVault.listStoredModels()
        val memCount = memoryStore.loadMemories().size
        val skillCount = memoryStore.loadSkills().size
        val info = buildString {
            append("وضع المطور (Developer Diagnostics):\n")
            append("• المزود النشط: ${apiConfig.provider.displayName} (${apiConfig.model})\n")
            append("• محرك التنفيذ النشط: ${activeBackend.label}\n")
            append("• Shizuku: ${InternalShellEngine.isShizukuInstalled(this@MainActivity)} • AVF Linux Terminal: ${InternalShellEngine.isAndroidLinuxTerminalInstalled(this@MainActivity)}\n")
            append("• Termux مثبّت: ${TermuxBridge.isTermuxInstalled(this@MainActivity)}\n")
            append("• صلاحية RUN_COMMAND: ${TermuxBridge.hasRunCommandPermission(this@MainActivity)}\n")
            append("• مخزن النماذج: ${modelVault.modelsDir.absolutePath} (${storedModels.size} ملفات)\n")
            append("• ذاكرة هرمز: $memCount حقيقة • $skillCount مهارة\n")
            append("• سجل SQLite: ${messages.size} رسالة\n")
            append("• بوابة الموافقة على الأوامر: مفعّلة دائماً للأمان")
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("لوحة المطور والتشخيص")
            .setMessage(info)
            .setPositiveButton("نسخ التقرير") { _, _ -> copyToClipboard(info) }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun showHermesBrainDialog() {
        val mems = memoryStore.loadMemories()
        val skills = memoryStore.loadSkills()
        val summary = buildString {
            append("🧠 الذاكرة طويلة المدى (${mems.size}):\n")
            if (mems.isEmpty()) append("- لا توجد حقائق محفوظة بعد (يتعلم الوكيل تلقائياً من حوارك).\n")
            else mems.take(15).forEach { append("- [${it.category}] ${it.fact}\n") }
            append("\n⚡ المهارات المكتسبة (${skills.size}):\n")
            if (skills.isEmpty()) append("- لا توجد مهارات محفوظة بعد.\n")
            else skills.take(10).forEach { append("- ${it.name}: ${it.procedure}\n") }
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("عقل وذاكرة وكيل هرمز")
            .setMessage(summary)
            .setPositiveButton("إضافة معلومة يدوياً") { _, _ ->
                val et = EditText(this).apply { hint = "اكتب حقيقة أو تفضيلاً ليتذكره الوكيل دائماً..." }
                MaterialAlertDialogBuilder(this)
                    .setTitle("تعليم الوكيل معلومة جديدة")
                    .setView(et)
                    .setNegativeButton("إلغاء", null)
                    .setPositiveButton("حفظ") { _, _ ->
                        memoryStore.addMemory("تفضيل المستخدم", et.text.toString())
                        toast("تم الحفظ في ذاكرة هرمز")
                    }
                    .show()
            }
            .setNeutralButton("مسح الذاكرة") { _, _ ->
                memoryStore.clearMemories()
                memoryStore.clearSkills()
                toast("تم مسح ذاكرة ومهارات الوكيل")
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun showFreeProvidersDialog() {
        val presets = FreeProvidersDiscovery.curatedFreeProviders()
        val labels = presets.map { "${it.title}\n${it.subtitle}" }.toTypedArray()

        MaterialAlertDialogBuilder(this)
            .setTitle("البحث الذكي عن مزودي API المجانيين (Mistral / OpenRouter / وغيرها)")
            .setItems(labels) { _, which ->
                onFreeProviderPicked(presets[which])
            }
            .setPositiveButton("فحص المتاح على شبكتك") { _, _ ->
                runSmartReachabilitySearch()
            }
            .setNeutralButton("نماذج :free الحية") { _, _ ->
                searchLiveFreeModels()
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun runSmartReachabilitySearch() {
        setLoading(true)
        toast("جاري فحص مزودي API المجانيين (Mistral, OpenRouter, Gemini, Groq...) على شبكتك...")
        lifecycleScope.launch {
            try {
                val results = FreeProvidersDiscovery.checkProvidersReachability(apiConfig.proxyAddress)
                val labels = results.map { r ->
                    val badge = if (r.reachable) "✅ متاح (${r.latencyMs}ms)" else "⚠️ يحتاج بروكسي"
                    "$badge — ${r.preset.title}\n${r.preset.subtitle}"
                }.toTypedArray()
                MaterialAlertDialogBuilder(this@MainActivity)
                    .setTitle("نتائج الفحص الذكي للمزودين المجانيين")
                    .setItems(labels) { _, idx ->
                        onFreeProviderPicked(results[idx].preset)
                    }
                    .setNegativeButton("إغلاق", null)
                    .show()
            } catch (e: Exception) {
                toast("تعذر الفحص: ${e.message}")
            } finally {
                setLoading(false)
            }
        }
    }

    private fun onFreeProviderPicked(chosen: com.smartagent.app.model.FreeProviderPreset) {
        apiConfig = apiConfig.copy(
            provider = chosen.provider,
            endpoint = chosen.provider.defaultEndpoint,
            model = chosen.model
        )
        settingsStore.save(apiConfig)
        updateHeaderStatus()

        MaterialAlertDialogBuilder(this)
            .setTitle("تجهيز مفتاح ${chosen.provider.displayName}")
            .setMessage("1) اضغط «التسجيل وجلب المفتاح» لفتح الصفحة الرسمية وتسجيل حسابك المجاني ونسخ مفتاح API.\n2) ارجع واضغط «لصق المفتاح واكتشاف النماذج» ليقوم التطبيق تلقائياً بإضافة كل النماذج المتاحة على مفتاحك.")
            .setPositiveButton("التسجيل وجلب المفتاح") { _, _ ->
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(chosen.signupUrl)))
                }.onFailure {
                    copyToClipboard(chosen.signupUrl)
                }
            }
            .setNeutralButton("لصق المفتاح واكتشاف النماذج") { _, _ ->
                openSettingsWithTests()
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun searchLiveFreeModels() {
        setLoading(true)
        toast("جاري البحث الحي عن النماذج المجانية من OpenRouter...")
        lifecycleScope.launch {
            try {
                val models = FreeProvidersDiscovery.fetchLiveOpenRouterFreeModels(apiConfig.proxyAddress)
                if (models.isEmpty()) {
                    toast("لم يتم العثور على نماذج مجانية حالياً.")
                    return@launch
                }
                MaterialAlertDialogBuilder(this@MainActivity)
                    .setTitle("النماذج المجانية الحية (${models.size})")
                    .setItems(models.toTypedArray()) { _, which ->
                        val pickedModel = models[which]
                        apiConfig = apiConfig.copy(
                            provider = ApiProvider.OPENROUTER,
                            endpoint = ApiProvider.OPENROUTER.defaultEndpoint,
                            model = pickedModel
                        )
                        settingsStore.save(apiConfig)
                        updateHeaderStatus()
        updateTermuxLiveBar()
        refreshToolsListView()
                        toast("تم اختيار النموذج المجاني: $pickedModel")
                        if (!apiConfig.provider.isLocal && apiConfig.apiKey.isBlank()) {
                            openSettingsWithTests()
                        }
                    }
                    .setNegativeButton("إغلاق", null)
                    .show()
            } catch (e: Exception) {
                toast("تعذر البحث الحي: ${e.message}")
            } finally {
                setLoading(false)
            }
        }
    }

    private fun openSettingsWithTests() {
        SettingsDialog.show(
            context = this,
            current = apiConfig,
            onTestApi = { draft, callback ->
                lifecycleScope.launch {
                    val startMs = System.currentTimeMillis()
                    try {
                        val pingHistory = listOf(
                            ChatMessage(
                                id = "ping",
                                role = MessageRole.USER,
                                content = "أجب بكلمة واحدة فقط: متصل"
                            )
                        )
                        val reply = aiClient.complete(draft, "أجب بكلمة واحدة فقط.", pingHistory)
                        val elapsed = System.currentTimeMillis() - startMs
                        callback("✅ نجح اتصال API (${elapsed}ms) — رد النموذج: ${reply.take(60)}")
                    } catch (e: Exception) {
                        callback("❌ فشل اتصال API: ${e.message}")
                    }
                }
            },
            onTestMcp = { draft, callback ->
                val mcpCheckScript = listOf(
                    "export PATH=\"\$PATH:\$HOME/.bun/bin:\$HOME/go/bin:\$HOME/.local/bin\"",
                    "echo -n 'Node/NPM: '; (command -v node >/dev/null 2>&1 && node -v) || echo 'غير مثبّت'",
                    "echo -n 'Bun: '; (command -v bun >/dev/null 2>&1 && bun --version) || echo 'غير مثبّت'",
                    "echo -n 'REA MCP: '; (command -v rea-agents >/dev/null 2>&1 && echo 'مثبّت وجاهز') || echo 'ناقص (npm i -g rea-agents)'",
                    "echo -n 'Ghidra: '; (command -v ghidraRun >/dev/null 2>&1 || [ -n \"\$GHIDRA_INSTALL_DIR\" ] || ls -d \$HOME/ghidra/ghidra_* >/dev/null 2>&1) && echo 'متوفر' || echo 'ناقص'",
                    "echo -n 'Java: '; (command -v javac >/dev/null 2>&1 && javac -version 2>&1) || echo 'ناقص'"
                ).joinToString("\n")
                val cmd = ToolCatalog.withDockerEnv(mcpCheckScript, draft.dockerHost)
                val res = TermuxBridge.runBashCommand(
                    context = this,
                    bashScript = cmd,
                    background = true,
                    label = "فحص اتصال MCP / REA"
                )
                res.onSuccess { reqId ->
                    activeMcpTestRequestId = reqId
                    mcpTestCallback = callback
                }.onFailure { err ->
                    callback("❌ تعذر تشغيل فحص Termux: ${err.message}")
                }
            },
            onSave = { updated ->
                apiConfig = updated
                settingsStore.save(updated)
                updateHeaderStatus()
                updateTermuxLiveBar()
                refreshToolsListView()
                toast("تم الحفظ — جاري البحث التلقائي عن النماذج المتاحة لهذا المفتاح...")
                if (updated.apiKey.isNotBlank() || updated.provider.isLocal) {
                    autoDiscoverAndAddModels(updated)
                }
            }
        )
    }

    private fun updateTermuxLiveBar() {
        val installed = TermuxBridge.isTermuxInstalled(this)
        val perm = TermuxBridge.hasRunCommandPermission(this)
        val storedCount = modelVault.listStoredModels().size
        val tState = if (installed) "مثبّت ✅" else "غير مثبّت ❌"
        val pState = if (perm) "ممنوحة ✅" else "تحتاج تفعيل ⚠️"
        termuxLiveBarTv.text = "دمج Termux: $tState  •  صلاحية RUN_COMMAND: $pState  •  نماذج محفوظة: $storedCount"
    }

    private fun refreshToolsListView() {
        val localModelItems = modelVault.listStoredModels().map { m ->
            ToolSpec(
                name = m.fileName,
                binary = "${m.sizeMb} MB",
                category = "نموذج محلي محفوظ",
                description = "محفوظ داخل مخزن التطبيق وجاهز للتشغيل",
                installCommand = modelVault.buildServeLocalFileCommand(m),
                state = ToolState.INSTALLED
            )
        }
        val combined = localModelItems + tools
        val filtered = when (currentToolsFilter) {
            "INSTALLED" -> combined.filter { it.state == ToolState.INSTALLED }
            "MISSING" -> combined.filter { it.state == ToolState.MISSING }
            else -> combined
        }
        toolsAdapter.submitList(filtered)
        val okCount = combined.count { it.state == ToolState.INSTALLED }
        val missCount = combined.count { it.state == ToolState.MISSING }
        val modeLabel = when (currentToolsFilter) {
            "INSTALLED" -> "عرض المنزّلة والمثبّتة"
            "MISSING" -> "عرض الناقصة فقط"
            else -> "عرض كل الإضافات"
        }
        toolsSummaryText.text = "$modeLabel • منزّلة: $okCount • ناقصة: $missCount"
    }

    private fun updateHeaderStatus() {
        val hasKey = apiConfig.provider.isLocal || apiConfig.apiKey.isNotBlank()
        val keyState = if (hasKey) "متصل" else "بدون مفتاح"
        val dockerTag = if (apiConfig.dockerHost.isNotBlank()) " • Docker" else ""
        val envTag = " • ${activeBackend.label}"
        statusBarText.text = "${apiConfig.provider.displayName} • ${apiConfig.model} ($keyState)$envTag$dockerTag"
    }

    private fun addMessage(msg: ChatMessage) {
        messages.add(msg)
        historyDb.insert(msg)
        chatAdapter.notifyItemInserted(messages.size - 1)
        chatRecycler.scrollToPosition(messages.size - 1)
    }

    private fun buildToolsSummary(): String {
        val installed = tools.filter { it.state == ToolState.INSTALLED }.map { it.binary }
        val missing = tools.filter { it.state == ToolState.MISSING }.map { it.binary }
        if (installed.isEmpty() && missing.isEmpty()) return ""
        return "مثبّتة: ${installed.joinToString(", ")}\nناقصة: ${missing.joinToString(", ")}"
    }

    private fun sendUserPrompt(prompt: String, isSystemFeedback: Boolean = false) {
        if (!isSystemFeedback) {
            when (val slash = HermesSlashRouter.handle(prompt, this, apiConfig, activeBackend, memoryStore, modelVault)) {
                is HermesSlashRouter.SlashOutcome.ClearChat -> {
                    historyDb.clearAll()
                    messages.clear()
                    chatAdapter.notifyDataSetChanged()
                    toast("تم مسح المحادثة")
                    return
                }
                is HermesSlashRouter.SlashOutcome.Reply -> {
                    addMessage(ChatMessage(id = UUID.randomUUID().toString(), role = MessageRole.USER, content = prompt))
                    addMessage(ChatMessage(id = UUID.randomUUID().toString(), role = MessageRole.ASSISTANT, content = slash.text, action = slash.action))
                    return
                }
                is HermesSlashRouter.SlashOutcome.InjectSkillPrompt -> {
                    sendUserPrompt(slash.expandedPrompt, isSystemFeedback = false)
                    return
                }
                null -> {}
            }
        }

        if (!apiConfig.provider.isLocal && apiConfig.apiKey.isBlank()) {
            toast("أدخل مفتاح API من الإعدادات أولاً")
            openSettingsWithTests()
            return
        }

        if (!isSystemFeedback) {
            addMessage(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = MessageRole.USER,
                    content = prompt
                )
            )
        }

        setLoading(true)
        lifecycleScope.launch {
            try {
                val sysPrompt = AgentEngine.buildSystemPrompt(
                    apiConfig.systemPrompt,
                    buildToolsSummary(),
                    apiConfig.dockerHost,
                    memoryStore.buildContextBlock()
                )
                val rawReply = aiClient.complete(apiConfig, sysPrompt, messages)
                val parsed = AgentEngine.parseResponse(rawReply, apiConfig.dockerHost, editorStore)

                // Auto-learn: persist any memories & skills emitted by Hermes Agent
                parsed.memoriesToSave.forEach { memoryStore.addMemory(it.category, it.fact) }
                parsed.skillsToSave.forEach { memoryStore.addOrUpdateSkill(it.name, it.trigger, it.procedure) }
                if (parsed.memoriesToSave.isNotEmpty() || parsed.skillsToSave.isNotEmpty()) {
                    toast("🧠 تعلّم هرمز ${parsed.memoriesToSave.size} معلومة و ${parsed.skillsToSave.size} مهارة جديدة")
                }

                addMessage(
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = MessageRole.ASSISTANT,
                        content = parsed.cleanText,
                        thought = parsed.thought,
                        action = parsed.action
                    )
                )
            } catch (e: Exception) {
                addMessage(
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = MessageRole.SYSTEM_LOG,
                        content = "تعذر الاتصال بالوكيل: ${e.message}"
                    )
                )
            } finally {
                setLoading(false)
            }
        }
    }

    private fun runFullToolsAudit() {
        val script = ToolCatalog.buildAuditScript(tools.map { it.binary }, apiConfig.dockerHost)
        val res = TermuxBridge.runBashCommand(
            context = this,
            bashScript = script,
            background = true,
            label = "فحص الأدوات الناقصة"
        )
        res.onSuccess { reqId ->
            activeAuditRequestId = reqId
            toolsSummaryText.text = "جاري فحص ${tools.size} أداة داخل Termux و Docker..."
        }.onFailure { err ->
            toolsSummaryText.text = err.message
            showTermuxSetupDialog()
        }
    }

    private fun confirmAndRunAction(action: AgentAction, onDispatched: (() -> Unit)? = null) {
        MaterialAlertDialogBuilder(this)
            .setTitle("تأكيد التنفيذ في Termux")
            .setMessage("${action.label}\n\nالأمر:\n${action.command}")
            .setNegativeButton("إلغاء", null)
            .setNeutralButton("نسخ الأمر") { _, _ -> copyToClipboard(action.command) }
            .setPositiveButton("تنفيذ الآن") { _, _ ->
                if (activeBackend == ExecutionBackend.INTERNAL_SHELL && action.type != "linux_setup") {
                    toast("جاري التنفيذ داخل الطرفية المدمجة...")
                    lifecycleScope.launch {
                        val localRes = InternalShellEngine.runInAppShell(this@MainActivity, action.command)
                        onDispatched?.invoke()
                        val badge = if (localRes.exitCode == 0) "✅ نجح التنفيذ (طرفية التطبيق)" else "❌ فشل التنفيذ (طرفية التطبيق)"
                        val report = buildString {
                            append("$badge — ${action.label}\n")
                            append("• رمز الخروج: ${localRes.exitCode}  •  المدة: ${localRes.durationMs}ms\n")
                            if (localRes.stdout.isNotBlank()) append("\n[STDOUT]:\n${localRes.stdout.take(1800)}\n")
                            if (localRes.stderr.isNotBlank()) append("\n[STDERR]:\n${localRes.stderr.take(900)}")
                        }.trim()
                        addMessage(ChatMessage(id = UUID.randomUUID().toString(), role = MessageRole.SYSTEM_LOG, content = report))
                        if (apiConfig.provider.isLocal || apiConfig.apiKey.isNotBlank()) {
                            sendUserPrompt("نتيجة التنفيذ من الطرفية المدمجة:\n$report\nحلل النتيجة بدقة وحدد الخطوة التالية.", isSystemFeedback = true)
                        }
                    }
                } else {
                val finalCmd = when {
                    action.type == "linux_setup" -> action.command
                    activeBackend == ExecutionBackend.PROOT_UBUNTU -> LinuxEnvManager.wrapForProotUbuntu(action.command)
                    activeBackend == ExecutionBackend.REMOTE_SSH && apiConfig.sshTarget.isNotBlank() ->
                        InternalShellEngine.wrapForRemoteSsh(apiConfig.sshTarget, action.command)
                    else -> action.command
                }
                val res = TermuxBridge.runBashCommand(
                    context = this,
                    bashScript = finalCmd,
                    background = action.background,
                    label = action.label
                )
                res.onSuccess { reqId ->
                    activeAgentRequestId = reqId
                    lastDispatchedActionLabel = action.label
                    lastDispatchedStartMs = System.currentTimeMillis()
                    onDispatched?.invoke()
                    toast("تم إرسال الأمر عبر ${activeBackend.label}")
                }.onFailure { err ->
                    toast(err.message ?: "تعذر الاتصال بـ Termux")
                    showTermuxSetupDialog()
                }
                }
            }
            .show()
    }

    private fun observeTermuxResults() {
        lifecycleScope.launch {
            TermuxResultReceiver.results.collect { res ->
                if (res.requestId == activeAuditRequestId) {
                    applyAuditStdout(res.stdout)
                } else if (res.requestId == activeMcpTestRequestId) {
                    val summary = buildString {
                        append(if (res.exitCode == 0) "✅ نتيجة فحص MCP / REA:\n" else "⚠️ انتهى الفحص برمز ${res.exitCode}:\n")
                        if (res.stdout.isNotBlank()) append(res.stdout.take(600))
                        if (res.stderr.isNotBlank()) append("\n" + res.stderr.take(300))
                    }.trim()
                    mcpTestCallback?.invoke(summary)
                    mcpTestCallback = null
                } else if (res.requestId == activeTermuxPingRequestId) {
                    val elapsed = (System.currentTimeMillis() - lastDispatchedStartMs).coerceAtLeast(0L)
                    val report = buildString {
                        append("📡 تقرير فحص تكامل Termux (${elapsed}ms):\n")
                        append("• رمز الخروج: ${res.exitCode}\n")
                        if (res.stdout.isNotBlank()) append("• تفاصيل البيئة:\n${res.stdout.take(900)}\n")
                        if (res.stderr.isNotBlank()) append("• أخطاء: ${res.stderr.take(400)}")
                    }.trim()
                    addMessage(ChatMessage(id = UUID.randomUUID().toString(), role = MessageRole.SYSTEM_LOG, content = report))
                } else if (res.requestId == activeAgentRequestId) {
                    val elapsed = (System.currentTimeMillis() - lastDispatchedStartMs).coerceAtLeast(0L)
                    val statusBadge = if (res.exitCode == 0) "✅ نجح التنفيذ" else "❌ فشل التنفيذ"
                    val output = buildString {
                        val lbl = lastDispatchedActionLabel.ifBlank { "أمر Termux" }
                        append("$statusBadge — $lbl\n")
                        append("• رمز الخروج (Exit Code): ${res.exitCode}  •  المدة: ${elapsed}ms\n")
                        if (res.stdout.isNotBlank()) append("\n[STDOUT]:\n${TokenOptimizer.compressTerminalOutput(res.stdout, 950)}\n")
                        if (res.stderr.isNotBlank()) append("\n[STDERR]:\n${TokenOptimizer.compressTerminalOutput(res.stderr, 550)}")
                    }.trim()
                    val autoFix = if (res.exitCode != 0 || res.stderr.isNotBlank()) {
                        ToolCatalog.diagnoseCommandError(output)
                    } else null
                    val fixAction = autoFix?.let { (fixLabel, fixCmd) ->
                        AgentAction(
                            type = "install_tool",
                            label = "🔧 إصلاح تلقائي: $fixLabel",
                            command = fixCmd,
                            background = false
                        )
                    }
                    addMessage(
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            role = MessageRole.SYSTEM_LOG,
                            content = output,
                            action = fixAction
                        )
                    )
                    if (apiConfig.provider.isLocal || apiConfig.apiKey.isNotBlank()) {
                        sendUserPrompt("نتيجة تنفيذ الأمر السابق في Termux/Docker:\n$output\nحلل التفاصيل بدقة وحدد الخطوة التالية أو احفظ أي معلومة مهمة في ذاكرتك.", isSystemFeedback = true)
                    }
                }
            }
        }
    }

    private fun applyAuditStdout(stdout: String) {
        val statusMap = mutableMapOf<String, ToolState>()
        stdout.lines().forEach { line ->
            when {
                line.startsWith("INSTALLED:") -> statusMap[line.removePrefix("INSTALLED:").trim()] = ToolState.INSTALLED
                line.startsWith("MISSING:") -> statusMap[line.removePrefix("MISSING:").trim()] = ToolState.MISSING
            }
        }
        tools.forEach { t ->
            statusMap[t.binary]?.let { t.state = it }
        }
        refreshToolsListView()
        val okCount = tools.count { it.state == ToolState.INSTALLED }
        val missCount = tools.count { it.state == ToolState.MISSING }
        toolsSummaryText.text = "مثبّت: $okCount  •  ناقص: $missCount"
    }

    private fun showTermuxSetupDialog() {
        val installed = TermuxBridge.isTermuxInstalled(this)
        val perm = TermuxBridge.hasRunCommandPermission(this)
        val msg = buildString {
            append("1) تثبيت Termux: ${if (installed) "متوفر ✅" else "غير مثبّت ❌"}\n")
            append("2) صلاحية RUN_COMMAND: ${if (perm) "ممنوحة ✅" else "غير ممنوحة ❌"}\n\n")
            append("3) نفّذ هذا الأمر داخل Termux مرة واحدة:\n")
            append("echo 'allow-external-apps=true' >> ~/.termux/termux.properties && termux-reload-settings")
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("حالة الربط مع Termux و Docker")
            .setMessage(msg)
            .setNeutralButton("اختبار حي لـ Termux") { _, _ ->
                val diagScript = "echo USER=\$(whoami); echo ARCH=\$(uname -m); echo PREFIX=\$PREFIX; echo HOME=\$HOME; grep -E '^allow-external-apps' ~/.termux/termux.properties 2>/dev/null || echo 'allow-external-apps=NOT_SET'"
                lastDispatchedStartMs = System.currentTimeMillis()
                TermuxBridge.runBashCommand(this, diagScript, background = true, label = "فحص بيئة Termux")
                    .onSuccess { reqId ->
                        activeTermuxPingRequestId = reqId
                        toast("جاري فحص تكامل Termux...")
                    }
                    .onFailure { err ->
                        copyToClipboard("mkdir -p ~/.termux && echo 'allow-external-apps=true' >> ~/.termux/termux.properties && termux-reload-settings")
                        toast(err.message ?: "تم نسخ أمر تفعيل allow-external-apps")
                    }
            }
            .setPositiveButton("طلب الصلاحية الآن") { _, _ ->
                if (!TermuxBridge.hasRunCommandPermission(this)) {
                    ActivityCompat.requestPermissions(
                        this,
                        arrayOf(TermuxBridge.RUN_COMMAND_PERMISSION),
                        101
                    )
                } else {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", packageName, null)
                    }
                    startActivity(intent)
                }
            }
            .setNegativeButton("إعدادات التطبيق") { _, _ ->
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
                startActivity(intent)
            }
            .show()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101) {
            val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            toast(if (granted) "تم منح صلاحية Termux بنجاح" else "لم تُمنح صلاحية Termux — يمكنك تفعيلها من إعدادات التطبيق")
        }
    }

    private fun setLoading(loading: Boolean) {
        progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        sendBtn.isEnabled = !loading
    }

    private fun copyToClipboard(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("SmartAgent", text))
        toast("تم نسخ النص")
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
