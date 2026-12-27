package com.cbx.superapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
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

private val Navy = Color(0xFF101D3A)
private val Blue = Color(0xFF3478F6)
private val Pale = Color(0xFFF3F6FC)
private val Ink = Color(0xFF17233D)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CbxApp() }
    }
}

@Composable
fun CbxApp() {
    var page by remember { mutableStateOf("home") }
    MaterialTheme(colorScheme = lightColorScheme(primary = Blue, background = Pale, surface = Color.White)) {
        Scaffold(
            containerColor = Pale,
            bottomBar = {
                NavigationBar(containerColor = Color.White) {
                    NavigationBarItem(selected = page == "home", onClick = { page = "home" },
                        icon = { Icon(Icons.Default.Home, null) }, label = { Text("Ana Sayfa") })
                    NavigationBarItem(selected = page == "ai", onClick = { page = "ai" },
                        icon = { Icon(Icons.Default.AutoAwesome, null) }, label = { Text("CBX AI") })
                    NavigationBarItem(selected = page == "connect", onClick = { page = "connect" },
                        icon = { Icon(Icons.Default.People, null) }, label = { Text("Connect") })
                    NavigationBarItem(selected = page == "profile", onClick = { page = "profile" },
                        icon = { Icon(Icons.Default.Person, null) }, label = { Text("Profil") })
                }
            }
        ) { padding ->
            when (page) {
                "ai" -> AiScreen(Modifier.padding(padding))
                "connect" -> ConnectAuthScreen(Modifier.padding(padding))
                "profile" -> ProfileScreen(Modifier.padding(padding))
                else -> HomeScreen(Modifier.padding(padding), onAi = { page = "ai" }, onConnect = { page = "connect" })
            }
        }
    }
}

@Composable
fun Header() {
    Column(Modifier.fillMaxWidth().background(Navy).padding(horizontal = 22.dp, vertical = 24.dp)) {
        Text("CBX", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
        Text("SUPER APP  •  0.1.0", color = Color(0xFFB9C9E8), fontSize = 12.sp)
    }
}

@Composable
fun HomeScreen(modifier: Modifier, onAi: () -> Unit, onConnect: () -> Unit) {
    Column(modifier.fillMaxSize()) {
        Header()
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Merhaba!", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("CBX dünyasına hoş geldin. Nereden başlamak istersin?", color = Color.Gray)
            FeatureCard("CBX AI", "Kendi yapay zekâ asistanın", Icons.Default.AutoAwesome, onAi)
            FeatureCard("CBX Connect", "Arkadaşlarınla iletişim kur", Icons.Default.VideoCall, onConnect)
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F0FF)), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Geliştirme durumu", fontWeight = FontWeight.Bold, color = Navy)
                    Spacer(Modifier.height(5.dp))
                    Text("Arayüz prototipi hazır. Yapay zekâ modeli ve gerçek zamanlı aramalar sonraki aşamada bağlanacak.",
                        color = Ink, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun FeatureCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, action: () -> Unit) {
    Card(onClick = action, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(Color(0xFFEAF1FF), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Blue)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = Ink, fontSize = 17.sp)
                Text(subtitle, color = Color.Gray, fontSize = 13.sp)
            }
            Icon(Icons.Default.ChevronRight, null, tint = Blue)
        }
    }
}

@Composable
fun AiScreen(modifier: Modifier) {
    var prompt by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize()) {
        Header()
        Column(Modifier.weight(1f).padding(18.dp)) {
            Text("CBX AI", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("CBX 1.0 • Model bağlantısı henüz eklenmedi", color = Color.Gray, fontSize = 12.sp)
            Spacer(Modifier.height(18.dp))
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Text(if (sent) "Mesajın arayüz prototipine eklendi. Gerçek yanıtlar için CBX model sunucusu bağlanacak."
                    else "Merhaba! Ben CBX AI. Model sunucusu bağlandığında burada seninle konuşabileceğim.",
                    Modifier.padding(16.dp), color = Ink)
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = prompt, onValueChange = { prompt = it }, modifier = Modifier.weight(1f),
                placeholder = { Text("CBX AI'ya mesaj yaz...") }, shape = RoundedCornerShape(18.dp), maxLines = 3)
            IconButton(onClick = { if (prompt.isNotBlank()) { sent = true; prompt = "" } }) {
                Icon(Icons.Default.Send, "Gönder", tint = Blue)
            }
        }
    }
}

@Composable
fun ConnectScreen(modifier: Modifier) {
    Column(modifier.fillMaxSize()) {
        Header()
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("CBX Connect", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("Arkadaşlarınla bağlantıda kal.", color = Color.Gray)
            OutlinedTextField(value = "", onValueChange = {}, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Kullanıcı adı ara") }, leadingIcon = { Icon(Icons.Default.Search, null) },
                shape = RoundedCornerShape(16.dp), enabled = false)
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Henüz arkadaş yok", fontWeight = FontWeight.Bold, color = Ink)
                    Text("Hesap sistemi ve arkadaş arama servisi bağlandığında kullanıcıları burada göreceksin.",
                        color = Color.Gray, fontSize = 13.sp)
                }
            }
            Text("Yakında: sesli arama • görüntülü arama • çevrimiçi durumu", color = Blue, fontSize = 13.sp)
        }
    }
}

@Composable
fun ProfileScreen(modifier: Modifier) {
    Column(modifier.fillMaxSize()) {
        Header()
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Profil", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text("CBX hesabın", color = Color.Gray)
            OutlinedTextField(value = "", onValueChange = {}, enabled = false, modifier = Modifier.fillMaxWidth(), label = { Text("Kullanıcı adı") })
            OutlinedTextField(value = "", onValueChange = {}, enabled = false, modifier = Modifier.fillMaxWidth(), label = { Text("E-posta") })
            Text("Üyelik ve profil servisleri sonraki sürümde eklenecek.", color = Color.Gray, fontSize = 13.sp)
        }
    }
}
