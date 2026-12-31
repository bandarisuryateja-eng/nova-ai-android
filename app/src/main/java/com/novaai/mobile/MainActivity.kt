package com.novaai.mobile

import android.Manifest
import android.app.DownloadManager
import android.content.pm.PackageManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arm.aichat.AiChat
import com.arm.aichat.InferenceEngine
import com.arm.aichat.isModelLoaded
import com.novaai.mobile.data.ConversationEntity
import com.novaai.mobile.data.MessageEntity
import com.novaai.mobile.data.NovaDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File

private val Bg = Color(0xFF0B1020)
private val Panel = Color(0xFF151D30)
private val Accent = Color(0xFF8B9CFF)
private val Muted = Color(0xFF9AA6BD)
private val White = Color(0xFFF3F5FA)

private const val MODEL_FILE = "qwen2.5-1.5b-instruct-q4_0.gguf"
private const val MODEL_URL = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_0.gguf"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NovaTheme { NovaApp() } }
    }
}

@Composable
private fun NovaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(background = Bg, surface = Panel, primary = Accent,
            onBackground = White, onSurface = White),
        content = content
    )
}

private data class ChatMessage(val text: String, val fromUser: Boolean)

@Composable
private fun NovaApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = remember { mutableStateListOf<ChatMessage>() }
    var draft by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) }
    var engine by remember { mutableStateOf<InferenceEngine?>(null) }
    var engineState by remember { mutableStateOf<InferenceEngine.State>(InferenceEngine.State.Uninitialized) }
    var modelPath by remember { mutableStateOf(File(context.getExternalFilesDir("models"), MODEL_FILE).absolutePath) }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var downloadId by remember { mutableLongStateOf(-1L) }
    var conversationId by remember { mutableLongStateOf(0L) }
    var statusText by remember { mutableStateOf("Preparing local AI engine…") }
    var busy by remember { mutableStateOf(false) }
    val database = remember { NovaDatabase.get(context) }
    val dao = remember { database.chatDao() }
    val modelFile = remember { File(modelPath) }
    val modelExists = modelFile.exists() && modelFile.length() > 100_000_000L
    val modelReady = engineState is InferenceEngine.State.ModelReady ||
        engineState is InferenceEngine.State.Generating ||
        engineState is InferenceEngine.State.ProcessingUserPrompt

    var voiceStatus by remember { mutableStateOf("Voice mode is off.") }
    var voiceMode by remember { mutableStateOf(false) }
    var pendingVoiceCommand by remember { mutableStateOf<String?>(null) }
    val voiceController = remember(context) {
        VoiceController(context,
            onCommand = { command ->
                if (modelReady) pendingVoiceCommand = command
                else voiceStatus = "Download and load the local model before giving commands."
            },
            onStatus = { voiceStatus = it })
    }
    val microphonePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceMode = true
            voiceController.start()
        } else {
            voiceMode = false
            voiceStatus = "Microphone permission is required for voice control."
        }
    }
    DisposableEffect(voiceController) {
        onDispose { voiceController.shutdown() }
    }

    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            voiceMode = true
            voiceController.start()
        } else {
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }


    LaunchedEffect(Unit) {
        conversationId = withContext(Dispatchers.IO) {
            dao.insertConversation(ConversationEntity(title = "NOVA conversation"))
        }
        dao.observeMessages(conversationId).collect { stored ->
            messages.clear()
            stored.forEach { messages.add(ChatMessage(it.content, it.role == "user")) }
        }
        // This flow collection is intentionally launched separately below.
    }

    LaunchedEffect(context) {
        try {
            val localEngine = withContext(Dispatchers.IO) { AiChat.getInferenceEngine(context.applicationContext) }
            engine = localEngine
            localEngine.state.collect { engineState = it }
        } catch (e: Exception) {
            statusText = "Native engine could not start: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun startModelDownload() {
        if (downloading) return
        scope.launch {
            try {
                val dir = context.getExternalFilesDir("models") ?: error("App model storage is unavailable")
                if (!dir.exists()) dir.mkdirs()
                val destination = File(dir, MODEL_FILE)
                if (destination.exists()) destination.delete()
                val request = DownloadManager.Request(Uri.parse(MODEL_URL))
                    .setTitle("NOVA AI language model")
                    .setDescription("Downloading Qwen2.5 1.5B Instruct (about 1.07 GB)")
                    .setMimeType("application/octet-stream")
                    .setAllowedOverMetered(true)
                    .setAllowedOverRoaming(false)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalFilesDir(context, "models", MODEL_FILE)
                val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                downloadId = manager.enqueue(request)
                downloading = true
                statusText = "Downloading model… You can leave NOVA open or return later."
                withContext(Dispatchers.IO) {
                    var finished = false
                    while (!finished) {
                        val query = DownloadManager.Query().setFilterById(downloadId)
                        manager.query(query).use { cursor ->
                            if (cursor != null && cursor.moveToFirst()) {
                                val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                                val done = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                                val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                                if (total > 0) downloadProgress = done.toFloat() / total.toFloat()
                                when (status) {
                                    DownloadManager.STATUS_SUCCESSFUL -> {
                                        if (!destination.exists() || destination.length() < 100_000_000L) error("Downloaded model file is incomplete")
                                        finished = true
                                    }
                                    DownloadManager.STATUS_FAILED -> {
                                        val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                                        error("Download failed (code $reason). Check your connection and retry.")
                                    }
                                }
                            }
                        }
                        if (!finished) delay(800)
                    }
                }
                downloading = false
                downloadProgress = 1f
                statusText = "Model downloaded. Load it to start offline chat."
            } catch (e: Exception) {
                downloading = false
                statusText = e.message ?: "Model download failed."
            }
        }
    }

    fun loadLocalModel() {
        val localEngine = engine ?: run { statusText = "Engine is still initializing."; return }
        if (!modelFile.exists()) { statusText = "Model file not found. Download it first."; return }
        scope.launch {
            busy = true
            try {
                withTimeout(120_000) {
                    localEngine.state.first { it is InferenceEngine.State.Initialized }
                }
                statusText = "Loading model into memory…"
                withContext(Dispatchers.IO) { localEngine.loadModel(modelPath) }
                withContext(Dispatchers.IO) {
                    localEngine.setSystemPrompt("You are NOVA, a helpful, accurate, concise assistant running locally on an Android phone. Be honest about uncertainty. Do not claim to have internet access or tools unless they are actually available.")
                }
                statusText = "NOVA is ready. Chat now works offline."
            } catch (e: Exception) {
                statusText = "Could not load model: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                busy = false
            }
        }
    }

    fun sendMessage(voicePrompt: String? = null) {
        val prompt = (voicePrompt ?: draft).trim()
        val localEngine = engine
        if (prompt.isEmpty() || localEngine == null || !modelReady || busy) return
        draft = ""
        messages.add(ChatMessage(prompt, true))
        messages.add(ChatMessage("…", false))
        busy = true
        scope.launch {
            try {
                if (conversationId != 0L) withContext(Dispatchers.IO) {
                    dao.insertMessage(MessageEntity(conversationId = conversationId, content = prompt, role = "user"))
                    dao.touchConversation(conversationId)
                }
                val answer = StringBuilder()
                localEngine.sendUserPrompt(prompt, 256).collect { token ->
                    answer.append(token)
                    if (messages.isNotEmpty() && !messages.last().fromUser) {
                        messages[messages.lastIndex] = ChatMessage(answer.toString(), false)
                    }
                }
                if (conversationId != 0L) withContext(Dispatchers.IO) {
                    dao.insertMessage(MessageEntity(conversationId = conversationId, content = answer.toString(), role = "assistant"))
                    dao.touchConversation(conversationId)
                }
                if (answer.isEmpty()) statusText = "The model returned no text. Try a shorter prompt."
                else voiceController.speak(answer.toString())
            } catch (e: Exception) {
                statusText = "Generation error: ${e.message ?: e.javaClass.simpleName}"
                if (messages.isNotEmpty() && !messages.last().fromUser) messages[messages.lastIndex] = ChatMessage(statusText, false)
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(pendingVoiceCommand) {
        val command = pendingVoiceCommand
        if (command != null) {
            pendingVoiceCommand = null
            sendMessage(command)
        }
    }

    fun toggleVoiceMode() {
        if (voiceMode) {
            voiceController.stop()
            voiceMode = false
            voiceStatus = "Voice mode paused."
        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            voiceMode = true
            voiceController.start()
        } else {
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Scaffold(
        containerColor = Bg,
        bottomBar = {
            NavigationBar(containerColor = Panel, contentColor = White) {
                val labels = listOf("Chat", "Agents", "Plugins", "Workspace", "Activity")
                val icons = listOf(Icons.Default.ChatBubbleOutline, Icons.Default.AutoAwesome,
                    Icons.Default.Extension, Icons.Default.Folder, Icons.Default.History)
                labels.forEachIndexed { index, label ->
                    NavigationBarItem(selected = selectedTab == index, onClick = { selectedTab = index },
                        icon = { Icon(icons[index], contentDescription = label) },
                        label = { Text(label, fontSize = 9.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Accent,
                            selectedTextColor = Accent, indicatorColor = Accent.copy(alpha = .14f),
                            unselectedIconColor = Muted, unselectedTextColor = Muted))
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(Bg).padding(horizontal = 18.dp)) {
            TopBar(modelReady)
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { toggleVoiceMode() }, colors = ButtonDefaults.buttonColors(
                    containerColor = if (voiceMode) Color(0xFF245A49) else Panel,
                    contentColor = if (voiceMode) Color(0xFF8BE6B7) else White
                )) {
                    Icon(if (voiceMode) Icons.Default.Mic else Icons.Default.MicNone, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (voiceMode) "Voice ON" else "Enable voice")
                }
                Spacer(Modifier.width(10.dp))
                Text(voiceStatus, color = Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
            }
            if (selectedTab == 0) {
                Text("Your private AI, on-device.", color = White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Text("Model setup", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp, bottom = 12.dp))
                Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Memory, null, tint = Accent)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Qwen2.5 1.5B Instruct · Q4_0", color = White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text("About 1.07 GB · downloaded once, runs offline", color = Muted, fontSize = 11.sp)
                            }
                            if (modelReady) Text("READY", color = Color(0xFF8BE6B7), fontSize = 10.sp)
                        }
                        Text(statusText, color = Muted, fontSize = 11.sp)
                        if (downloading) {
                            LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth(), color = Accent)
                            Text("${(downloadProgress * 100).toInt()}% downloaded", color = Muted, fontSize = 11.sp)
                        } else if (!modelExists) {
                            Button(onClick = { startModelDownload() }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.Download, null); Spacer(Modifier.width(8.dp)); Text("Download model")
                            }
                        } else if (!modelReady) {
                            Button(onClick = { loadLocalModel() }, enabled = !busy && engine != null, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text(if (busy) "Loading…" else "Load offline model")
                            }
                        } else {
                            Text("Offline inference is active. No cloud API is used for chat.", color = Color(0xFF8BE6B7), fontSize = 11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(messages) { message ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start) {
                            Surface(color = if (message.fromUser) Color(0xFF28365B) else Panel,
                                shape = RoundedCornerShape(17.dp), modifier = Modifier.widthIn(max = 310.dp)) {
                                Text(message.text, color = White, fontSize = 14.sp, modifier = Modifier.padding(13.dp))
                            }
                        }
                    }
                }
                Surface(color = Panel, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        BasicTextField(value = draft, onValueChange = { draft = it }, modifier = Modifier.weight(1f),
                            textStyle = androidx.compose.ui.text.TextStyle(color = White, fontSize = 14.sp),
                            decorationBox = { inner -> Box { if (draft.isEmpty()) Text(if (modelReady) "Message NOVA…" else "Download and load the model first…", color = Muted, fontSize = 13.sp); inner() } })
                        Spacer(Modifier.width(8.dp))
                        IconButton(onClick = { sendMessage() }, enabled = modelReady && !busy && draft.isNotBlank(),
                            modifier = Modifier.size(42.dp).background(if (modelReady) Accent else Muted, CircleShape)) {
                            Icon(Icons.Default.ArrowUpward, "Send", tint = Bg)
                        }
                    }
                }
            } else {
                val title = listOf("", "Agents", "Plugins", "Workspace", "Activity")[selectedTab]
                Text(title, color = White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text("This section will be connected after the local inference foundation is stable.", color = Muted, fontSize = 13.sp,
                    modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun TopBar(modelReady: Boolean) {
    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).background(Accent.copy(alpha = .18f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.AutoAwesome, null, tint = Accent)
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text("NOVA AI", color = White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("LOCAL-FIRST ASSISTANT", color = Muted, fontSize = 9.sp, letterSpacing = 1.4.sp)
        }
        Surface(color = Color(0xFF18352E), shape = CircleShape) {
            Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).background(Color(0xFF5CE0A0), CircleShape))
                Spacer(Modifier.width(6.dp))
                Text(if (modelReady) "OFFLINE AI" else "LOCAL", color = Color(0xFF8BE6B7), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
