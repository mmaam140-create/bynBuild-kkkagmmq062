package com.smartagent.app.ui

import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.smartagent.app.R
import com.smartagent.app.model.AgentAction
import com.smartagent.app.model.ChatMessage
import com.smartagent.app.model.MessageRole

class ChatAdapter(
    private val items: MutableList<ChatMessage>,
    private val onRunAction: (ChatMessage, AgentAction) -> Unit,
    private val onCopyCommand: (String) -> Unit
) : RecyclerView.Adapter<ChatAdapter.Holder>() {

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val root: LinearLayout = view.findViewById(R.id.msgRoot)
        val card: MaterialCardView = view.findViewById(R.id.msgCard)
        val roleText: TextView = view.findViewById(R.id.msgRole)
        val thoughtBox: LinearLayout = view.findViewById(R.id.thoughtBox)
        val toggleThought: TextView = view.findViewById(R.id.tvToggleThought)
        val thoughtBody: TextView = view.findViewById(R.id.tvThoughtBody)
        val bodyText: TextView = view.findViewById(R.id.msgBody)
        val actionBox: LinearLayout = view.findViewById(R.id.actionBox)
        val actionTitle: TextView = view.findViewById(R.id.actionTitle)
        val actionCmd: TextView = view.findViewById(R.id.actionCommand)
        val runBtn: MaterialButton = view.findViewById(R.id.btnRunAction)
        val copyBtn: MaterialButton = view.findViewById(R.id.btnCopyAction)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_chat_message, parent, false)
        return Holder(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val msg = items[position]
        val ctx = holder.itemView.context

        when (msg.role) {
            MessageRole.USER -> {
                holder.root.gravity = Gravity.START
                holder.roleText.text = "أنت"
                holder.card.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.bubble_user))
            }
            MessageRole.ASSISTANT -> {
                holder.root.gravity = Gravity.END
                holder.roleText.text = "وكيل هرمز الذكي"
                holder.card.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.bubble_agent))
            }
            MessageRole.SYSTEM_LOG -> {
                holder.root.gravity = Gravity.CENTER_HORIZONTAL
                holder.roleText.text = "مخرجات النظام"
                holder.card.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.bubble_log))
            }
        }

        if (msg.thought.isNotBlank()) {
            holder.thoughtBox.visibility = View.VISIBLE
            holder.thoughtBody.text = msg.thought
            holder.thoughtBody.visibility = View.GONE
            holder.toggleThought.text = "🧠 عملية التفكير والتحليل (اضغط للعرض)"
            holder.toggleThought.setOnClickListener {
                val show = holder.thoughtBody.visibility != View.VISIBLE
                holder.thoughtBody.visibility = if (show) View.VISIBLE else View.GONE
                holder.toggleThought.text = if (show) "🧠 إخفاء عملية التفكير" else "🧠 عملية التفكير والتحليل (اضغط للعرض)"
            }
        } else {
            holder.thoughtBox.visibility = View.GONE
        }

        holder.bodyText.text = msg.content

        val action = msg.action
        if (action != null) {
            holder.actionBox.visibility = View.VISIBLE
            holder.actionTitle.text = action.label
            holder.actionCmd.text = action.command
            holder.runBtn.text = if (action.executed) "إعادة التنفيذ" else "تنفيذ في Termux"
            holder.runBtn.setOnClickListener { onRunAction(msg, action) }
            holder.copyBtn.setOnClickListener { onCopyCommand(action.command) }
        } else {
            holder.actionBox.visibility = View.GONE
        }
    }
}
