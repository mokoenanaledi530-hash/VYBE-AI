package com.vybeai.chat
import androidx.activity.ComponentActivity

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

    val chat = remember {
        Firebase.ai(
            backend = GenerativeBackend.googleAI()
        ).generativeModel("gemini-3.8-flash").startChat()
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Purple,
            background = Background,
            surface = Color(0xFF191927)
        )
    ) {
        Scaffold(
            containerColor = Background,
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF191927))
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            "VYBE AI",
                            color = Purple,
                            fontSize = 25.sp
                        )
                        Text(
                            "Your intelligent assistant",
                            color = Color.LightGray,
                            fontSize = 12.sp
                        )
                    }

                    IconButton(
                        onClick = {
                            messages.clear()
                            input = ""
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
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        enabled = !loading,
                        placeholder = {
                            Text("Ask VYBE anything...")
                        },
                        shape = RoundedCornerShape(24.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color(0xFF29293B),
                            unfocusedContainerColor = Color(0xFF29293B),
                            focusedTextColor = TextWhite,
                            unfocusedTextColor = TextWhite
                        )
                    )

                    Spacer(Modifier.width(8.dp))

                    IconButton(
                        enabled = input.isNotBlank() && !loading,
                        onClick = {
                            val question = input.trim()

                            if (question.isNotEmpty()) {
                                messages.add(ChatMessage(question, true))
                                input = ""
                                loading = true

                                scope.launch {
                                    try {
                                        val response =
                                            chat.sendMessage(question)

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
                                                "Sorry, I couldn't connect. Please check your internet and Firebase setup. ${e.localizedMessage ?: ""}",
                                                false
                                            )
                                        )
                                    } finally {
                                        loading = false
                                    }
                                }
                            }
                        }
                    ) {
                        Icon(
                            Icons.Default.Send,
                            contentDescription = "Send",
                            tint = Purple
                        )
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (messages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "✦",
                                color = Purple,
                                fontSize = 58.sp
                            )
                            Text(
                                "Hello, welcome to VYBE AI",
                                color = TextWhite,
                                fontSize = 22.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "What would you like to explore today?",
                                color = Color.LightGray,
                                fontSize = 14.sp
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(messages) { message ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                    if (message.isUser)
                                        Arrangement.End
                                    else Arrangement.Start
                            ) {
                                Surface(
                                    color = if (message.isUser)
                                        Purple
                                    else Color(0xFF252538),
                                    shape = RoundedCornerShape(18.dp)
                                ) {
                                    Text(
                                        message.text,
                                        color = TextWhite,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        }

                        if (loading) {
                            item {
                                CircularProgressIndicator(
                                    color = Purple,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
