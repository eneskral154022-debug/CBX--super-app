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

private val connectClient = OkHttpClient()
private const val CBX_API = "http://127.0.0.1:3000"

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

    LaunchedEffect(Unit) {
        savedUsername = prefs.getString("username", "") ?: ""
        loggedIn = prefs.getString("token", null) != null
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
            Text("CBX Connect hesabına giriş yaptın.")
            Button(
                onClick = {
                    prefs.edit().clear().apply()
                    loggedIn = false
                    savedUsername = ""
                    username = ""
                    password = ""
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

                                    val body = data.toString().toRequestBody(
                                        "application/json; charset=utf-8".toMediaType()
                                    )

                                    val request = Request.Builder()
                                        .url("$CBX_API/${if (isRegister) "register" else "login"}")
                                        .post(body)
                                        .build()

                                    connectClient.newCall(request).execute().use { response ->
                                        val text = response.body?.string().orEmpty()
                                        val json = JSONObject(text.ifBlank { "{}" })

                                        if (response.isSuccessful) {
                                            if (isRegister) {
                                                "Kayıt başarılı. Şimdi giriş yapabilirsin."
                                            } else {
                                                val token = json.getString("token")
                                                prefs.edit()
                                                    .putString("token", token)
                                                    .putString("username", json.getString("username"))
                                                    .apply()
                                                "Giriş başarılı."
                                            }
                                        } else {
                                            json.optString("error", "İşlem başarısız.")
                                        }
                                    }
                                } catch (e: Exception) {
                                    "Sunucuya bağlanılamadı: ${e.message ?: "Bağlantı hatası"}"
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
