package dev.shipit.demo

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File

data class AnrReport(
    val timestampMs: Long,
    val description: String?,
    val trace: String?,
)

object LastAnrReader {

    fun read(context: Context): AnrReport? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return null
        }
        val manager = context.getSystemService(
            ActivityManager::class.java,
        )
        val exits = manager.getHistoricalProcessExitReasons(
            context.packageName,
            0,
            10,
        )
        val anr = exits.firstOrNull { exit ->
            exit.reason == ApplicationExitInfo.REASON_ANR
        }
        if (anr == null) {
            return null
        }
        val trace = anr.traceInputStream
            ?.bufferedReader()
            ?.use { reader -> reader.readText() }
        return AnrReport(anr.timestamp, anr.description, trace)
    }

    fun saveTrace(context: Context, trace: String): File {
        val out = File(context.filesDir, "last-anr-trace.txt")
        out.writeText(trace)
        return out
    }

    fun threadBlock(trace: String, threadName: String): String? {
        val lines = trace.lines()
        val start = lines.indexOfFirst { line ->
            line.startsWith("\"$threadName\"")
        }
        if (start < 0) {
            return null
        }
        val end = (start until lines.size)
            .firstOrNull { index -> lines[index].isBlank() }
            ?: lines.size
        return lines
            .subList(start, minOf(end, start + MAX_BLOCK_LINES))
            .joinToString("\n")
    }

    private const val MAX_BLOCK_LINES = 18
}
