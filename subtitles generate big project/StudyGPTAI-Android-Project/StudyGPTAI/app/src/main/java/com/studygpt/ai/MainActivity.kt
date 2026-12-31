package com.studygpt.ai

import android.content.ContentValues
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Cue(val index: Int, val start: String, val end: String, val text: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { StudyGPTApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyGPTApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var videoUrl by remember { mutableStateOf("") }
    var sourceText by remember { mutableStateOf("") }
    var outputText by remember { mutableStateOf("") }
    var targetLang by remember { mutableStateOf("ur") }
    var sourceLang by remember { mutableStateOf("en") }
    var status by remember { mutableStateOf("Ready — paste a YouTube link or subtitle text.") }
    var busy by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(0) }

    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: error("Could not read the selected file.")
                    }
                }.onSuccess {
                    sourceText = it
                    status = "Subtitle file loaded."
                }.onFailure { status = it.message ?: "Could not open file." }
            }
        }
    }

    val saveFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/x-subrip")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(outputText) }
                    ?: error("Could not save file.")
            }.onSuccess { status = "Export completed." }
                .onFailure { status = it.message ?: "Export failed." }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = androidx.compose.ui.graphics.Color(0xFF8B9CFF),
        secondary = androidx.compose.ui.graphics.Color(0xFF71D7C2),
        background = androidx.compose.ui.graphics.Color(0xFF10131B),
        surface = androidx.compose.ui.graphics.Color(0xFF191E29)
    )) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("StudyGPT AI")
                            Text("Subtitle tools for learning", style = MaterialTheme.typography.labelSmall)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Subtitles") })
                    FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Study tools") })
                }

                if (tab == 0) {
                    Text("1. Get subtitles", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = videoUrl, onValueChange = { videoUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("YouTube video URL") },
                        placeholder = { Text("https://www.youtube.com/watch?v=...") },
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                busy = true
                                status = "Fetching transcript…"
                                runCatching { fetchTranscript(videoUrl) }
                                    .onSuccess {
                                        sourceText = it
                                        status = "Transcript received. Check the text before translating."
                                    }
                                    .onFailure { status = it.message ?: "Transcript request failed." }
                                busy = false
                            }
                        },
                        enabled = !busy && videoUrl.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Extract YouTube transcript") }

                    OutlinedButton(
                        onClick = { openFile.launch("*/*") },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Import SRT / VTT / TXT file") }

                    Text("2. Subtitle text", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = sourceText, onValueChange = { sourceText = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp),
                        label = { Text("Paste or edit subtitles here") },
                        placeholder = { Text("Paste subtitle text or SRT content…") }
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = sourceLang, onValueChange = { sourceLang = it.trim() },
                            modifier = Modifier.weight(1f), label = { Text("From (e.g. en)") },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = targetLang, onValueChange = { targetLang = it.trim() },
                            modifier = Modifier.weight(1f), label = { Text("To (e.g. ur)") },
                            singleLine = true
                        )
                    }
                    Text("Language codes: en, ur, hi, ar, fr, es, de, zh, ja, tr…")

                    Button(
                        onClick = {
                            scope.launch {
                                busy = true
                                status = "Preparing subtitle segments…"
                                runCatching { translateSubtitles(sourceText, sourceLang, targetLang) { done, total ->
                                    status = "Translating $done / $total segments…"
                                } }.onSuccess {
                                    outputText = it
                                    status = "Translation finished. Review the result before exporting."
                                }.onFailure {
                                    status = it.message ?: "Translation failed."
                                }
                                busy = false
                            }
                        },
                        enabled = !busy && sourceText.isNotBlank() && sourceLang.isNotBlank() && targetLang.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (busy) "Working…" else "Translate subtitles") }

                    OutlinedButton(
                        onClick = { if (outputText.isNotBlank()) saveFile.launch("studygpt-translated.srt") },
                        enabled = !busy && outputText.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Export translated SRT") }

                    OutlinedButton(
                        onClick = {
                            outputText = buildPlainText(sourceText)
                            status = "Plain text prepared. Use the export button to save it as a text file."
                        },
                        enabled = sourceText.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Prepare plain text") }

                    if (outputText.isNotBlank()) {
                        Text("3. Result", style = MaterialTheme.typography.titleMedium)
                        SelectionContainer {
                            Text(outputText, modifier = Modifier.fillMaxWidth())
                        }
                    }
                } else {
                    Text("Study tools", style = MaterialTheme.typography.titleLarge)
                    Text("These lightweight study helpers work on the text currently in the subtitle box. They do not call a generative AI model.")
                    Button(
                        onClick = {
                            outputText = makeSummary(sourceText)
                            status = "Extractive summary prepared."
                        },
                        enabled = sourceText.isNotBlank() && !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Create quick summary") }
                    OutlinedButton(
                        onClick = {
                            outputText = makeStudyNotes(sourceText)
                            status = "Study notes prepared."
                        },
                        enabled = sourceText.isNotBlank() && !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Create study notes") }
                    OutlinedButton(
                        onClick = {
                            outputText = makeQuestions(sourceText)
                            status = "Revision prompts prepared."
                        },
                        enabled = sourceText.isNotBlank() && !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Create revision questions") }
                    if (outputText.isNotBlank()) {
                        SelectionContainer { Text(outputText) }
                    }
                }

                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
                    Text(status, modifier = Modifier.fillMaxWidth().padding(12.dp),
                        style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    "No account required. Internet is needed for transcript retrieval and translation. " +
                    "Third-party free services have usage limits and may be unavailable.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private suspend fun fetchTranscript(videoUrl: String): String = withContext(Dispatchers.IO) {
    require(videoUrl.contains("youtube.com/") || videoUrl.contains("youtu.be/")) {
        "Please enter a valid YouTube URL."
    }
    val connection = URL("https://transcribeyoutube.com/api/transcript").openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 15000
        connection.readTimeout = 30000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("Accept", "application/json")
        val body = JSONObject().put("url", videoUrl).toString()
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val response = stream.bufferedReader().use { it.readText() }
        if (code !in 200..299) error("Transcript service returned HTTP $code: ${response.take(250)}")
        val json = JSONObject(response)
        val arr = json.optJSONArray("transcript") ?: error("No transcript found for this video.")
        buildString {
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val start = item.optDouble("start", 0.0)
                val dur = item.optDouble("dur", 0.0)
                val text = item.optString("text", "").replace("\n", " ").trim()
                if (text.isNotBlank()) {
                    append("${i + 1}\n${toSrtTime(start)} --> ${toSrtTime(start + dur)}\n$text\n\n")
                }
            }
        }.ifBlank { error("The video returned an empty transcript.") }
    } finally { connection.disconnect() }
}

private fun toSrtTime(seconds: Double): String {
    val totalMs = (seconds * 1000).toLong().coerceAtLeast(0)
    val h = totalMs / 3_600_000
    val m = (totalMs % 3_600_000) / 60_000
    val s = (totalMs % 60_000) / 1000
    val ms = totalMs % 1000
    return "%02d:%02d:%02d,%03d".format(h, m, s, ms)
}

private fun parseCues(raw: String): List<Cue> {
    val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
    val blocks = normalized.split(Regex("\n\\s*\n"))
    val cues = mutableListOf<Cue>()
    var fallbackIndex = 1
    for (block in blocks) {
        val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val timeIndex = lines.indexOfFirst { it.contains("-->") }
        if (timeIndex >= 0) {
            val times = lines[timeIndex].split("-->")
            if (times.size == 2) {
                val text = lines.drop(timeIndex + 1).joinToString(" ").trim()
                if (text.isNotBlank()) {
                    cues += Cue(fallbackIndex++, times[0].trim(), times[1].trim().split(" ")[0], text)
                }
            }
        } else if (lines.isNotEmpty()) {
            cues += Cue(fallbackIndex++, "", "", lines.joinToString(" "))
        }
    }
    return cues
}

private suspend fun translateSubtitles(
    raw: String, from: String, to: String, progress: (Int, Int) -> Unit
): String = withContext(Dispatchers.IO) {
    val cues = parseCues(raw)
    require(cues.isNotEmpty()) { "No subtitle text found. Paste plain text or valid SRT/VTT." }
    val results = arrayOfNulls<String>(cues.size)
    val semaphore = kotlinx.coroutines.sync.Semaphore(3)
    coroutineScope {
        cues.mapIndexed { index, cue ->
            async {
                semaphore.acquire()
                try {
                    results[index] = translateText(cue.text, from, to)
                    synchronized(progress) {
                        val done = results.count { it != null }
                        progress(done, cues.size)
                    }
                } finally { semaphore.release() }
            }
        }.awaitAll()
    }
    cues.mapIndexed { i, cue ->
        if (cue.start.isNotBlank()) "${cue.index}\n${cue.start} --> ${cue.end}\n${results[i]}\n"
        else results[i] ?: ""
    }.joinToString("\n")
}

private fun translateText(text: String, from: String, to: String): String {
    // MyMemory's documented query limit is 500 bytes; keep each request comfortably below it.
    val pieces = splitForApi(text, 420)
    return pieces.joinToString(" ") { piece ->
        val q = URLEncoder.encode(piece, "UTF-8")
        val pair = URLEncoder.encode("$from|$to", "UTF-8")
        val url = URL("https://api.mymemory.translated.net/get?q=$q&langpair=$pair")
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 12000
            conn.readTimeout = 20000
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream.bufferedReader().use { it.readText() }
            if (code !in 200..299) error("Translation service returned HTTP $code.")
            val json = JSONObject(body)
            val response = json.optJSONObject("responseData")?.optString("translatedText")
            if (response.isNullOrBlank()) error("No translation returned. Daily free limit may have been reached.")
            response
        } finally { conn.disconnect() }
    }
}

private fun splitForApi(text: String, max: Int): List<String> {
    if (text.toByteArray(Charsets.UTF_8).size <= max) return listOf(text)
    val words = text.split(Regex("\\s+"))
    val result = mutableListOf<String>()
    var current = StringBuilder()
    for (word in words) {
        val candidate = if (current.isEmpty()) word else "${current} $word"
        if (candidate.toByteArray(Charsets.UTF_8).size > max && current.isNotEmpty()) {
            result += current.toString()
            current = StringBuilder(word)
        } else {
            if (current.isNotEmpty()) current.append(' ')
            current.append(word)
        }
    }
    if (current.isNotEmpty()) result += current.toString()
    return result
}

private fun stripSubtitleMarkup(raw: String): String =
    raw.replace(Regex("(?m)^\\s*\\d+\\s*$"), "")
        .replace(Regex("(?m)^.*-->.*$"), "")
        .replace(Regex("<[^>]+>"), "")
        .replace(Regex("\\[[^]]*\\]"), "")
        .trim()

private fun buildPlainText(raw: String) = stripSubtitleMarkup(raw)

private fun makeSummary(raw: String): String {
    val sentences = stripSubtitleMarkup(raw).split(Regex("(?<=[.!?])\\s+"))
        .map { it.trim() }.filter { it.length > 25 }
    if (sentences.isEmpty()) return "Add subtitle text first."
    return "QUICK SUMMARY\n\n" + sentences.take(8).joinToString("\n\n")
}

private fun makeStudyNotes(raw: String): String {
    val sentences = stripSubtitleMarkup(raw).split(Regex("(?<=[.!?])\\s+"))
        .map { it.trim() }.filter { it.length > 20 }
    if (sentences.isEmpty()) return "Add subtitle text first."
    return "STUDY NOTES\n\n" + sentences.take(15).mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n\n")
}

private fun makeQuestions(raw: String): String {
    val sentences = stripSubtitleMarkup(raw).split(Regex("(?<=[.!?])\\s+"))
        .map { it.trim() }.filter { it.length > 25 }
    if (sentences.isEmpty()) return "Add subtitle text first."
    return "REVISION PROMPTS\n\n" + sentences.take(10).mapIndexed { i, s ->
        "${i + 1}. Explain this idea in your own words:\n$s"
    }.joinToString("\n\n")
}
