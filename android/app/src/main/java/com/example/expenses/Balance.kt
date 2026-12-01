package com.example.expenses

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun BalanceCard(local: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var pick by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<WalletInfo?>(null) }
    var txt by remember { mutableStateOf("") }
    val addedB = Wallets.added(ctx)
    val bal = remember(tick, addedB) { Wallets.load(ctx).filterKeys { it in addedB } }
    var txs by remember { mutableStateOf<List<Tx>>(emptyList()) }
    LaunchedEffect(tick, addedB) {
        txs = withContext(Dispatchers.IO) { runCatching { AppDb.get(ctx).dao().snapshot() }.getOrDefault(emptyList()) }
    }
    // الرصيد بيتحرك مع كل حركة: آخر رصيد رسمي + الحركات اللي بعده
    val est = remember(tick, addedB, txs) { WalletStats.homeEstimates(Wallets.load(ctx), txs) }
    // يتحدث لما توصل رسالة جديدة
    DisposableEffect(Unit) {
        val rc = object : android.content.BroadcastReceiver() { override fun onReceive(c: android.content.Context, i: android.content.Intent) { tick++ } }
        val f = android.content.IntentFilter("com.bcash.REFRESH")
        if (android.os.Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(rc, f, android.content.Context.RECEIVER_NOT_EXPORTED) else ctx.registerReceiver(rc, f)
        onDispose { runCatching { ctx.unregisterReceiver(rc) } }
    }
    val others = remember(tick, addedB) { Wallets.load(ctx).filterKeys { it !in addedB } }
    val fmt = remember { SimpleDateFormat("d/M HH:mm", Locale("ar")) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.card).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("أرصدة المحافظ", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); InfoDot("أرصدة المحافظ", "الرقم = آخر رصيد رسمي وصل من رسالة أو من تحديث الرصيد، وبعده كل حركة من المحفظة دي بتتخصم أو تتضاف عليه. لو مكتوب «تقديري» يبقى الرقم محسوب من الحركات، وأول ما توصل رسالة فيها رصيد حقيقي بيرجع يتثبت عليه. بتظهر بس المحافظ اللي أضفتها.")
            TextButton(onClick = { pick = true }) { Text("تحديث الرصيد") }
        }
        if (bal.isEmpty()) Text("لسه مفيش رصيد. اضغط تحديث الرصيد واطلب الكود، ولما توصلك رسالة الرصيد هتتسجل لوحدها.", fontSize = 11.sp, color = Color.Gray)
        if (bal.size > 1) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("الإجمالي", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            if (bal.keys.any { est[it]?.third == true }) Text("تقديري", fontSize = 10.sp, color = Color.Gray, modifier = Modifier.padding(end = 6.dp))
            Text(AppLock.mask(AppLock.hide.value, "%,.2f ج.م".format(Locale.US, bal.keys.sumOf { est[it]?.first ?: bal[it]?.first ?: 0.0 })), fontWeight = FontWeight.ExtraBold)
        }
        bal.entries.sortedBy { it.key }.forEach { (w, v) ->
            val e = est[w] ?: Triple(v.first, v.second, false)
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(w, fontWeight = FontWeight.SemiBold)
                    Text((if (e.third) "تقديري · آخر رصيد " else "آخر تحديث ") + fmt.format(Date(e.second)), fontSize = 10.sp, color = Color.Gray)
                }
                Text(AppLock.mask(AppLock.hide.value, "%,.2f ج.م".format(Locale.US, e.first)), fontWeight = FontWeight.ExtraBold, color = Color(0xFF0E9A6B))
            }
        }
    }
    if (others.isNotEmpty()) Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Th.c(0xFFFFF7E0)).padding(12.dp)) {
        Text("وصلك رصيد من محفظة مش مضافة", fontWeight = FontWeight.Bold, fontSize = 12.sp)
        others.entries.sortedBy { it.key }.forEach { (w, v) ->
            Text("$w: " + "%,.2f ج.م".format(Locale.US, v.first) + "  (" + fmt.format(Date(v.second)) + ")", fontSize = 12.sp)
        }
        Text("ضيف رقم المحفظة دي من ➕ إضافة رقم في تاب الرسائل عشان تظهر مع أرصدتك.", fontSize = 10.sp, color = Color.Gray)
    }
    if (pick) AlertDialog(
        onDismissRequest = { pick = false },
        title = { Text("اختار المحفظة") },
        text = {
            Column {
                Text("اضغط على المحفظة، هيفتح الاتصال بالكود الصح. اضغط اتصال، ولما توصلك رسالة الرصيد هتتحفظ أوتوماتيك. أو اكتبه يدوي.", fontSize = 11.sp)
                Wallets.all.forEach { w ->
                    Column(Modifier.fillMaxWidth().clickable { pick = false; txt = ""; edit = w }.padding(vertical = 8.dp)) {
                        Text(w.name + (w.ussd?.let { "   $it" } ?: ""), fontWeight = FontWeight.SemiBold)
                        Text(w.hint, fontSize = 10.sp, color = Color.Gray)
                    }
                }
            }
        },
        confirmButton = {}, dismissButton = { TextButton(onClick = { pick = false }) { Text("إغلاق") } }
    )
    edit?.let { w ->
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(w.name) },
            text = {
                Column {
                    if (w.ussd != null) {
                        Button(onClick = { Wallets.dial(ctx, w.ussd) }, modifier = Modifier.fillMaxWidth()) { Text("اطلب الرصيد  ${w.ussd}") }
                        Text(w.hint, fontSize = 11.sp)
                        Spacer(Modifier.height(8.dp))
                    } else Text(w.hint, fontSize = 11.sp)
                    OutlinedTextField(txt, { txt = it }, label = { Text("أو اكتب الرصيد يدوي") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
            },
            confirmButton = {
                TextButton(enabled = txt.toDoubleOrNull() != null, onClick = {
                    val a = txt.toDouble(); val now = System.currentTimeMillis(); edit = null
                    Wallets.set(ctx, w.name, a, now); tick++
                    if (!local) scope.launch { withContext(Dispatchers.IO) { runCatching { Api.pushBalance(ctx, w.name, a, now, true) } } }
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { edit = null }) { Text("إغلاق") } }
        )
    }
}
