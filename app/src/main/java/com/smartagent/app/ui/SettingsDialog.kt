package com.smartagent.app.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.smartagent.app.R
import com.smartagent.app.model.ApiConfig
import com.smartagent.app.model.ApiProvider

object SettingsDialog {

    fun show(
        context: Context,
        current: ApiConfig,
        onTestApi: (ApiConfig, (String) -> Unit) -> Unit,
        onTestMcp: (ApiConfig, (String) -> Unit) -> Unit,
        onSave: (ApiConfig) -> Unit
    ) {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_settings, null)
        val spinner = view.findViewById<Spinner>(R.id.spinnerProvider)
        val apiKeyEt = view.findViewById<EditText>(R.id.etApiKey)
        val endpointEt = view.findViewById<EditText>(R.id.etEndpoint)
        val modelEt = view.findViewById<EditText>(R.id.etModel)
        val dockerHostEt = view.findViewById<EditText>(R.id.etDockerHost)
        val proxyEt = view.findViewById<EditText>(R.id.etProxyAddress)
        val sshEt = view.findViewById<EditText>(R.id.etSshTarget)
        val systemEt = view.findViewById<EditText>(R.id.etSystemPrompt)
        val testApiBtn = view.findViewById<MaterialButton>(R.id.btnTestApi)
        val testMcpBtn = view.findViewById<MaterialButton>(R.id.btnTestMcp)
        val testResultTv = view.findViewById<TextView>(R.id.tvTestResult)

        val providers = ApiProvider.entries
        val adapter = ArrayAdapter(
            context,
            android.R.layout.simple_spinner_dropdown_item,
            providers.map { it.displayName }
        )
        spinner.adapter = adapter
        spinner.setSelection(providers.indexOf(current.provider).coerceAtLeast(0))

        apiKeyEt.setText(current.apiKey)
        endpointEt.setText(current.endpoint)
        modelEt.setText(current.model)
        dockerHostEt.setText(current.dockerHost)
        proxyEt.setText(current.proxyAddress)
        sshEt.setText(current.sshTarget)
        systemEt.setText(current.systemPrompt)

        fun readDraftConfig(): ApiConfig {
            val selectedProvider = providers[spinner.selectedItemPosition]
            return ApiConfig(
                provider = selectedProvider,
                apiKey = apiKeyEt.text.toString().trim(),
                endpoint = endpointEt.text.toString().trim().ifBlank { selectedProvider.defaultEndpoint },
                model = modelEt.text.toString().trim().ifBlank { selectedProvider.defaultModel },
                systemPrompt = systemEt.text.toString().trim(),
                dockerHost = dockerHostEt.text.toString().trim(),
                proxyAddress = proxyEt.text.toString().trim(),
                sshTarget = sshEt.text.toString().trim(),
                temperature = current.temperature
            )
        }

        var firstBind = true
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                if (firstBind) {
                    firstBind = false
                    return
                }
                val selected = providers[pos]
                endpointEt.setText(selected.defaultEndpoint)
                modelEt.setText(selected.defaultModel)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        testApiBtn.setOnClickListener {
            testResultTv.visibility = View.VISIBLE
            testResultTv.text = "جاري اختبار اتصال LLM API..."
            testApiBtn.isEnabled = false
            onTestApi(readDraftConfig()) { statusMsg ->
                testResultTv.text = statusMsg
                testApiBtn.isEnabled = true
            }
        }

        testMcpBtn.setOnClickListener {
            testResultTv.visibility = View.VISIBLE
            testResultTv.text = "جاري فحص جاهزية MCP / REA و Ghidra عبر Termux..."
            testMcpBtn.isEnabled = false
            onTestMcp(readDraftConfig()) { statusMsg ->
                testResultTv.text = statusMsg
                testMcpBtn.isEnabled = true
            }
        }

        MaterialAlertDialogBuilder(context)
            .setTitle("إعدادات وفحص اتصال API / MCP / Docker")
            .setView(view)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حفظ") { _, _ ->
                onSave(readDraftConfig())
            }
            .show()
    }
}
