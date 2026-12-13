package com.vybeai.chat

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.Firebase
import com.google.firebase.initialize
import com.google.firebase.appcheck.appCheck
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Background = Color(0xFF10101B)
private val Purple = Color(0xFF8855FF)
private val TextWhite = Color(0xFFF5F3FF)
private val AssistantBubble = Color(0xFF252538)

data class ChatMessage(
    val text: String,
    val isUser: Boolean
)

data class ChatConversation(
    val id: String,
    val title: String,
    val messages: List<ChatMessage>,
    val updatedAt: Long
)

private const val CHAT_PREFS = "vybe_chat_history"
private const val CHAT_DATA = "conversations"

private fun loadConversations(context: Context): List<ChatConversation> {
    return try {
        val raw = context.getSharedPreferences(
            CHAT_PREFS, Context.MODE_PRIVATE
        ).getString(CHAT_DATA, null) ?: return emptyList()

        val array = JSONArray(raw)

        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            val messageArray = item.getJSONArray("messages")

            val savedMessages = (0 until messageArray.length()).map {
                val message = messageArray.getJSONObject(it)
                ChatMessage(
                    message.getString("text"),
                    message.getBoolean("isUser")
                )
            }

            ChatConversation(
                item.getString("id"),
                item.getString("title"),
                savedMessages,
                item.optLong("updatedAt", 0L)
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun saveConversations(
    context: Context,
    conversations: List<ChatConversation>
) {
    val array = JSONArray()

    conversations.forEach { conversation ->
        val messageArray = JSONArray()

        conversation.messages.forEach { message ->
            messageArray.put(
                JSONObject()
                    .put("text", message.text)
                    .put("isUser", message.isUser)
            )
        }

        array.put(
            JSONObject()
                .put("id", conversation.id)
                .put("title", conversation.title)
                .put("updatedAt", conversation.updatedAt)
                .put("messages", messageArray)
        )
    }

    context.getSharedPreferences(
        CHAT_PREFS, Context.MODE_PRIVATE
    ).edit()
        .putString(CHAT_DATA, array.toString())
        .apply()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Firebase.initialize(context = this)

        Firebase.appCheck.installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )

        setContent {
            VybeAIApp()
        }
    }
}

@Composable
fun VybeAIApp() {
    val context = LocalContext.current

    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }

    var conversations by remember {
        mutableStateOf(loadConversations(context))
    }

    if (conversations.isEmpty()) {
        val first = ChatConversation(
            UUID.randomUUID().toString(),
            "New chat",
            emptyList(),
            System.currentTimeMillis()
        )

        conversations = listOf(first)
        saveConversations(context, conversations)
    }

    var activeId by remember {
        mutableStateOf(conversations.first().id)
    }

    val activeConversation = conversations.firstOrNull {
        it.id == activeId
    }

    val messages = remember(activeId) {
        mutableStateListOf<ChatMessage>().apply {
            addAll(activeConversation?.messages.orEmpty())
        }
    }

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val model = remember {
        Firebase.ai(
            backend = GenerativeBackend.googleAI()
        ).generativeModel("gemini-3.8-flash")
    }

    val chat = remember(activeId) {
        model.startChat(
            history = messages.map { message ->
                content(
                    role = if (message.isUser) "user" else "model"
                ) {
                    text(message.text)
                }
            }
        )
    }

    fun persistMessages() {
        val currentMessages = messages.toList()

        conversations = conversations.map { conversation ->
            if (conversation.id == activeId) {
                val firstQuestion = currentMessages
                    .firstOrNull { it.isUser }?.text

                conversation.copy(
                    title = firstQuestion?.take(32)
                        ?: conversation.title,
                    messages = currentMessages,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                conversation
            }
        }.sortedByDescending { it.updatedAt }

        saveConversations(context, conversations)
    }

    fun createNewChat() {
        val newChat = ChatConversation(
            UUID.randomUUID().toString(),
            "New chat",
            emptyList(),
            System.currentTimeMillis()
        )

        conversations = listOf(newChat) + conversations
        saveConversations(context, conversations)

        activeId = newChat.id
        input = ""
        showHistory = false
    }

    fun sendMessage() {
        val question = input.trim()

        if (question.isEmpty() || loading) return

        messages.add(ChatMessage(question, true))
        persistMessages()

        input = ""
        loading = true

        scope.launch {
            try {
                val response = chat.sendMessage(question)

                messages.add(
                    ChatMessage(
                        response.text
                            ?: "I couldn't generate a response. Please try again.",
                        false
                    )
                )

                persistMessages()

            } catch (e: Exception) {
                messages.add(
                    ChatMessage(
                        "Sorry, something went wrong. Please try again.\n" +
                            (e.localizedMessage ?: ""),
                        false
                    )
                )

                persistMessages()

            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(messages.size, loading) {
        val lastIndex = messages.size - 1 +
            if (loading) 1 else 0

        if (lastIndex >= 0) {
            listState.animateScrollToItem(lastIndex)
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Purple,
            background = Background,
            surface = AssistantBubble
        )
    ) {
        Scaffold(
            containerColor = Background,

            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF191927))
                        .statusBarsPadding()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "✦ VYBE AI",
                            color = Purple,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            activeConversation?.title
                                ?: "Your intelligent assistant",
                            color = Color.LightGray,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }

                    IconButton(
                        enabled = !loading,
                        onClick = { showHistory = true }
                    ) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = "Chat history",
                            tint = TextWhite
                        )
                    }

                    IconButton(
                        enabled = !loading,
                        onClick = { createNewChat() }
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "New chat",
                            tint = TextWhite
                        )
                    }
                }
            },

            bottomBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF191927))
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        enabled = !loading,
                        placeholder = {
                            Text(
                                "Message VYBE AI...",
                                color = Color.Gray
                            )
                        },
                        shape = RoundedCornerShape(25.dp),
                        maxLines = 5,
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = { sendMessage() }
                        ),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color(0xFF29293B),
                            unfocusedContainerColor = Color(0xFF29293B),
                            focusedTextColor = TextWhite,
                            unfocusedTextColor = TextWhite,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            cursorColor = Purple
                        )
                    )

                    Spacer(Modifier.width(8.dp))

                    IconButton(
                        enabled = input.isNotBlank() && !loading,
                        onClick = { sendMessage() },
                        modifier = Modifier
                            .size(50.dp)
                            .background(
                                Purple,
                                RoundedCornerShape(50)
                            )
                    ) {
                        Icon(
                            Icons.Default.Send,
                            contentDescription = "Send",
                            tint = Color.White
                        )
                    }
                }
            }

        ) { padding ->

            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(
                            "✦",
                            color = Purple,
                            fontSize = 65.sp
                        )

                        Spacer(Modifier.height(12.dp))

                        Text(
                            "Hello, welcome to VYBE AI",
                            color = TextWhite,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(10.dp))

                        Text(
                            "Your ideas start here.",
                            color = Color.LightGray,
                            fontSize = 15.sp
                        )

                        Spacer(Modifier.height(25.dp))

                        Text(
                            "Ask me anything. I'm ready to help.",
                            color = Purple,
                            fontSize = 14.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(horizontal = 14.dp),
                    contentPadding = PaddingValues(
                        top = 18.dp,
                        bottom = 18.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(messages) { message ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = if (message.isUser)
                                Alignment.End
                            else Alignment.Start
                        ) {
                            Text(
                                if (message.isUser) "YOU" else "✦ VYBE AI",
                                color = if (message.isUser)
                                    Purple
                                else Color.LightGray,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(8.dp)
                            )

                            Surface(
                                color = if (message.isUser)
                                    Purple
                                else AssistantBubble,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.widthIn(max = 310.dp)
                            ) {
                                Text(
                                    message.text,
                                    color = TextWhite,
                                    fontSize = 15.sp,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }

                    if (loading) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = Purple,
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp
                                )

                                Text(
                                    "VYBE AI is thinking...",
                                    color = Color.LightGray,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showHistory) {
            AlertDialog(
                onDismissRequest = { showHistory = false },
                containerColor = Color(0xFF191927),

                title = {
                    Text(
                        "Chat history",
                        color = TextWhite,
                        fontWeight = FontWeight.Bold
                    )
                },

                text = {
                    Column(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        conversations.forEach { conversation ->
                            TextButton(
                                onClick = {
                                    activeId = conversation.id
                                    input = ""
                                    showHistory = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        conversation.title,
                                        color = if (
                                            conversation.id == activeId
                                        ) Purple else TextWhite,
                                        maxLines = 1
                                    )

                                    Text(
                                        "\${conversation.messages.size} messages",
                                        color = Color.LightGray,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                },

                confirmButton = {
                    TextButton(
                        onClick = { showHistory = false }
                    ) {
                        Text("Close", color = Purple)
                    }
                }
            )
        }
    }
}
