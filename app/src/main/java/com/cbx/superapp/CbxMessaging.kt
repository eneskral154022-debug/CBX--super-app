package com.cbx.superapp

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

private data class CbxChatMessage(
    val id: String,
    val senderId: String,
    val body: String
)

@Composable
fun CbxMessagingScreen(
    friendId: String,
    friendName: String,
    token: String,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var messages by remember { mutableStateOf(listOf<CbxChatMessage>()) }
    var draft by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Bağlanıyor...") }
    var socket by remember { mutableStateOf<WebSocket?>(null) }

    LaunchedEffect(friendId, token) {
        try {
            val client = OkHttpClient()
            val request = Request.Builder()
                .url("http://127.0.0.1:3000/messages/$friendId")
                .header("Authorization", "Bearer $token")
                .get()
                .build()

            val result = withContext(Dispatchers.IO) {
                client.newCall(request).execute().use {
                    JSONObject(it.body?.string() ?: "{}")
                }
            }

            val array = result.optJSONArray("messages")
            val loaded = mutableListOf<CbxChatMessage>()

            for (i in 0 until (array?.length() ?: 0)) {
                val item = array!!.getJSONObject(i)
                loaded.add(
                    CbxChatMessage(
                        item.optString("id"),
                        item.optString("senderId"),
                        item.optString("body")
                    )
                )
            }

            messages = loaded
        } catch (_: Exception) {
            status = "Mesaj geçmişi yüklenemedi"
        }
    }

    DisposableEffect(friendId, token) {
        val client = OkHttpClient()

        val request = Request.Builder()
            .url("ws://127.0.0.1:3001")
            .build()

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(
                    JSONObject()
                        .put("type", "auth")
                        .put("token", token)
                        .toString()
                )
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                scope.launch(Dispatchers.Main) {
                    try {
                        val data = JSONObject(text)

                        when (data.optString("type")) {
                            "authenticated" -> status = "Bağlandı"

                            "message", "message_sent" -> {
                                val msg = CbxChatMessage(
                                    data.optString("id"),
                                    data.optString("senderId"),
                                    data.optString("body")
                                )

                                messages = (messages + msg).distinctBy { it.id }
                            }

                            "error" -> status = data.optString("message")
                        }
                    } catch (_: Exception) {
                        status = "Mesaj okunamadı"
                    }
                }
            }

            override fun onFailure(
                webSocket: WebSocket,
                t: Throwable,
                response: Response?
            ) {
                scope.launch(Dispatchers.Main) {
                    status = "Bağlantı kurulamadı"
                }
            }
        }

        socket = client.newWebSocket(request, listener)

        onDispose {
            socket?.close(1000, "Sohbet kapatıldı")
            socket = null
            client.dispatcher.executorService.shutdown()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(550.dp)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Text("Geri")
            }
            Column {
                Text(friendName, fontSize = 19.sp)
                Text(status, fontSize = 12.sp, color = Color.Gray)
            }
        }

        HorizontalDivider()

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(8.dp)
        ) {
            messages.forEach { msg ->
                val mine = msg.senderId != friendId

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (mine) {
                        Arrangement.End
                    } else {
                        Arrangement.Start
                    }
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (mine) Color(0xFFD9FDD3)
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        Text(
                            msg.body,
                            modifier = Modifier.padding(12.dp),
                            color = Color.Black
                        )
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = draft,
                onValueChange = {
                    if (it.length <= 2000) draft = it
                },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Mesaj yaz...") },
                maxLines = 3
            )

            Spacer(Modifier.width(6.dp))

            Button(
                onClick = {
                    val body = draft.trim()
                    if (body.isNotEmpty()) {
                        val sent = socket?.send(
                            JSONObject()
                                .put("type", "message")
                                .put("receiverId", friendId)
                                .put("body", body)
                                .toString()
                        ) ?: false

                        if (sent) draft = ""
                    }
                },
                enabled = draft.isNotBlank()
            ) {
                Text("Gönder")
            }
        }
    }
}
