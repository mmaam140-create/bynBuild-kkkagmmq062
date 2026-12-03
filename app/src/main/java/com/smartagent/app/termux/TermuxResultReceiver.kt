package com.smartagent.app.termux

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.smartagent.app.model.CommandResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Receives Termux RUN_COMMAND execution results via PendingIntent.getBroadcast.
 * Using a BroadcastReceiver avoids Android 12+ BackgroundServiceStartNotAllowedException
 * when SmartAgent is in the background while Termux runs a foreground installation.
 */
class TermuxResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val requestId = intent.getIntExtra(EXTRA_REQUEST_ID, -1)
        val resultBundle = intent.getBundleExtra("result")
        val stdout = resultBundle?.getString("stdout").orEmpty()
        val stderrRaw = resultBundle?.getString("stderr").orEmpty()
        val errmsg = resultBundle?.getString("errmsg").orEmpty()
        val exitCode = resultBundle?.getInt("exitCode", -1) ?: -1

        val combinedErr = buildString {
            if (stderrRaw.isNotBlank()) append(stderrRaw)
            if (errmsg.isNotBlank()) {
                if (isNotEmpty()) append("\n")
                append("Termux Error: ").append(errmsg)
            }
        }

        _results.tryEmit(
            CommandResult(
                requestId = requestId,
                stdout = stdout,
                stderr = combinedErr,
                exitCode = exitCode
            )
        )
    }

    companion object {
        const val EXTRA_REQUEST_ID = "smart_agent_request_id"
        private val _results = MutableSharedFlow<CommandResult>(extraBufferCapacity = 16)
        val results = _results.asSharedFlow()
    }
}
