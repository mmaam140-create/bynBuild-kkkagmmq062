package com.smartagent.app.termux

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

object InternalShellEngine {

    data class LocalExecResult(
        val stdout: String,
        val stderr: String,
        val exitCode: Int,
        val durationMs: Long
    )

    suspend fun runInAppShell(
        context: Context,
        command: String,
        timeoutSec: Long = 45L
    ): LocalExecResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val workDir = File(context.filesDir, "app_shell_home").apply { if (!exists()) mkdirs() }
        val pb = ProcessBuilder("/system/bin/sh", "-c", command).apply {
            directory(workDir)
            environment()["HOME"] = workDir.absolutePath
        }
        val proc = pb.start()
        val outSb = StringBuilder()
        val errSb = StringBuilder()

        val tOut = Thread {
            BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8)).use { br ->
                var line = br.readLine()
                while (line != null && outSb.length < 16_000) {
                    outSb.append(line).append('\n')
                    line = br.readLine()
                }
            }
        }
        val tErr = Thread {
            BufferedReader(InputStreamReader(proc.errorStream, Charsets.UTF_8)).use { br ->
                var line = br.readLine()
                while (line != null && errSb.length < 8_000) {
                    errSb.append(line).append('\n')
                    line = br.readLine()
                }
            }
        }
        tOut.start()
        tErr.start()

        val finished = proc.waitFor(timeoutSec, TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            errSb.append("انتهت المهلة الزمنية (${timeoutSec}s).")
        }
        tOut.join(1000)
        tErr.join(1000)

        val exitCode = if (finished) proc.exitValue() else 124
        LocalExecResult(
            stdout = outSb.toString().trim(),
            stderr = errSb.toString().trim(),
            exitCode = exitCode,
            durationMs = (System.currentTimeMillis() - start).coerceAtLeast(0L)
        )
    }

    fun wrapForRemoteSsh(sshTarget: String, command: String): String {
        val cleanTarget = sshTarget.trim().replace("'", "")
        val escaped = command.replace("'", "'\"'\"'")
        return "ssh -o ConnectTimeout=10 -o StrictHostKeyChecking=accept-new '$cleanTarget' '$escaped'"
    }

    fun isPackageInstalled(context: Context, pkg: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun isShizukuInstalled(context: Context): Boolean =
        isPackageInstalled(context, "moe.shizuku.privileged.api")

    fun isAndroidLinuxTerminalInstalled(context: Context): Boolean =
        isPackageInstalled(context, "com.android.virtualization.terminal")
}
