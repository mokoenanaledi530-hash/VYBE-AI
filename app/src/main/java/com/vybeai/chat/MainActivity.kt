package com.vybeai.chat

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
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.Firebase
import com.google.firebase.initialize
import com.google.firebase.appcheck.appCheck
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import kotlinx.coroutines.launch

private val Background = Color(0xFF10101B)
private val Purple = Color(0xFF8855FF)
private val TextWhite = Color(0xFFF5F3FF)
private val AssistantBubble = Color(0xFF252538)

data class ChatMessage(
    val text: String,
    val isUser: Boolean
)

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
    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    val messages = remember {
        mutableStateListOf<ChatMessage>()
    }

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val model = remember {
        Firebase.ai(
            backend = GenerativeBackend.googleAI()
        ).generativeModel("gemini-3.8-flash")
    }

    var chat by remember {
        mutableStateOf(model.startChat())
    }

    fun sendMessage() {
        val question = input.trim()

        if (question.isEmpty() || loading) return

        messages.add(ChatMessage(question, true))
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
            } catch (e: Exception) {
                messages.add(
                    ChatMessage(
                        "Sorry, something went wrong. Please try again.\n${e.localizedMessage ?: ""}",
                        false
                    )
                )
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(messages.size, loading) {
        val lastIndex = messages.size - 1 + if (loading) 1 else 0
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
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            "✦ VYBE AI",
                            color = Purple,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            "Your intelligent assistant",
                            color = Color.LightGray,
                            fontSize = 12.sp
                        )
                    }

                    IconButton(
                        enabled = !loading,
                        onClick = {
                            messages.clear()
                            input = ""
                            chat = model.startChat()
                        }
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
                        .padding(horizontal = 12.dp, vertical = 10.dp),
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
                            contentDescription = "Send message",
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
                                modifier = Modifier.padding(
                                    horizontal = 8.dp,
                                    vertical = 4.dp
                                )
                            )

                            Surface(
                                color = if (message.isUser)
                                    Purple
                                else AssistantBubble,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.widthIn(max = 310.dp)
                            ) {
                                Text(
                                    text = message.text,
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
    }
}
