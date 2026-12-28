package com.cbx.superapp

import java.util.UUID
import org.webrtc.SessionDescription
import org.webrtc.PeerConnection
import org.webrtc.IceCandidate
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.content.pm.PackageManager
import android.Manifest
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

    var rtc by remember { mutableStateOf<CbxWebRtc?>(null) }
    var callId by remember { mutableStateOf("") }
    var incomingOffer by remember { mutableStateOf<JSONObject?>(null) }
    val queuedIceCandidates = remember { mutableStateListOf<IceCandidate>() }
    var incomingCall by remember { mutableStateOf(false) }
    var inCall by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var callStatus by remember { mutableStateOf("") }
    val context = LocalContext.current

    var pendingCallAction by remember { mutableStateOf("") }

    var startCallAction: () -> Unit = {}
    var acceptCallAction: () -> Unit = {}

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (pendingCallAction == "start") startCallAction()
            if (pendingCallAction == "accept") acceptCallAction()
        } else {
            callStatus = "Mikrofon izni gerekli."
        }
        pendingCallAction = ""
    }

    fun sendSignal(type: String, extra: JSONObject = JSONObject()) {
        val packet = JSONObject()
            .put("type", type)
            .put("receiverId", friendId)
            .put("callId", callId)

        val keys = extra.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            packet.put(key, extra.get(key))
        }
        socket?.send(packet.toString())
    }

    fun finishCall(sendHangup: Boolean) {
        if (sendHangup && callId.isNotBlank()) {
            sendSignal("call_hangup")
        }
        rtc?.close()
        rtc = null
        inCall = false
        incomingCall = false
        incomingOffer = null
        muted = false
        callId = ""
    }

    startCallAction = {
        callId = UUID.randomUUID().toString()
        callStatus = "Aranıyor..."
        val engine = CbxWebRtc(
            context,
            onIceCandidate = { candidate ->
                sendSignal(
                    "ice_candidate",
                    JSONObject().put(
                        "candidate",
                        JSONObject()
                            .put("sdpMid", candidate.sdpMid)
                            .put("sdpMLineIndex", candidate.sdpMLineIndex)
                            .put("candidate", candidate.sdp)
                    )
                )
            },
            onConnectionState = { state ->
                callStatus = state.toString()
                if (state == PeerConnection.PeerConnectionState.CONNECTED) {
                    inCall = true
                }
                if (state == PeerConnection.PeerConnectionState.FAILED ||
                    state == PeerConnection.PeerConnectionState.DISCONNECTED
                ) {
                    callStatus = "Bağlantı kesildi"
                }
            }
        )
        rtc = engine
        if (engine.createPeer()) {
            engine.createOffer { offer ->
                if (offer != null) {
                    sendSignal(
                        "call_offer",
                        JSONObject()
                            .put("callType", "audio")
                            .put(
                                "sdp",
                                JSONObject()
                                    .put("type", offer.type.canonicalForm())
                                    .put("sdp", offer.description)
                            )
                    )
                } else {
                    callStatus = "Arama başlatılamadı"
                }
            }
        } else {
            callStatus = "Bağlantı hazırlanamadı"
        }
    }

    acceptCallAction = {
        val offerData = incomingOffer
        val sdp = offerData?.optJSONObject("sdp")
        if (sdp != null) {
            val engine = CbxWebRtc(
                context,
                onIceCandidate = { candidate ->
                    sendSignal(
                        "ice_candidate",
                        JSONObject().put(
                            "candidate",
                            JSONObject()
                                .put("sdpMid", candidate.sdpMid)
                                .put("sdpMLineIndex", candidate.sdpMLineIndex)
                                .put("candidate", candidate.sdp)
                        )
                    )
                },
                onConnectionState = { state ->
                    callStatus = state.toString()
                    if (state == PeerConnection.PeerConnectionState.CONNECTED) {
                        inCall = true
                    }
                }
            )
            rtc = engine
            if (engine.createPeer()) {
                engine.setRemoteDescription(
                    SessionDescription(
                        SessionDescription.Type.OFFER,
                        sdp.optString("sdp")
                    )
                ) { success ->
                    if (success) {
                        queuedIceCandidates.toList().forEach {
                            engine.addIceCandidate(it)
                        }
                        queuedIceCandidates.clear()

                        engine.createAnswer { answer ->
                            if (answer != null) {
                                sendSignal(
                                    "call_answer",
                                    JSONObject().put(
                                        "sdp",
                                        JSONObject()
                                            .put("type", answer.type.canonicalForm())
                                            .put("sdp", answer.description)
                                    )
                                )
                                incomingCall = false
                                callStatus = "Cevap gönderildi"
                            } else {
                                callStatus = "Cevap oluşturulamadı"
                            }
                        }
                    } else {
                        callStatus = "Arama teklifi alınamadı"
                    }
                }
            }
        }
    }

    fun requestCallPermission(action: String) {
        pendingCallAction = action
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingCallAction = ""
            if (action == "start") startCallAction()
            if (action == "accept") acceptCallAction()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }



    LaunchedEffect(friendId, token) {
        try {
            val client = OkHttpClient()
            val request = Request.Builder()
                .url("https://preserve-lovely-gotta-adopted.trycloudflare.com/messages/$friendId")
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
            .url("wss://ideas-windsor-urge-conversation.trycloudflare.com")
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

                        "call_offer" -> {
                            if (data.optString("senderId") == friendId) {
                                callId = data.optString("callId")
                                incomingOffer = data
                                incomingCall = true
                                callStatus = "${friendName} arıyor..."
                            }
                        }

                        "call_answer" -> {
                            if (data.optString("senderId") == friendId &&
                                data.optString("callId") == callId
                            ) {
                                val sdp = data.optJSONObject("sdp")
                                if (sdp != null) {
                                    rtc?.setRemoteDescription(
                                        SessionDescription(
                                            SessionDescription.Type.ANSWER,
                                            sdp.optString("sdp")
                                        )
                                    ) { success ->
                                        callStatus = if (success) "Bağlandı" else "Cevap alınamadı"
                                        inCall = success
                                    }
                                }
                            }
                        }

                        "ice_candidate" -> {
                            if (data.optString("senderId") == friendId &&
                                data.optString("callId") == callId
                            ) {
                                val candidate = data.optJSONObject("candidate")
                                if (candidate != null) {
                                    val ice = IceCandidate(
                                        candidate.optString("sdpMid"),
                                        candidate.optInt("sdpMLineIndex"),
                                        candidate.optString("candidate")
                                    )
                                    val activeRtc = rtc
                                    if (activeRtc != null) {
                                        activeRtc.addIceCandidate(ice)
                                    } else {
                                        queuedIceCandidates.add(ice)
                                    }
                                }
                            }
                        }

                        "call_reject", "call_hangup", "call_error" -> {
                            if (data.optString("callId") == callId) {
                                rtc?.close()
                                rtc = null
                                inCall = false
                                incomingCall = false
                                incomingOffer = null
                                callStatus = data.optString("message", "Arama sona erdi")
                            }
                        }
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

    if (incomingCall) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Gelen arama") },
            text = { Text("$friendName seni arıyor.") },
            confirmButton = {
                TextButton(onClick = { requestCallPermission("accept") }) {
                    Text("Kabul et")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    sendSignal("call_reject")
                    finishCall(false)
                    callStatus = "Arama reddedildi"
                }) {
                    Text("Reddet")
                }
            }
        )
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
            Column(modifier = Modifier.weight(1f)) {
                Text(friendName, fontSize = 19.sp)
                Text(status, fontSize = 12.sp, color = Color.Gray)
                if (callStatus.isNotBlank()) {
                    Text(callStatus, fontSize = 11.sp, color = Color.Gray)
                }
            }
            if (inCall) {
                TextButton(onClick = { muted = !muted; rtc?.setMuted(muted) }) {
                    Text(if (muted) "Sesi aç" else "Sessiz")
                }
                TextButton(onClick = { finishCall(true) }) {
                    Text("Kapat")
                }
            } else if (!incomingCall) {
                TextButton(onClick = { requestCallPermission("start") }) {
                    Text("Ara")
                }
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
