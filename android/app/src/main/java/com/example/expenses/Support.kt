package com.example.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SupportButton() {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.c(0xFFE3F6EF))
        .let { it }.padding(0.dp)) {
        TextButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text("💬 الدعم الفني (شات مباشر)", fontWeight = FontWeight.Bold, color = Color(0xFF0B9E6F)) }
    }
    if (open) SupportChat { open = false }
}

@Composable
fun SupportChat(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val msgs = remember { mutableStateListOf<Triple<Long, Boolean, String>>() }
    var text by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    val ls = rememberLazyListState()
    // long-poll: الطلب بيفضل مفتوح ويرد أول ما توصل رسالة جديدة
    LaunchedEffect(Unit) {
        while (true) {
            val last = msgs.maxOfOrNull { it.first } ?: 0L
            val r = withContext(Dispatchers.IO) { runCatching { Api.supportGet(ctx, last, true) } }
            r.onSuccess { l -> err = ""; l.filter { n -> msgs.none { it.first == n.first } }.forEach { msgs.add(it) } }
            r.onFailure { err = "مفيش اتصال"; delay(3000) }
        }
    }
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) ls.animateScrollToItem(msgs.size - 1) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
            Column(Modifier.fillMaxSize().background(Th.c(0xFFEFF5F2))) {
                Row(Modifier.fillMaxWidth().background(Color(0xFF0B9E6F)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("الدعم الفني", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        Text(if (err.isBlank()) "متصل · الرد بيوصل فورا" else err, color = Color.White.copy(alpha = .85f), fontSize = 11.sp)
                    }
                    TextButton(onClick = onClose) { Text("إغلاق", color = Color.White) }
                }
                if (msgs.isEmpty()) Text("اكتب مشكلتك أو سؤالك وهيرد عليك الدعم هنا.", Modifier.weight(1f).padding(32.dp), color = Color(0xFF6B8580), fontSize = 13.sp)
                else LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), state = ls, verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
                    items(msgs, key = { it.first }) { m ->
                        val mine = !m.second
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.Start else Arrangement.End) {
                            Text(m.third, Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(16.dp)).background(if (mine) Th.c(0xFFD5F5E6) else Th.card).padding(horizontal = 12.dp, vertical = 8.dp), fontSize = 14.sp)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().background(Th.card).padding(8.dp).navigationBarsPadding().imePadding(), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(text, { text = it }, Modifier.weight(1f), placeholder = { Text("اكتب رسالة...") }, shape = RoundedCornerShape(24.dp), maxLines = 3)
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        val b = text.trim(); if (b.isEmpty()) return@Button
                        text = ""
                        scope.launch { withContext(Dispatchers.IO) { runCatching { Api.supportSend(ctx, b) } } }
                    }, shape = RoundedCornerShape(24.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0B9E6F))) { Text("إرسال") }
                }
            }
        }
    }
}
