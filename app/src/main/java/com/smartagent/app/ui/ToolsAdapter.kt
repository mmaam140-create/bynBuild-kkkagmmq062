package com.smartagent.app.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.smartagent.app.R
import com.smartagent.app.model.ToolSpec
import com.smartagent.app.model.ToolState

class ToolsAdapter(
    private val items: MutableList<ToolSpec>,
    private val onInstallClick: (ToolSpec) -> Unit
) : RecyclerView.Adapter<ToolsAdapter.Holder>() {

    private var visibleItems: List<ToolSpec> = items.toList()

    fun submitList(filtered: List<ToolSpec>) {
        visibleItems = filtered
        notifyDataSetChanged()
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val nameText: TextView = view.findViewById(R.id.toolName)
        val descText: TextView = view.findViewById(R.id.toolDesc)
        val statusBadge: TextView = view.findViewById(R.id.toolStatus)
        val installBtn: MaterialButton = view.findViewById(R.id.btnInstallTool)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_tool_card, parent, false)
        return Holder(v)
    }

    override fun getItemCount(): Int = visibleItems.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val tool = visibleItems[position]
        val ctx = holder.itemView.context

        holder.nameText.text = "${tool.name} (${tool.binary})"
        holder.descText.text = "${tool.category} • ${tool.description}"

        when (tool.state) {
            ToolState.INSTALLED -> {
                holder.statusBadge.text = "✅ منزّلة ومثبّتة"
                holder.statusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.status_ok))
                holder.installBtn.text = if (tool.category == "نموذج محلي محفوظ") "تشغيل" else "تحديث"
            }
            ToolState.MISSING -> {
                holder.statusBadge.text = "⬇️ ناقصة"
                holder.statusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.status_missing))
                holder.installBtn.text = "تثبيت"
            }
            ToolState.UNKNOWN -> {
                holder.statusBadge.text = "غير مفحوصة"
                holder.statusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.text_muted))
                holder.installBtn.text = "تثبيت"
            }
        }

        holder.installBtn.setOnClickListener { onInstallClick(tool) }
    }
}
