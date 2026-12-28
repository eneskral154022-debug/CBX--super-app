package com.cbx.superapp

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder

private val connectClient = OkHttpClient()
private const val CBX_API = "https://preserve-lovely-gotta-adopted.trycloudflare.com"

private fun connectRequest(
    path: String,
    token: String? = null,
    method: String = "GET",
    data: JSONObject? = null
): JSONObject {
    val builder = Request.Builder().url("$CBX_API$path")

    if (token != null) {
        builder.header("Authorization", "Bearer $token")
    }

    if (method == "POST") {
        val body = (data ?: JSONObject()).toString().toRequestBody(
            "application/json; charset=utf-8".toMediaType()
        )
        builder.post(body)
    }

    connectClient.newCall(builder.build()).execute().use { response ->
        val text = response.body?.string().orEmpty()
        val json = JSONObject(text.ifBlank { "{}" })

        if (!response.isSuccessful) {
            throw Exception(json.optString("error", "İşlem başarısız."))
        }

        return json
    }
}

@Composable
fun ConnectAuthScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("cbx_session", Context.MODE_PRIVATE)
    }
    val scope = rememberCoroutineScope()

    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isRegister by remember { mutableStateOf(false) }
    var loggedIn by remember { mutableStateOf(false) }
    var savedUsername by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    var searchText by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf(listOf<String>()) }
    var incomingRequests by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    var friends by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    var selectedFriend by remember { mutableStateOf<Pair<String, String>?>(null) }

    val token = prefs.getString("token", null) ?: ""

    fun loadSocialData() {
        scope.launch {
            loading = true
            try {
                val data = withContext(Dispatchers.IO) {
                    val requests = connectRequest("/friends/requests", token)
                    val friendData = connectRequest("/friends", token)

                    val requestList = mutableListOf<Pair<String, String>>()
                    val requestArray = requests.optJSONArray("requests")
                    for (i in 0 until (requestArray?.length() ?: 0)) {
                        val item = requestArray!!.getJSONObject(i)
                        requestList.add(
                            item.getString("requestId") to item.getString("username")
                        )
                    }

                    val friendList = mutableListOf<Pair<String, String>>()
                    val friendArray = friendData.optJSONArray("friends")
                    for (i in 0 until (friendArray?.length() ?: 0)) {
                        val item = friendArray!!.getJSONObject(i)
                        friendList.add(item.getString("id") to item.getString("username"))
                    }

                    Pair(requestList, friendList)
                }

                incomingRequests = data.first
                friends = data.second
                message = "Bilgiler güncellendi."
            } catch (e: Exception) {
                message = e.message ?: "Bilgiler alınamadı."
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        savedUsername = prefs.getString("username", "") ?: ""
        loggedIn = prefs.getString("token", null) != null
    }

    LaunchedEffect(loggedIn) {
        if (loggedIn) loadSocialData()
    }

    selectedFriend?.let { friend ->
        CbxMessagingScreen(
            friendId = friend.first,
            friendName = friend.second,
            token = token,
            onBack = { selectedFriend = null }
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("CBX Connect", fontSize = 26.sp, color = Color(0xFF17233D))
        Text("Arkadaşlarınla bağlantıda kal.", color = Color.Gray)

        if (loggedIn) {
            Text("Hoş geldin, $savedUsername!", fontSize = 20.sp)

            Button(
                onClick = { loadSocialData() },
                modifier = Modifier.fillMaxWidth(),
                enabled = !loading
            ) {
                Text("Bilgileri yenile")
            }

            HorizontalDivider()

            Text("Arkadaş ara", fontSize = 19.sp)

            OutlinedTextField(
                value = searchText,
                onValueChange = { searchText = it },
                label = { Text("Kullanıcı adı") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Button(
                onClick = {
                    if (searchText.trim().length < 2) {
                        message = "En az 2 karakter gir."
                    } else {
                        scope.launch {
                            loading = true
                            try {
                                val query = URLEncoder.encode(searchText.trim(), "UTF-8")
                                val result = withContext(Dispatchers.IO) {
                                    connectRequest("/users/search?username=$query", token)
                                }
                                val array = result.optJSONArray("users")
                                val list = mutableListOf<String>()
                                for (i in 0 until (array?.length() ?: 0)) {
                                    list.add(array!!.getJSONObject(i).getString("username"))
                                }
                                searchResults = list
                                message = if (list.isEmpty()) {
                                    "Kullanıcı bulunamadı."
                                } else {
                                    "${list.size} kullanıcı bulundu."
                                }
                            } catch (e: Exception) {
                                message = e.message ?: "Arama başarısız."
                            }
                            loading = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !loading
            ) {
                Text("Ara")
            }

            searchResults.forEach { foundUser ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(foundUser)
                        TextButton(
                            onClick = {
                                scope.launch {
                                    loading = true
                                    try {
                                        val data = JSONObject().put("username", foundUser)
                                        val result = withContext(Dispatchers.IO) {
                                            connectRequest(
                                                "/friends/request",
                                                token,
                                                "POST",
                                                data
                                            )
                                        }
                                        message = result.optString("message", "İstek gönderildi.")
                                    } catch (e: Exception) {
                                        message = e.message ?: "İstek gönderilemedi."
                                    }
                                    loading = false
                                }
                            },
                            enabled = !loading
                        ) {
                            Text("İstek gönder")
                        }
                    }
                }
            }

            HorizontalDivider()

            Text("Gelen arkadaşlık istekleri", fontSize = 19.sp)

            if (incomingRequests.isEmpty()) {
                Text("Bekleyen isteğin yok.", color = Color.Gray)
            }

            incomingRequests.forEach { request ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(request.second)
                        Row {
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        loading = true
                                        try {

                                            val data = JSONObject()
                                                .put("requestId", request.first)
                                                .put("action", "accept")
                                            withContext(Dispatchers.IO) {
                                                connectRequest(
                                                    "/friends/respond",
                                                    token,
                                                    "POST",
                                                    data
                                                )
                                            }
                                            message = "Arkadaşlık kabul edildi."
                                            loadSocialData()
                                        } catch (e: Exception) {
                                            message = e.message ?: "İşlem başarısız."
                                        }
                                        loading = false
                                    }
                                },
                                enabled = !loading
                            ) {
                                Text("Kabul et")
                            }

                            TextButton(
                                onClick = {
                                    scope.launch {
                                        loading = true
                                        try {
                                            val data = JSONObject()
                                                .put("requestId", request.first)
                                                .put("action", "reject")
                                            withContext(Dispatchers.IO) {
                                                connectRequest(
                                                    "/friends/respond",
                                                    token,
                                                    "POST",
                                                    data
                                                )
                                            }
                                            message = "İstek reddedildi."
                                            loadSocialData()
                                        } catch (e: Exception) {
                                            message = e.message ?: "İşlem başarısız."
                                        }
                                        loading = false
                                    }
                                },
                                enabled = !loading
                            ) {
                                Text("Reddet")
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Text("Arkadaşlarım", fontSize = 19.sp)

            if (friends.isEmpty()) {
                Text("Henüz arkadaşın yok.", color = Color.Gray)
            }

            friends.forEach { friend ->
                Card(
                    onClick = { selectedFriend = friend },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(friend.second)
                        Text("Mesaj yaz", color = Color(0xFF3478F6))
                    }
                }
            }

            HorizontalDivider()

            Button(
                onClick = {
                    prefs.edit().clear().apply()
                    loggedIn = false
                    savedUsername = ""
                    username = ""
                    password = ""
                    searchResults = emptyList()
                    incomingRequests = emptyList()
                    friends = emptyList()
                    selectedFriend = null
                    message = "Oturum kapatıldı."
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Çıkış yap")
            }
        } else {
            Text(
                if (isRegister) "Yeni hesap oluştur" else "Hesabına giriş yap",
                fontSize = 20.sp
            )

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Kullanıcı adı") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            if (isRegister) {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("E-posta") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Şifre") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Button(
                onClick = {
                    if (username.isBlank() || password.isBlank() ||
                        (isRegister && email.isBlank())
                    ) {
                        message = "Lütfen tüm alanları doldur."
                    } else {
                        scope.launch {
                            loading = true
                            message = ""

                            val result = withContext(Dispatchers.IO) {
                                try {
                                    val data = JSONObject().apply {
                                        put("username", username.trim())
                                        put("password", password)
                                        if (isRegister) put("email", email.trim())
                                    }

                                    val json = connectRequest(
                                        "/${if (isRegister) "register" else "login"}",
                                        method = "POST",
                                        data = data
                                    )

                                    if (isRegister) {
                                        "Kayıt başarılı. Şimdi giriş yapabilirsin."
                                    } else {
                                        prefs.edit()
                                            .putString("token", json.getString("token"))
                                            .putString("username", json.getString("username"))
                                            .apply()
                                        "Giriş başarılı."
                                    }
                                } catch (e: Exception) {
                                    e.message ?: "Sunucuya bağlanılamadı."
                                }
                            }

                            message = result
                            if (isRegister && result.startsWith("Kayıt başarılı")) {
                                isRegister = false
                                password = ""
                            } else if (!isRegister && result == "Giriş başarılı.") {
                                savedUsername = prefs.getString("username", "") ?: ""
                                loggedIn = true
                                password = ""
                            }
                            loading = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !loading
            ) {
                Text(
                    if (loading) "İşlem yapılıyor..."
                    else if (isRegister) "Hesap oluştur" else "Giriş yap"
                )
            }

            TextButton(
                onClick = {
                    isRegister = !isRegister
                    message = ""
                }
            ) {
                Text(
                    if (isRegister) "Zaten hesabım var: Giriş yap"
                    else "Hesabın yok mu? Kayıt ol"
                )
            }
        }

        if (message.isNotBlank()) {
            Text(message, color = Color(0xFF1D3765))
        }
    }
}
