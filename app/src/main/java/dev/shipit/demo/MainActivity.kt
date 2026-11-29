package dev.shipit.demo

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val repository by lazy {
        SettingsRepository(File(filesDir, "settings.txt"))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    AnrLabScreen(repository)
                }
            }
        }
    }
}

@Composable
private fun AnrLabScreen(repository: SettingsRepository) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var status by remember { mutableStateOf("Idle") }
    var report by remember { mutableStateOf<String?>(null) }
    var heartbeatMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        val start = System.currentTimeMillis()
        while (true) {
            delay(100)
            heartbeatMs = System.currentTimeMillis() - start
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "ANR Lab (${Variant.LABEL})",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Main thread heartbeat: %.1f s"
                .format(heartbeatMs / 1000.0),
            fontSize = 22.sp,
            color = Color(0xFF7EE787),
        )
        Text(text = "Status: $status", fontSize = 22.sp)

        Button(
            onClick = {
                repository.startSync()
                status = "Sync running (15 s, holds the lock)"
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Start sync", fontSize = 22.sp)
        }

        Button(
            onClick = {
                status = "Loading settings…"
                scope.launch {
                    val text = SettingsLoader.load(repository)
                    status = "Loaded ${text.lines().size} lines"
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Open settings", fontSize = 22.sp)
        }

        OutlinedButton(
            onClick = {
                status = "Reading ApplicationExitInfo…"
                scope.launch {
                    report = withContext(Dispatchers.IO) {
                        describeLastAnr(context)
                    }
                    status = "Idle"
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Show last ANR trace", fontSize = 22.sp)
        }

        val shown = report
        if (shown != null) {
            Text(
                text = shown,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

private fun describeLastAnr(context: Context): String {
    val anr = runCatching { LastAnrReader.read(context) }
        .getOrElse { error -> return "Could not read: $error" }
    if (anr == null) {
        return "No ANR recorded for this app."
    }
    val time = DateFormat
        .getDateTimeInstance()
        .format(Date(anr.timestampMs))
    val header = buildString {
        appendLine("Reason: ANR at $time")
        appendLine("Description: ${anr.description}")
    }
    val trace = anr.trace
    if (trace == null) {
        return header + "No trace kept by the system."
    }
    val saved = LastAnrReader.saveTrace(context, trace)
    val main = LastAnrReader.threadBlock(trace, "main")
    val worker = LastAnrReader.threadBlock(trace, "settings-sync")
    return buildString {
        append(header)
        appendLine("Full trace: files/${saved.name}")
        appendLine()
        appendLine(main ?: "\"main\" thread not found in trace")
        appendLine()
        appendLine(worker ?: "\"settings-sync\" thread not found")
    }
}
