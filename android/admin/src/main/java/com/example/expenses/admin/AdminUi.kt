package com.example.expenses.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val BG = Color(0xFF0E1726)
private val CARD = Color(0xFF1A2740)
private val MINT = Color(0xFF3DDC97)
private val RED = Color(0xFFFF6B6B)
private val MUTED = Color(0xFFB7C3D9)

@Composable
private fun Stat(title: String, value: String, color: Color, m: Modifier) {
    Column(m.clip(RoundedCornerShape(18.dp)).background(CARD).padding(14.dp)) {
        Text(title, color = MUTED, fontSize = 11.sp)
        Text(value, color = color, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun Avatar(s: String) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF16C08A), Color(0xFF2B7BFF)))), contentAlignment = Alignment.Center) {
        Text(s.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BarChart(title: String, data: List<Pair<String, Int>>, color: Color) {
    val mx = (data.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
    Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CARD).padding(14.dp)) {
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth().height(110.dp).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
            data.forEach { (_, n) ->
                Box(Modifier.weight(1f).fillMaxHeight((n.toFloat() / mx).coerceAtLeast(0.03f)).clip(RoundedCornerShape(4.dp)).background(Brush.verticalGradient(listOf(color, color.copy(alpha = .35f)))))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(data.firstOrNull()?.first ?: "", color = MUTED, fontSize = 9.sp); Text("الأعلى $mx", color = MUTED, fontSize = 9.sp); Text(data.lastOrNull()?.first ?: "", color = MUTED, fontSize = 9.sp)
        }
    }
}

@Composable
fun AdminHome(onLogout: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val users = remember { mutableStateListOf<U>() }
    var tab by remember { mutableStateOf(0) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    var tagMap by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    var tagSel by remember { mutableStateOf("") }
    var upd by remember { mutableStateOf<Api.Upd?>(null) }
    var detail by remember { mutableStateOf<Detail?>(null) }
    var plans by remember { mutableStateOf(Api.Plans(false, emptyList())) }
    var nTitle by remember { mutableStateOf("") }
    var nBody by remember { mutableStateOf("") }
    var nTarget by remember { mutableStateOf<U?>(null) }
    var showNotify by remember { mutableStateOf(false) }
    var pDays by remember { mutableStateOf("") }
    var pPrice by remember { mutableStateOf("") }
    var pTitle by remember { mutableStateOf("") }
    var pFeats by remember { mutableStateOf(setOf<String>()) }
    var stats by remember { mutableStateOf<Api.Stats?>(null) }

    fun reload() {
        scope.launch {
            busy = true
            val r = withContext(Dispatchers.IO) { runCatching { Api.users(ctx) } }
            r.onSuccess { l -> users.clear(); users.addAll(l) }.onFailure { msg = it.message ?: "خطأ" }
            withContext(Dispatchers.IO) { runCatching { Api.userTags(ctx) } }.onSuccess { tagMap = it }
            withContext(Dispatchers.IO) { runCatching { Api.plans(ctx) } }.onSuccess { plans = it }
            withContext(Dispatchers.IO) { runCatching { Api.stats(ctx) } }.onSuccess { stats = it }
            busy = false
        }
    }
    LaunchedEffect(Unit) {
        reload()
        upd = withContext(Dispatchers.IO) { runCatching { Api.checkUpdate(ctx, BuildConfig.VERSION_CODE) }.getOrNull() }
    }
    fun openDetail(u: U) = scope.launch {
        withContext(Dispatchers.IO) { runCatching { Api.detail(ctx, u.id) } }.onSuccess { detail = it }.onFailure { msg = it.message ?: "خطأ" }
    }

    Scaffold(
        containerColor = BG,
        bottomBar = {
            NavigationBar(containerColor = CARD) {
                listOf("المستخدمين" to "👥", "الاشتراكات" to "💳", "الإشعارات" to "🔔", "الإحصائيات" to "📊", "الدعم" to "💬").forEachIndexed { i, (t, e) ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Text(e, fontSize = 20.sp) }, label = { Text(t, fontSize = 10.sp) })
                }
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF0B7A55), Color(0xFF1B5FD1)))).padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("B Cash Admin", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Text("لوحة التحكم الكاملة", color = Color.White.copy(alpha = .85f), fontSize = 12.sp)
                }
                TextButton(onClick = { reload() }) { Text(if (busy) "..." else "تحديث", color = Color.White) }
                TextButton(onClick = onLogout) { Text("خروج", color = Color.White) }
            }
            upd?.let { u ->
                Row(Modifier.padding(12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF123B2C)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("نسخة جديدة ${u.name}", color = MINT, fontWeight = FontWeight.Bold); if (u.notes.isNotBlank()) Text(u.notes, color = MUTED, fontSize = 11.sp) }
                    Button(onClick = {
                        msg = "بينزّل التحديث"
                        Updater.download(ctx, u.url, u.name) { runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u.url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                    }) { Text("تحديث") }
                }
            }
            if (msg.isNotEmpty()) Text(msg, color = RED, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))

            when (tab) {
                0 -> Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { Text("المستخدمين (${users.size})", color = Color.White, fontWeight = FontWeight.Bold); Spacer(Modifier.width(8.dp)); AInfo("المستخدمين", "كل الحسابات المسجلة. الأرقام جنب كل مستخدم (دخل/صرف/عمليات) من بياناته المرفوعة. المفتاح بيوقف الحساب أو يفعّله. اضغط على المستخدم لفتح تفاصيله.") ; Spacer(Modifier.weight(1f)); TextButton(onClick = { scope.launch { val r = withContext(Dispatchers.IO) { runCatching { shareUsersCsv(ctx, Api.exportUsersCsv(ctx)) } }; r.onFailure { msg = it.message ?: "خطأ" } } }) { Text("⬇ CSV") } }
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(q, { q = it }, placeholder = { Text("ابحث بالإيميل") }, singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
                    TagFilterRow(allTags(tagMap), tagSel) { tagSel = it }
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                        items(users.filter { matchesUser(it.email, tagMap[it.id] ?: emptyList(), q, tagSel) }, key = { it.id }) { u ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(18.dp)).background(CARD).clickable { openDetail(u) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Avatar(u.email); Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(u.email, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text("دخل ${"%,.0f".format(u.income)} · صرف ${"%,.0f".format(u.expense)} · ${u.count} عملية", color = MUTED, fontSize = 11.sp)
                                    (tagMap[u.id] ?: emptyList()).let { tg -> if (tg.isNotEmpty()) Text(tg.joinToString("  ") { tagLabel(it) }, color = MINT, fontSize = 10.sp) }
                                }
                                Switch(checked = !u.blocked, onCheckedChange = { on ->
                                    scope.launch {
                                        val r = withContext(Dispatchers.IO) { runCatching { Api.setBlocked(ctx, u.id, !on) } }
                                        if (r.isSuccess) { val i = users.indexOfFirst { it.id == u.id }; if (i >= 0) users[i] = users[i].copy(blocked = !on) } else msg = r.exceptionOrNull()?.message ?: "خطأ"
                                    }
                                })
                            }
                        }
                    }
                }
                1 -> LazyColumn(Modifier.fillMaxSize().padding(14.dp)) {
                    item { FeaturesCard(); Spacer(Modifier.height(10.dp)) }
                    item {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CARD).padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) { Text("تفعيل الاشتراكات", color = Color.White, fontWeight = FontWeight.Bold); Spacer(Modifier.width(8.dp)); AInfo("تفعيل الاشتراكات", "لو شغّلته، الإحصائيات والدعم في تطبيق المستخدم تبقى للمشتركين بس. لو قفلته التطبيق مجاني للكل. تحصيل الدفع الفعلي مش متوصل.") }
                                    Text(if (plans.enabled) "مفعّلة: الإحصائيات والاشتراكات في تطبيق المستخدم لازم اشتراك" else "مقفولة: التطبيق مجاني بالكامل", color = MUTED, fontSize = 11.sp)
                                }
                                Switch(checked = plans.enabled, onCheckedChange = { on ->
                                    scope.launch { withContext(Dispatchers.IO) { runCatching { Api.setSubsEnabled(ctx, on); Api.plans(ctx) } }.onSuccess { plans = it }.onFailure { msg = it.message ?: "خطأ" } }
                                })
                            }
                            Text("ملاحظة: تحصيل الدفع الفعلي مش متوصل. تحدد الأسعار والمدد، والدفع بيتم خارج التطبيق وبعدها تفعّل الاشتراك للمستخدم من تفاصيله.", color = MUTED, fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CARD).padding(14.dp)) {
                            Text("إضافة باقة", color = Color.White, fontWeight = FontWeight.Bold)
                            OutlinedTextField(pTitle, { pTitle = it }, label = { Text("اسم الباقة (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(pDays, { pDays = it.filter(Char::isDigit) }, label = { Text("المدة بالأيام") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                                OutlinedTextField(pPrice, { pPrice = it }, label = { Text("السعر (ج.م)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                            }
                            Text("المميزات اللي الباقة دي بتفتحها (فاضي = كل المميزات):", color = MUTED, fontSize = 11.sp)
                            Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("stats" to "الإحصائيات", "subs" to "الاشتراكات", "support" to "الدعم", "export" to "التصدير").forEach { (k, n) ->
                                    FilterChip(selected = k in pFeats, onClick = { pFeats = if (k in pFeats) pFeats - k else pFeats + k }, label = { Text(n, fontSize = 11.sp) })
                                }
                            }
                            Button(enabled = pDays.toIntOrNull() != null && pPrice.toDoubleOrNull() != null, modifier = Modifier.fillMaxWidth(), onClick = {
                                scope.launch { withContext(Dispatchers.IO) { runCatching { Api.addPlan(ctx, pDays.toInt(), pPrice.toDouble(), pTitle.trim(), pFeats.toList()); Api.plans(ctx) } }.onSuccess { plans = it; pDays = ""; pPrice = ""; pTitle = "" }.onFailure { msg = it.message ?: "خطأ" } }
                            }) { Text("إضافة") }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("الباقات الحالية (${plans.plans.size})", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    items(plans.plans, key = { it.id }) { p ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(CARD).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text((p.title.ifBlank { "اشتراك" }) + " · ${p.days} يوم", color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text("%,.2f ج.م".format(p.price) + " · " + (if (p.features.isEmpty() || p.features.contains("all")) "كل المميزات" else p.features.joinToString("، ") { mapOf("stats" to "إحصائيات", "subs" to "اشتراكات", "support" to "دعم", "export" to "تصدير")[it] ?: it }), color = MINT)
                            }
                            TextButton(onClick = { scope.launch { withContext(Dispatchers.IO) { runCatching { Api.deletePlan(ctx, p.id); Api.plans(ctx) } }.onSuccess { plans = it } } }) { Text("حذف", color = RED) }
                        }
                    }
                }
                2 -> Column(Modifier.fillMaxSize().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("إرسال إشعار لكل المستخدمين", color = Color.White, fontWeight = FontWeight.Bold); Spacer(Modifier.width(8.dp)); AInfo("إشعار للجميع", "بيوصل لكل المستخدمين المسجلين اللي مش موقوفين. اكتب عنوان واضح ونص قصير.") }
                    OutlinedTextField(nTitle, { nTitle = it }, label = { Text("العنوان") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(nBody, { nBody = it }, label = { Text("النص") }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Button(enabled = nTitle.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { runCatching { Api.adminNotify(ctx, nTitle.trim(), nBody.trim(), null) } }
                            msg = if (r.isSuccess) "تم إرسال الإشعار" else (r.exceptionOrNull()?.message ?: "خطأ")
                            if (r.isSuccess) { nTitle = ""; nBody = "" }
                        }
                    }) { Text("إرسال للجميع") }
                    Text("لإشعار مستخدم واحد: افتح تفاصيله من تبويب المستخدمين.", color = MUTED, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
                }
                4 -> SupportTab()
                else -> Column(Modifier.fillMaxSize().padding(14.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    ACustomize(listOf("الأمان", "النسخ والتحديثات", "أرقام النظام", "رسوم بيانية"))
                    val st = stats
                    val aSecs: Map<String, @Composable () -> Unit> = mapOf(
                        "الأمان" to ahs {
                    ASection("الأمان", "تفعيل التحقق بخطوتين للأدمن (اختياري). الحماية دي بتخص حسابك أنت بس.", startOpen = false) { AdminSecurityCard() }
                        },
                        "النسخ والتحديثات" to ahs {
                    ASection("النسخ والتحديثات", "رفع نسخة جديدة من التطبيق وإدارة الإصدارات اللي بتظهر للمستخدمين كتحديث.", startOpen = false) { ApkUploadCard(); VersionsCard() }
                        },
                        "أرقام النظام" to ahs {
                    ASection("أرقام النظام", "الأرقام دي من السيرفر مباشرة: عدد المستخدمين، الدخل والصرف مجموع بيانات المستخدمين المسجلة، والعمليات. الاشتراكات اللي بتخلص بتتحسب خلال 7 أيام.") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Stat("المستخدمين", (st?.total ?: users.size).toString(), Color.White, Modifier.weight(1f))
                        Stat("جدد (7 أيام)", (st?.new7 ?: 0).toString(), MINT, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Stat("مشتركين", (st?.subs ?: 0).toString(), Color(0xFFFFC857), Modifier.weight(1f))
                        Stat("الموقوفين", (st?.blocked ?: users.count { it.blocked }).toString(), RED, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Stat("إجمالي الدخل", "%,.0f".format(users.sumOf { it.income }), MINT, Modifier.weight(1f))
                        Stat("إجمالي الصرف", "%,.0f".format(users.sumOf { it.expense }), RED, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Stat("العمليات", users.sumOf { it.count }.toString(), Color(0xFF6EA8FF), Modifier.weight(1f))
                        Stat("الأرقام المسجلة", (st?.devices ?: 0).toString(), Color.White, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Stat("اشتراكات بتخلص (7 أيام)", (st?.expiring7 ?: 0).toString(), Color(0xFFFFC857), Modifier.weight(1f))
                        Stat("اشتراكات منتهية", (st?.expired ?: 0).toString(), RED, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Stat("جدد (30 يوم)", (st?.new30 ?: 0).toString(), MINT, Modifier.weight(1f))
                        Stat("عمليات النهارده", (st?.txToday ?: 0).toString(), Color(0xFF6EA8FF), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Stat("نشطين النهارده", (st?.active1 ?: 0).toString(), MINT, Modifier.weight(1f))
                        Stat("نشطين (7 أيام)", (st?.active7 ?: 0).toString(), MINT, Modifier.weight(1f))
                        Stat("نشطين (30 يوم)", (st?.active30 ?: 0).toString(), MINT, Modifier.weight(1f))
                    }
                    Text("النشط = مستخدم رفع عمليات للسيرفر في الفترة دي. مش بيعد اللي فاتح التطبيق بس.", color = MUTED, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                        },
                        "رسوم بيانية" to ahs {
                    ASection("رسوم بيانية", "عدد المستخدمين الجدد والعمليات في آخر 14 يوم، كل عمود يوم.") {
                    if (st != null) {
                        BarChart("مستخدمين جدد (14 يوم)", st.usersByDay, MINT)
                        BarChart("عمليات يوميا (14 يوم)", st.txByDay, Color(0xFF6EA8FF))
                    }
                    }
                        },
                    )
                    Layout2.ordered(listOf("الأمان", "النسخ والتحديثات", "أرقام النظام", "رسوم بيانية")).forEach { aSecs[it]?.invoke() }
                }
            }
        }
    }

    detail?.let { d ->
        var subs by remember(d) { mutableStateOf(d.u.subs) }
        var old by remember(d) { mutableStateOf(d.u.old) }
        var grant by remember(d) { mutableStateOf("") }
        var until by remember(d) { mutableStateOf(d.subUntil) }
        AlertDialog(
            onDismissRequest = { detail = null; reload() },
            containerColor = CARD, titleContentColor = Color.White, textContentColor = Color.White,
            title = { Text(d.u.email, fontSize = 15.sp) },
            text = {
                LazyColumn {
                    item {
                        Text("دخل ${"%,.2f".format(d.u.income)} | صرف ${"%,.2f".format(d.u.expense)} | عمليات ${d.u.count}", fontSize = 12.sp)
                        Text("اتسجل: ${d.created.take(10)}", fontSize = 12.sp, color = MUTED)
                        Text(d.profile, fontSize = 12.sp, color = MUTED)
                        Text("الاشتراك: " + (if (until.isBlank()) "مفيش" else "لحد " + until.take(10)), fontSize = 12.sp, color = MINT)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(grant, { grant = it.filter(Char::isDigit) }, label = { Text("أيام") }, singleLine = true, modifier = Modifier.width(90.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                            TextButton(enabled = grant.toIntOrNull() != null, onClick = { scope.launch { withContext(Dispatchers.IO) { runCatching { Api.grantSub(ctx, d.u.id, grant.toInt()) } }.onSuccess { until = it; grant = "" }.onFailure { msg = it.message ?: "خطأ" } } }) { Text("تفعيل/تمديد") }
                            TextButton(onClick = { scope.launch { withContext(Dispatchers.IO) { runCatching { Api.grantSub(ctx, d.u.id, 0) } }.onSuccess { until = "" } } }) { Text("إلغاء", color = RED) }
                        }
                        if (plans.plans.isNotEmpty()) Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            plans.plans.forEach { pl -> AssistChip(onClick = { scope.launch { withContext(Dispatchers.IO) { runCatching { Api.grantPlan(ctx, d.u.id, pl.id) } }.onSuccess { until = it }.onFailure { msg = it.message ?: "خطأ" } } }, label = { Text("منح: " + pl.title.ifBlank { "${pl.days} يوم" }, fontSize = 11.sp) }) }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(checked = subs, onCheckedChange = { v -> subs = v; scope.launch { withContext(Dispatchers.IO) { runCatching { Api.setFlags(ctx, d.u.id, v, null) } } } })
                            Spacer(Modifier.width(8.dp)); Text("قسم الاشتراكات (اشتراكات المستخدم)", fontSize = 12.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(checked = old, onCheckedChange = { v -> old = v; scope.launch { withContext(Dispatchers.IO) { runCatching { Api.setFlags(ctx, d.u.id, null, v) } } } })
                            Spacer(Modifier.width(8.dp)); Text("السماح برسائل ما قبل التثبيت", fontSize = 12.sp)
                        }
                        TextButton(onClick = { nTarget = users.firstOrNull { it.id == d.u.id } ?: d.u; detail = null; showNotify = true }) { Text("إرسال إشعار لهذا المستخدم") }
                        var confirmDel by remember(d) { mutableStateOf(0) }
                        Row {
                            TextButton(onClick = { confirmDel = 1 }) { Text("🗑 حذف المستخدم", color = RED, fontSize = 12.sp) }
                            TextButton(onClick = { confirmDel = 2 }) { Text("⛔ حذف وحظر", color = RED, fontSize = 12.sp) }
                        }
                        if (confirmDel > 0) AlertDialog(onDismissRequest = { confirmDel = 0 }, containerColor = CARD, titleContentColor = Color.White, textContentColor = Color.White,
                            title = { Text(if (confirmDel == 2) "حذف وحظر ${d.u.email}؟" else "حذف ${d.u.email}؟") },
                            text = { Text(if (confirmDel == 2) "هيتمسح الحساب وبياناته ويتمنع نفس الإيميل والرقم من التسجيل تاني." else "هيتمسح الحساب وكل بياناته. لازم تأكد.", fontSize = 12.sp) },
                            confirmButton = { TextButton(onClick = { val ban = confirmDel == 2; confirmDel = 0; scope.launch { val r = withContext(Dispatchers.IO) { runCatching { Api.deleteUser(ctx, d.u.id, ban) } }; msg = if (r.isSuccess) "تم الحذف" else (r.exceptionOrNull()?.message ?: "خطأ"); detail = null; reload() } }) { Text("تأكيد", color = RED) } },
                            dismissButton = { TextButton(onClick = { confirmDel = 0 }) { Text("إلغاء") } })
                        Text("الأرقام المضافة (${d.devices.size})", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                        if (d.devices.isEmpty()) Text("مفيش أرقام لسه", fontSize = 12.sp, color = MUTED)
                    }
                    item { UserNotesHost(d.u.id) }
                    item { if (d.recent.isNotEmpty()) Text("آخر العمليات (${d.recent.size})", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
                    items(d.recent) { r -> Text(r, fontSize = 11.sp, color = MUTED, modifier = Modifier.padding(vertical = 2.dp)) }
                    items(d.devices) { v ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF223454)).padding(10.dp)) {
                            Text("${v.label} · ${v.phone.ifBlank { "بدون رقم" }}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("${v.platform} | عمليات ${v.count} | دخل ${"%.0f".format(v.income)} | صرف ${"%.0f".format(v.expense)}", fontSize = 11.sp, color = MUTED)
                            if (v.balances.isNotBlank()) Text(v.balances, fontSize = 12.sp, color = MINT)
                            Text("آخر ظهور: ${v.lastSeen.take(16).replace('T', ' ')}", fontSize = 10.sp, color = MUTED)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { detail = null; reload() }) { Text("إغلاق") } }
        )
    }
    if (showNotify) AlertDialog(
        onDismissRequest = { showNotify = false },
        containerColor = CARD, titleContentColor = Color.White, textContentColor = Color.White,
        title = { Text("إشعار إلى ${nTarget?.email ?: "الكل"}", fontSize = 15.sp) },
        text = { Column {
            OutlinedTextField(nTitle, { nTitle = it }, label = { Text("العنوان") }, singleLine = true)
            OutlinedTextField(nBody, { nBody = it }, label = { Text("النص") })
        } },
        confirmButton = { TextButton(enabled = nTitle.isNotBlank(), onClick = {
            showNotify = false
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { Api.adminNotify(ctx, nTitle.trim(), nBody.trim(), nTarget?.id) } }
                msg = if (r.isSuccess) "تم إرسال الإشعار" else (r.exceptionOrNull()?.message ?: "خطأ")
                if (r.isSuccess) { nTitle = ""; nBody = "" }
            }
        }) { Text("إرسال") } },
        dismissButton = { TextButton(onClick = { showNotify = false }) { Text("إلغاء") } }
    )
}
