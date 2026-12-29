package com.novaai.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Bg = Color(0xFF0B1020)
private val Panel = Color(0xFF151D30)
private val Accent = Color(0xFF8B9CFF)
private val Muted = Color(0xFF9AA6BD)
private val White = Color(0xFFF3F5FA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NovaTheme { NovaApp() } }
    }
}

@Composable
private fun NovaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Bg,
            surface = Panel,
            primary = Accent,
            onBackground = White,
            onSurface = White
        ),
        content = content
    )
}

private enum class Tab(val label: String) {
    CHAT("Chat"), AGENTS("Agents"), PLUGINS("Plugins"),
    WORKSPACE("Workspace"), ACTIVITY("Activity")
}

private data class ChatMessage(val text: String, val fromUser: Boolean)

@Composable
private fun NovaApp() {
    var selected by remember { mutableStateOf(Tab.CHAT) }
    var draft by remember { mutableStateOf("") }
    val messages = remember {
        mutableStateListOf(
            ChatMessage("Hi! I'm NOVA. Stage 1 is ready. Local model inference will be connected in a later stage.", false)
        )
    }

    Scaffold(
        containerColor = Bg,
        bottomBar = {
            NavigationBar(containerColor = Panel, contentColor = White) {
                val icons = listOf(
                    Icons.Default.ChatBubbleOutline,
                    Icons.Default.AutoAwesome,
                    Icons.Default.Extension,
                    Icons.Default.Folder,
                    Icons.Default.History
                )
                Tab.values().forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selected == tab,
                        onClick = { selected = tab },
                        icon = { Icon(icons[index], contentDescription = tab.label) },
                        label = { Text(tab.label, fontSize = 9.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Accent,
                            selectedTextColor = Accent,
                            indicatorColor = Accent.copy(alpha = 0.14f),
                            unselectedIconColor = Muted,
                            unselectedTextColor = Muted
                        )
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding)
                .background(Bg).padding(horizontal = 18.dp)
        ) {
            TopBar()
            when (selected) {
                Tab.CHAT -> ChatScreen(messages, draft, { draft = it }) {
                    val text = draft.trim()
                    if (text.isNotEmpty()) {
                        messages.add(ChatMessage(text, true))
                        messages.add(ChatMessage(
                            "I received your message. The local AI engine is not connected yet; that is the next integration milestone.",
                            false
                        ))
                        draft = ""
                    }
                }
                Tab.AGENTS -> PlaceholderScreen(
                    Icons.Default.AutoAwesome, "Agents",
                    "Your autonomous agents will appear here.",
                    listOf("Task planner — planned", "Execution engine — planned", "Recovery manager — planned")
                )
                Tab.PLUGINS -> PlaceholderScreen(
                    Icons.Default.Extension, "Plugin library",
                    "Manage local tools and approved integrations.",
                    listOf("File tools — planned", "Coding tools — planned", "Voice tools — planned", "MCP adapters — planned")
                )
                Tab.WORKSPACE -> PlaceholderScreen(
                    Icons.Default.Folder, "Workspace",
                    "Your local projects will live here.",
                    listOf("Project browser", "Code editor", "Project export")
                )
                Tab.ACTIVITY -> PlaceholderScreen(
                    Icons.Default.History, "Activity",
                    "Local task and execution history.",
                    listOf("No background tasks yet", "Execution logs will appear here")
                )
            }
        }
    }
}

@Composable
private fun TopBar() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(42.dp).background(Accent.copy(alpha = .18f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.AutoAwesome, null, tint = Accent) }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text("NOVA AI", color = White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("LOCAL-FIRST ASSISTANT", color = Muted, fontSize = 9.sp, letterSpacing = 1.4.sp)
        }
        Surface(color = Color(0xFF18352E), shape = CircleShape) {
            Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).background(Color(0xFF5CE0A0), CircleShape))
                Spacer(Modifier.width(6.dp))
                Text("LOCAL", color = Color(0xFF8BE6B7), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ChatScreen(
    messages: List<ChatMessage>,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(bottom = 14.dp)) {
            Text("Good to see you.", color = White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text("What would you like to build today?", color = Muted, fontSize = 14.sp)
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            items(messages) { message ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        color = if (message.fromUser) Color(0xFF28365B) else Panel,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.widthIn(max = 310.dp)
                    ) {
                        Text(message.text, color = White, fontSize = 14.sp, modifier = Modifier.padding(14.dp))
                    }
                }
            }
        }
        Surface(color = Panel, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    modifier = Modifier.weight(1f),
                    textStyle = androidx.compose.ui.text.TextStyle(color = White, fontSize = 14.sp),
                    decorationBox = { inner ->
                        Box {
                            if (draft.isEmpty()) Text("Message NOVA...", color = Muted, fontSize = 14.sp)
                            inner()
                        }
                    }
                )
                Spacer(Modifier.width(10.dp))
                IconButton(onClick = onSend, modifier = Modifier.size(40.dp).background(Accent, CircleShape)) {
                    Icon(Icons.Default.ArrowUpward, "Send", tint = Bg)
                }
            }
        }
    }
}

@Composable
private fun PlaceholderScreen(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    rows: List<String>
) {
    Column(Modifier.fillMaxSize()) {
        Text(title, color = White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp, bottom = 20.dp))
        rows.forEach { row ->
            Surface(color = Panel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = Accent)
                    Spacer(Modifier.width(12.dp))
                    Text(row, color = White, fontSize = 14.sp)
                }
            }
        }
        if (title == "Agents") {
            Spacer(Modifier.height(8.dp))
            Text("Agent execution will be enabled after the local model and tool runtime are integrated.", color = Muted, fontSize = 12.sp)
        }
    }
}
