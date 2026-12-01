package com.example.expenses

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

private val G1 = Color(0xFF0B7A5A)
private val G2 = Color(0xFF12B886)
private val G3 = Color(0xFF38D9A9)
private val GOK = Color(0xFF0B9E6F)
private val RED = Color(0xFFE5484D)
private val BG: Color get() = Th.bg
private val INK: Color get() = Th.ink
private val MUTED: Color get() = Th.muted
private val AVCOLS = listOf(0xFF7C5CFC, 0xFFF59F00, 0xFFE5484D, 0xFF12B886, 0xFF339AF0, 0xFFD6336C).map { Color(it) }

private fun line(t: Tx) = if (t.party.isNotBlank()) (if (t.type == "IN") "استلمت من " else "أرسلت إلى ") + t.party else (if (t.type == "IN") "استلمت" else "أرسلت")
private fun who(t: Tx) = if (t.party.isNotBlank()) ContactNames.resolve(Alias.apply(t.party)) else t.sender.ifBlank { "عملية" }
private fun money(v: Double) = Th.digits("%,.2f".format(Locale.US, v))
private fun money0(v: Double) = Th.digits("%,.0f".format(Locale.US, v))
private fun avColor(s: String) = AVCOLS[(s.hashCode().let { if (it < 0) -it else it }) % AVCOLS.size]
private fun dayKey(ms: Long) = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))

data class Sub(val name: String, val amount: Double, val last: Long, val next: Long, val count: Int)

private val subRx = Regex("netflix|spotify|youtube|anghami|shahid|apple|icloud|google play|playstation|xbox|disney|osn|اشتراك|subscription|تجديد|renew|باقة|باقه", RegexOption.IGNORE_CASE)

fun detectSubs(all: List<Tx>): List<Sub> {
    val out = all.filter { it.type == "OUT" }.groupBy { who(it).lowercase().trim() }
    val res = ArrayList<Sub>()
    out.forEach { (k, l) ->
        val sorted = l.sortedBy { it.date }
        val keyword = sorted.any { subRx.containsMatchIn(it.body) || subRx.containsMatchIn(it.sender) || subRx.containsMatchIn(it.party) }
        val monthly = sorted.size >= 2 && sorted.zipWithNext().any { (a, b) -> val d = (b.date - a.date) / 86_400_000.0; d in 26.0..35.0 && Math.abs(a.amount - b.amount) <= a.amount * 0.1 }
        if (keyword || monthly) {
            val last = sorted.last()
            res.add(Sub(who(last), last.amount, last.date, last.date + 30L * 86_400_000L, sorted.size))
        }
    }
    return res.sortedBy { it.next }
}

@Composable
private fun Avatar(name: String, size: Int = 42) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size / 3).dp)).background(avColor(name)), contentAlignment = Alignment.Center) {
        Text(name.trim().take(1).ifBlank { "؟" }, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = (size * 0.4).sp)
    }
}

private fun brandOf(n: String): Pair<Color, String> {
    val l = n.lowercase()
    return when {
        l.contains("vodafone") || l.contains("فودافون") || l.contains("vf") -> Th.c(0xFFE60000) to "V"
        l.contains("etisalat") || l.contains("اتصالات") || l.contains("e&") -> Color(0xFF00A651) to "e&"
        l.contains("orange") || l.contains("اورنج") -> Th.c(0xFFFF7900) to "O"
        l.contains("we") && l.length <= 8 -> Color(0xFF5C2D91) to "WE"
        l.contains("insta") || l.contains("انستا") -> Color(0xFF6B2FA0) to "IP"
        l.contains("misr") || l.contains("مصر") -> Color(0xFF8B1A2B) to "BM"
        l.contains("cib") -> Color(0xFF0A4DA2) to "CIB"
        l.contains("nbe") || l.contains("الأهلي") || l.contains("ahly") -> Color(0xFF006A4E) to "NBE"
        else -> avColor(n) to n.take(1).uppercase()
    }
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun WalletChip(name: String, on: Boolean, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    val ctx0 = LocalContext.current
    val (c0, t) = brandOf(name)
    val c = WPref.color(ctx0, name) ?: c0
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) GOK else Th.card)
            .border(1.dp, if (on) GOK else Th.c(0xFFDCE8E4), RoundedCornerShape(20.dp)).combinedClickable(onClick = onClick, onLongClick = onLong).padding(start = 6.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) { Text(t, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold) }
        Spacer(Modifier.width(6.dp))
        Text(name, color = if (on) Color.White else INK, fontSize = 12.sp)
    }
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun WalletChip0(text: String, onLong: () -> Unit, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(20.dp)).background(Th.c(0xFFFFF4DB)).tapOrHold(onLong, onClick).padding(horizontal = 14.dp, vertical = 7.dp)) { Text(text, color = INK, fontSize = 12.sp) }
}

@Composable
internal fun TabItem(icon: String, label: String, on: Boolean, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(14.dp)).tap(role = androidx.compose.ui.semantics.Role.Tab, selected = on, onClick = onClick).padding(horizontal = 8.dp, vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(icon, fontSize = 19.sp)
        Text(label, fontSize = 10.sp, color = if (on) GOK else Color(0xFF8AA19B), fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
internal fun Pill(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) GOK else Th.card)
            .border(1.dp, if (on) GOK else Th.c(0xFFDCE8E4), RoundedCornerShape(20.dp)).tap(selected = on, onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp)
    ) { Text(text, color = if (on) Color.White else INK, fontSize = 12.sp) }
}

@Composable
internal fun SoftBtn(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(bg).tap(onClick = onClick).padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
        Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

private fun exclIds(): Set<Long> = (if (Transfers.count.value) emptySet() else Transfers.current) + Transfers.reversed
private fun noInternal(l: List<Tx>): List<Tx> { val e = exclIds(); return if (e.isEmpty()) l else l.filter { it.id !in e } }

@Composable
private fun StatCard(title: String, value: String, color: Color, modifier: Modifier, info: String = "", onClick: (() -> Unit)? = null) {
    Column(modifier.shadow(6.dp, RoundedCornerShape(18.dp), ambientColor = GOK.copy(alpha = .2f)).clip(RoundedCornerShape(18.dp)).background(Th.card).tap(enabled = onClick != null) { onClick?.invoke() }.padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text(title, fontSize = 11.sp, color = MUTED, modifier = Modifier.weight(1f)); if (info.isNotBlank()) InfoDot(title.drop(2), info) }
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1)
    }
}

@Composable
private fun InternalNote(list: List<Tx>) {
    val ids = Transfers.current
    if (ids.isEmpty()) return
    val ctx = LocalContext.current
    val sum = list.filter { it.id in ids && it.type == "IN" }.sumOf { it.amount }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Th.c(0xFFEEF1FF)).padding(12.dp)) {
        Text("↔ ${ids.size / 2} تحويل بين محافظك (${money(sum)} ج.م)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF4C5FD5))
        Text(if (Transfers.count.value) "محسوب في الدخل والصرف." else "مستبعد من الدخل والصرف عشان ميتعدش مرتين (صرف من محفظة ودخل بنفس المبلغ في محفظة تانية خلال 10 دقايق).", fontSize = 11.sp, color = MUTED)
        TextButton(onClick = { Transfers.setCount(ctx, !Transfers.count.value) }) { Text(if (Transfers.count.value) "استبعدهم" else "احسبهم برضو", fontSize = 12.sp) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TxRow(t: Tx, selMode: Boolean, selected: Boolean, onTap: () -> Unit, onLong: () -> Unit) {
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val inc = t.type == "IN"
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(Th.card)
            .combinedClickable(onClick = onTap, onLongClick = onLong).padding(11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selMode) {
            Box(
                Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(if (selected) GOK else Th.card).border(2.dp, if (selected) GOK else Color(0xFFC5D2CE), RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center
            ) { if (selected) Text("✓", color = Color.White, fontSize = 13.sp) }
            Spacer(Modifier.width(10.dp))
        }
        Avatar(who(t))
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(who(t), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = INK, maxLines = 1)
            val mctx = LocalContext.current
            val mt = TxMeta.tags(mctx, t); val mn = TxMeta.note(mctx, t)
            if (mt.isNotEmpty() || mn.isNotBlank()) Text((if (mn.isNotBlank()) "📝 " else "") + mt.joinToString(" ") { "#$it" }, fontSize = 10.sp, color = GOK, maxLines = 1)
            Text((if (t.id in Transfers.current) "↔ تحويل داخلي · " else if (t.id in Transfers.reversed) "↩ استرجاع · " else if (t.id in Unusual.current) "⚠ غير معتاد · " else "") + line(t) + " · " + fmt.format(Date(t.date)) + if (t.phone.isNotBlank()) " · ${t.phone}" else "", fontSize = 11.sp, color = MUTED, maxLines = 1)
        }
        Text((if (inc) "+" else "-") + money(t.amount), fontWeight = FontWeight.ExtraBold, color = if (inc) GOK else RED, fontSize = 14.sp)
    }
}

@Composable
fun Home(onLogout: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { AppDb.get(ctx).dao() }
    val rawAll by dao.all().collectAsState(initial = emptyList())
    val realAll = remember(rawAll, DupReview.tick.value) { DupReview.visible(ctx, rawAll) }
    val localAll = if (Demo.on.value) remember { Demo.sample() } else realAll
    val local = Prefs.localMode(ctx)
    var tab by remember { mutableStateOf((ctx as? android.app.Activity)?.intent?.getStringExtra("tab")?.toIntOrNull()?.coerceIn(0, 4) ?: 0) }
    LaunchedEffect(Unit) { Tour.checkFirstRun(ctx); ContactNames.load(ctx) }
    TourDialog()
    var info by remember { mutableStateOf("") }
    var syncing by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var smsDenied by remember { mutableStateOf(false) }
    var filterPhone by remember { mutableStateOf("") }
    var devs by remember { mutableStateOf(listOf<Api.Dev>()) }
    var others by remember { mutableStateOf(listOf<Api.RTx>()) }
    var upd by remember { mutableStateOf<Api.Upd?>(null) }
    var phoneDlg by remember { mutableStateOf(false) }
    var phoneTxt by remember { mutableStateOf(Prefs.phone(ctx)) }
    var labelTxt by remember { mutableStateOf(Prefs.deviceLabel(ctx)) }
    var showOld by remember { mutableStateOf(Prefs.showOld(ctx)) }
    var subsOn by remember { mutableStateOf(Prefs.subsOn(ctx)) }
    var oldAllowed by remember { mutableStateOf(Prefs.oldAllowed(ctx)) }
    var notifOn by remember { mutableStateOf(Prefs.notifOn(ctx)) }
    var other by remember { mutableStateOf(Prefs.otherOn(ctx)) }
    var detail by remember { mutableStateOf<Tx?>(null) }
    var readScope by remember { mutableStateOf(false) }
    var selMode by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<Long>() }
    var bulkTag by remember { mutableStateOf(false) }
    var confirmAll by remember { mutableStateOf(false) }
    var typeFilter by remember { mutableStateOf("") }
    var period by remember { mutableStateOf("month") }

    val installTs = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).firstInstallTime }.getOrDefault(0L)
    }
    val ownPhone = Prefs.phone(ctx)

    val merged = remember(localAll, others, rawAll) { SourceMerge.merge(localAll, others, if (Demo.on.value) localAll else rawAll) }
    val addedW = Wallets.added(ctx)
    val inScope = merged.filter { t ->
        Scope.oldRowVisible(t.date, installTs, showOld, oldAllowed) &&
            (filterPhone.isBlank() || (t.phone.ifBlank { ownPhone }) == filterPhone)
    }
    val visible = inScope.filter { Wallets.detect(it.sender, it.body) in addedW }
    // حركات أقدم من تثبيت التطبيق ومخفية: بنقول للمستخدم إنها موجودة بدل ما الأرقام تبان ناقصة
    val hiddenOld = if (!showOld && oldAllowed) merged.count {
        it.date < installTs && Wallets.detect(it.sender, it.body) in addedW &&
            (filterPhone.isBlank() || (it.phone.ifBlank { ownPhone }) == filterPhone)
    } else 0
    val unassigned = inScope.filter { Wallets.detect(it.sender, it.body) !in addedW }
    val internalAll = remember(visible.size) { Transfers.internalIds(visible) }
    val reversedAll = remember(visible.size) { Transfers.reversalIds(visible) - internalAll }
    Transfers.current = internalAll
    Transfers.reversed = reversedAll
    Unusual.current = remember(visible.size) { Unusual.ids(visible, internalAll + reversedAll) }
    val internal = (if (Transfers.count.value) emptySet() else internalAll) + reversedAll
    val income = visible.filter { it.type == "IN" && it.id !in internal }.sumOf { it.amount }
    val expense = visible.filter { it.type == "OUT" && it.id !in internal }.sumOf { it.amount }
    val localIn = localAll.filter { it.type == "IN" }.sumOf { it.amount }
    val localOut = localAll.filter { it.type == "OUT" }.sumOf { it.amount }

    val refresh: () -> Unit = {
        if (!local) scope.launch {
            withContext(Dispatchers.IO) {
                runCatching { Api.checkUpdate(ctx,"user",BuildConfig.VERSION_CODE) }.onSuccess { upd=it }
                runCatching { devs = Api.devices(ctx) }
                runCatching {
                    val r = Api.remoteTx(ctx, null)
                    others = r.first.filter { it.phone.isNotBlank() && it.phone != ownPhone }
                }
                runCatching { Api.me(ctx) }
            }
            subsOn = Prefs.subsOn(ctx); oldAllowed = Prefs.oldAllowed(ctx)
        }
    }
    DisposableEffect(Unit) {
        val rc = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { refresh() } }
        val f = IntentFilter("com.bcash.REFRESH")
        if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(rc, f, Context.RECEIVER_NOT_EXPORTED) else ctx.registerReceiver(rc, f)
        onDispose { runCatching { ctx.unregisterReceiver(rc) } }
    }

    val sync: () -> Unit = sync@{
        if (Demo.on.value) { info = "الوضع التجريبي شغال، فمفيش مزامنة"; return@sync }
        if (local) { info = "التطبيق شغال بدون حساب، فمفيش مزامنة"; return@sync }
        scope.launch {
            syncing = true
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    Api.pushTotals(ctx, localIn, localOut, localAll.size)
                    val snap = DupReview.visible(ctx, AppDb.get(ctx).dao().snapshot())
                    Api.pushTransactions(ctx, snap)
                    SyncStatus.markSuccess(ctx, snap.maxOfOrNull { it.id } ?: 0L)
                }
            }
            syncing = false
            info = if (r.isSuccess) "تمت المزامنة مع السيرفر. " + SyncStatus.line(ctx, rawAll) else "المزامنة فشلت: " + (r.exceptionOrNull()?.message ?: "")
            refresh()
        }
    }

    val smsPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.all { it }) scope.launch {
            ImportRun.gapWalletsBefore = emptySet()
            val sk = java.util.concurrent.ConcurrentHashMap<String, Int>()
            ImportRun.run({ sk.toMap() }) { p -> Importer.importInbox(ctx.applicationContext, 2000, p, sk) }
            info = ImportRun.label(ImportRun.state.value)
            refresh()
            sync()
        } else {
            smsDenied = true; showHelp = true
            info = "إذن الرسائل محجوب من أندرويد، اتبع الخطوات"
        }
    }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        smsPerm.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS))
        if (!local) {
            withContext(Dispatchers.IO) {
                val blocked = runCatching { Api.me(ctx) }.getOrDefault(false)
                if (blocked) { Api.logout(ctx); info = "حسابك موقوف. كلم الدعم." }
            }
            subsOn = Prefs.subsOn(ctx); oldAllowed = Prefs.oldAllowed(ctx)
            FeedService.start(ctx)
            withContext(Dispatchers.IO) {
                runCatching { if (Prefs.deviceId(ctx) == null) Api.registerDevice(ctx, Prefs.deviceLabel(ctx), Prefs.phone(ctx)) }
                upd = runCatching { Api.checkUpdate(ctx, "user", BuildConfig.VERSION_CODE) }.getOrNull()
            }
            refresh()
        }
        sync()
    }

    var lastDel by remember { mutableStateOf<List<Tx>>(emptyList()) }
    LaunchedEffect(lastDel) { if (lastDel.isNotEmpty()) { kotlinx.coroutines.delay(9000); lastDel = emptyList() } }
    fun deleteTx(list: List<Tx>) {
        scope.launch {
            val mine = list.filter { it.id > 0 }
            lastDel = mine
            withContext(Dispatchers.IO) {
                dao.deleteIds(mine.map { it.id })
                if (!local) runCatching { Api.deleteRemote(ctx, mine.map { Api.cid(it) }, false) }
            }
            selected.clear(); selMode = false; detail = null
            info = "تم حذف ${mine.size} عملية"
            // صور الإيصالات بتتمسح بعد مهلة الاسترجاع (9 ثواني) لو العملية ماتسترجعتش
            scope.launch { kotlinx.coroutines.delay(10_000); withContext(Dispatchers.IO) { runCatching { Receipts.prune(ctx, dao.snapshot()) } } }
            if (!local) withContext(Dispatchers.IO) { runCatching { DupReview.visible(ctx, dao.snapshot()).let { v -> Api.pushTotals(ctx, v.filter { it.type == "IN" }.sumOf { it.amount }, v.filter { it.type == "OUT" }.sumOf { it.amount }, v.size) } } }
        }
    }

    Box(Modifier.fillMaxSize().background(BG)) {
        Column(Modifier.fillMaxSize()) {
            if (Demo.on.value) Row(Modifier.fillMaxWidth().background(Color(0xFF7A5A00)).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("وضع تجريبي: دي بيانات وهمية", Modifier.weight(1f), color = Color.White, fontSize = 13.sp)
                TextButton(onClick = { Demo.on.value = false }) { Text("خروج", color = Color.White) }
            }
            if (lastDel.isNotEmpty()) Row(Modifier.fillMaxWidth().background(Color(0xFF253555)).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("اتحذفت ${lastDel.size} عملية", Modifier.weight(1f), color = Color.White, fontSize = 13.sp)
                TextButton(onClick = { val back = lastDel; lastDel = emptyList(); scope.launch { withContext(Dispatchers.IO) { back.forEach { dao.insert(it.copy(id = 0)) }; if (!local) runCatching { Api.pushTransactions(ctx, back) } }; info = "اتسترجعت ${back.size} عملية" } }) { Text("تراجع", color = Color(0xFF7FE0BF), fontWeight = FontWeight.Bold) }
            }
            if (detail != null) DetailScreen(detail!!, income, expense, onBack = { detail = null }, onDelete = { deleteTx(listOf(it)) })
            if (readScope) ReadScopeScreen(onBack = { readScope = false })
            else when (tab) {
                0 -> HomeTab(visible, income, expense, devs, filterPhone, { filterPhone = it }, onOpen = { detail = it }, onAll = { typeFilter = ""; tab = 1 }, onType = { typeFilter = it; tab = 1 }, onLogout = onLogout, local = local, upd = upd, info = info, hiddenOld = hiddenOld, onRevealOld = { showOld = true; Prefs.setShowOld(ctx, true) }, onUpdate = { u ->
                    info = "بينزّل التحديث، وهيفتح التثبيت أول ما يخلص"
                    Updater.download(ctx, u.url, u.name) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                })
                1 -> MessagesTab(
                    visible.filter { typeFilter.isBlank() || it.type == typeFilter }, unassigned.filter { typeFilter.isBlank() || it.type == typeFilter }, typeFilter, { typeFilter = it },
                    showOld, oldAllowed, { showOld = it; Prefs.setShowOld(ctx, it) },
                    selMode, selected, { selMode = it; if (!it) selected.clear() },
                    onOpen = { detail = it }, onDeleteSel = { deleteTx(visible.filter { t -> t.id in selected }) }, onDeleteAll = { confirmAll = true }, onReadScope = { readScope = true }
                )
                2 -> if (Paywall.gated(ctx, "stats")) PaywallScreen() else StatsTab(noInternal(visible), period) { period = it }
                3 -> if (Paywall.gated(ctx, "subs")) PaywallScreen() else if (subsOn) SubsTab(visible) else DisabledSubs()
                else -> SettingsTab(
                    local, ownPhone, labelTxt, notifOn, { notifOn = it; Prefs.setNotif(ctx, it) }, other, { other = it; Prefs.setOther(ctx, it) },
                    showOld, oldAllowed, { showOld = it; Prefs.setShowOld(ctx, it) }, info, smsDenied,
                    mine = localAll,
                    onPhone = { phoneDlg = true },
                    onTest = {
                        Notify.push(ctx, "إشعار تجريبي من B Cash", "لو شايف الإشعار ده فالإشعارات شغالة")
                        info = if (Bubble.canShow(ctx)) "اتبعت إشعار تجريبي. لازم يظهر فوق الشاشة وكمان فقاعة عائمة."
                        else "اتبعت إشعار تجريبي. للفقاعة اسمح بالظهور فوق التطبيقات الأخرى."
                    },
                    onBubble = {
                        if (!Bubble.canShow(ctx)) {
                            runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            info = "فعّل \"الظهور فوق التطبيقات\" عشان الفقاعة العائمة تشتغل"
                        } else Bubble.show(ctx, "فقاعة B Cash شغالة ✓", true)
                    },
                    onImport = { smsPerm.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)) },
                    onSync = sync, syncing = syncing, onHelp = { showHelp = true }, onAppInfo = { openAppInfo(ctx) },
                    onLogout = { Api.logout(ctx); Prefs.setLocal(ctx, false); onLogout() }
                )
            }
        }
        // bottom bar
        if (detail == null) {
            val items = listOf("🏠" to "الرئيسية", "💬" to "الرسائل", "📊" to "إحصائيات", "🔄" to "اشتراكات", "⚙️" to "الإعدادات")
            Row(
                Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth().shadow(14.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(Th.card).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                items.forEachIndexed { i, (ic, tx) ->
                    if (i == 3 && !subsOn) return@forEachIndexed
                    TabItem(ic, tx, tab == i) { tab = i; selMode = false; selected.clear() }
                }
            }
        }
        if (selMode && detail == null && tab == 1) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 96.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(INK).padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                Text("تم تحديد ${selected.size}", color = Color.White)
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(GOK).clickable(enabled = selected.isNotEmpty()) { bulkTag = true }.padding(horizontal = 10.dp, vertical = 8.dp)) { Text("🏷", color = Color.White) }
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF4C5FD5)).clickable(enabled = selected.isNotEmpty()) { runCatching { Export.share(ctx, visible.filter { it.id in selected }) } }.padding(horizontal = 10.dp, vertical = 8.dp)) { Text("📤", color = Color.White) }
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(RED).clickable(enabled = selected.isNotEmpty()) { deleteTx(visible.filter { it.id in selected }) }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text("✖ حذف المحدد", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (bulkTag) { var nt by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { bulkTag = false }, title = { Text("إضافة وسم لـ ${selected.size} عملية") },
            text = { Column {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (TxMeta.presets + TxMeta.allTags(ctx)).distinct().forEach { p -> Pill("#$p", nt == p) { nt = p } }
                }
                OutlinedTextField(nt, { nt = it }, label = { Text("الوسم") }, singleLine = true)
            } },
            confirmButton = { TextButton(enabled = nt.isNotBlank(), onClick = {
                val tg = nt.trim().removePrefix("#")
                visible.filter { it.id in selected }.forEach { t -> TxMeta.set(ctx, t, TxMeta.note(ctx, t), (TxMeta.tags(ctx, t) + tg).distinct()) }
                bulkTag = false; info = "اتضاف الوسم #$tg"; selected.clear(); selMode = false
            }) { Text("إضافة") } },
            dismissButton = { TextButton(onClick = { bulkTag = false }) { Text("إلغاء") } }) }
    if (confirmAll) AlertDialog(
        onDismissRequest = { confirmAll = false },
        title = { Text("حذف كل الرسائل؟") },
        text = { Text("هيتم حذف كل العمليات المسجلة على الموبايل ده. مفيش رجوع.") },
        confirmButton = {
            TextButton(onClick = {
                confirmAll = false
                scope.launch {
                    withContext(Dispatchers.IO) {
                        dao.deleteAll()
                        runCatching { Receipts.clearAll(ctx) }
                        if (!local) runCatching { Api.deleteRemote(ctx, null, true); Api.pushTotals(ctx, 0.0, 0.0, 0) }
                    }
                    info = "تم حذف الكل"; selected.clear(); selMode = false
                }
            }) { Text("حذف الكل", color = RED) }
        },
        dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("إلغاء") } }
    )
    if (phoneDlg) NumbersDialog({ phoneDlg = false }) { refresh() }
    if (false) AlertDialog(
        onDismissRequest = { phoneDlg = false },
        title = { Text("رقم هذا الموبايل") },
        text = {
            Column {
                OutlinedTextField(labelTxt, { labelTxt = it }, label = { Text("اسم الجهاز") }, singleLine = true)
                OutlinedTextField(phoneTxt, { phoneTxt = it }, label = { Text("رقم الهاتف (مثال 01012345678)") }, singleLine = true)
                Text("ثبّت التطبيق على كل موبايل وسجّل بنفس الحساب، وكل أرقامك هتظهر هنا.", fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                phoneDlg = false
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { Api.registerDevice(ctx, labelTxt.trim(), phoneTxt.trim()) } }
                    info = if (r.isSuccess) "تم حفظ الرقم" else "فشل الحفظ: " + (r.exceptionOrNull()?.message ?: "")
                    refresh()
                }
            }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = { phoneDlg = false }) { Text("إلغاء") } }
    )
    if (showHelp) AlertDialog(
        onDismissRequest = { showHelp = false },
        title = { Text("تشغيل إذن الرسائل") },
        text = {
            Text(
                "أندرويد بيقفل إذن الرسائل للتطبيقات اللي بتتثبت من برا المتجر. عشان تفتحه:\n\n" +
                    "1) اضغط \"معلومات التطبيق\" تحت.\n" +
                    "2) من النقط التلاتة فوق على اليمين اختار \"السماح بالإعدادات المقيّدة\".\n" +
                    "3) ارجع للتطبيق واضغط \"استيراد الرسائل\" ووافق على الإذن.\n\n" +
                    "لو الخيار مش ظاهر: الإعدادات > التطبيقات > B Cash > النقط التلاتة > السماح بالإعدادات المقيّدة."
            )
        },
        confirmButton = { TextButton(onClick = { openAppInfo(ctx); showHelp = false }) { Text("معلومات التطبيق") } },
        dismissButton = { TextButton(onClick = { showHelp = false }) { Text("إغلاق") } }
    )
}

/** عمليات ما قبل التثبيت: مخفية افتراضيًا، وتظهر بس لو المستخدم فعّلها والأدمن سامح بيها. */
object Scope {
    fun oldRowVisible(date: Long, installTs: Long, showOld: Boolean, oldAllowed: Boolean): Boolean =
        date >= installTs || (showOld && oldAllowed)
}

@Composable
private fun HeroHeader(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(Brush.linearGradient(listOf(G1, G2, G3))).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 62.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
        }
        content()
    }
}

/**
 * الرقم الكبير في الرئيسية: مجموع أرقام المحافظ اللي بتظهر في قسم "الأرصدة" بالظبط
 * (آخر رصيد رسمي + الحركات اللي بعده، من غير الصفوف اللي المستخدم استبعدها).
 * لو مفيش محفظة واحدة ليها رصيد مسجل، بيعرض صافي الحركة.
 */
@Composable
fun HomeHero(income: Double, expense: Double, onAll: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    val added = Wallets.added(ctx)
    val bal = remember(tick, added) { Wallets.load(ctx).filterKeys { it in added } }
    // نفس مصدر كارت الأرصدة بالظبط (كل الصفوف المحفوظة، من غير المستبعد)، عشان الرقمين ما يختلفوش أبدًا
    var txs by remember { mutableStateOf<List<Tx>>(emptyList()) }
    LaunchedEffect(tick, added) {
        txs = withContext(Dispatchers.IO) { runCatching { AppDb.get(ctx).dao().snapshot() }.getOrDefault(emptyList()) }
    }
    val total = remember(tick, bal, txs) { WalletStats.homeTotal(bal, txs, DupReview.excluded(ctx)) }
    DisposableEffect(Unit) {
        val rc = object : android.content.BroadcastReceiver() { override fun onReceive(c: android.content.Context, i: android.content.Intent) { tick++ } }
        val f = android.content.IntentFilter("com.bcash.REFRESH")
        if (android.os.Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(rc, f, android.content.Context.RECEIVER_NOT_EXPORTED) else ctx.registerReceiver(rc, f)
        onDispose { runCatching { ctx.unregisterReceiver(rc) } }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (bal.isNotEmpty()) "إجمالي أرصدة المحافظ" else "صافي الحركة (دخل - صرف)", color = Color.White.copy(alpha = .85f), fontSize = 12.sp)
        Spacer(Modifier.width(8.dp))
        InfoDot("الرقم الكبير", if (bal.isNotEmpty()) "مجموع أرقام المحافظ اللي تحت بالظبط: كل محفظة = آخر رصيد رسمي وصل من رسالة أو من تحديث الرصيد، وبعده كل حركة اتخصمت أو اتضافت. الحركات اللي استبعدتها مش بتتحسب، والمحفظة اللي مالهاش رصيد مسجل مش بتتحسب. اضغط على الرقم تفتح الرسائل." else "لسه مفيش رصيد محفظة مضافة، فبيعرض الدخل ناقص الصرف من العمليات المقروءة. أضف محفظة عشان يظهر إجمالي الأرصدة.")
    }
    Text(money(if (bal.isNotEmpty()) total else income - expense) + " ج.م", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, modifier = Modifier.clickable { onAll() })
}

/** سطر واحد بيقول إن فيه حركات أقدم من التثبيت مخفية، ومعاه زرار يعرضها. */
@Composable
fun OldRowsHint(count: Int, onReveal: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp).clip(RoundedCornerShape(14.dp)).background(Th.c(0xFFEFF6F2)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("فيه $count حركة أقدم من تثبيت التطبيق، مخفية", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = INK)
            Text("مش داخلة في الأرقام. اعرضها لو عايز تشوفها.", fontSize = 11.sp, color = MUTED)
        }
        Spacer(Modifier.width(8.dp))
        SoftBtn("اعرضها", GOK, Color.White, Modifier.width(88.dp)) { onReveal() }
    }
}

@Composable
fun HomeTab(
    list: List<Tx>, income: Double, expense: Double, devs: List<Api.Dev>, filter: String, setFilter: (String) -> Unit,
    onOpen: (Tx) -> Unit, onAll: () -> Unit, onType: (String) -> Unit, onLogout: () -> Unit, local: Boolean, upd: Api.Upd?, info: String, onUpdate: (Api.Upd) -> Unit,
    hiddenOld: Int = 0, onRevealOld: () -> Unit = {}
) {
    Column(Modifier.fillMaxSize()) {
        HeroHeader("B Cash") {
            Spacer(Modifier.height(14.dp))
            HomeHero(income, expense, onAll)
        }
        Row(Modifier.padding(horizontal = 16.dp).offset(y = (-46).dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("⬇ الدخل", "+" + money0(income), GOK, Modifier.weight(1f), "مجموع الفلوس الداخلة من الرسائل المقروءة. التحويلات بين محافظك مش داخلة. اضغط تفتح القائمة مفلترة بالنوع ده.") { onType("IN") }
            StatCard("⬆ الصرف", "-" + money0(expense), RED, Modifier.weight(1f), "مجموع الفلوس الخارجة من الرسائل المقروءة. التحويلات بين محافظك مش داخلة. اضغط تفتح القائمة مفلترة بالنوع ده.") { onType("OUT") }
            StatCard("▤ العمليات", list.size.toString(), INK, Modifier.weight(1f), "عدد العمليات اللي اتعرفت من رسايلك حسب الفلتر الحالي. اضغط تفتح القائمة كاملة.") { onAll() }
        }
        Column(Modifier.offset(y = (-46).dp).weight(1f)) {
            upd?.let { u ->
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.c(0xFFE3F6EF)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("في نسخة جديدة ${u.name}", color = G1, fontWeight = FontWeight.Bold); if (u.notes.isNotBlank()) Text(u.notes, fontSize = 11.sp, color = MUTED) }
                    SoftBtn(if (Updater.progress.value in 0..100) "${Updater.progress.value}%" else "تحديث", GOK, Color.White, Modifier.width(80.dp)) { if (Updater.progress.value !in 0..100) onUpdate(u) }
                }
                if (Updater.progress.value in 0..100) LinearProgressIndicator(progress = { Updater.progress.value / 100f }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth(), color = GOK)
            }
            if (devs.size > 0) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("كل الأرقام", filter.isBlank()) { setFilter("") }
                devs.filter { it.phone.isNotBlank() }.forEach { d -> Pill("${d.label} (${d.phone})", filter == d.phone) { setFilter(d.phone) } }
            }
            if (list.isEmpty()) Text("مفيش عمليات لسه. روح الإعدادات واضغط استيراد الرسائل.", Modifier.padding(24.dp), color = MUTED, fontSize = 12.sp, textAlign = TextAlign.Center)
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 100.dp)) {
                item { Column {
                    BillsBanner()
                    CustomizeButton(listOf("تنبيهات", "الأرصدة", "الميزانية", "أهداف ورؤى"), "home")
                    val homeSecs: Map<String, @Composable () -> Unit> = mapOf(
                        "تنبيهات" to hs { Section("تنبيهات", "هنا الحاجات اللي محتاجة نظرك: عمليات محتاجة مراجعة، فروق في الأرصدة، وملخص النهارده. بتظهر بس لما يكون فيه حاجة. القسم ده مقفول دايمًا، اضغط عليه يفتح.", startOpen = false, stateKey = "home_alerts") { InternalNote(list); ReviewCard(); DupReviewCard(); ReconcileCard(list); SmartTodayCard(list); BillsCalendarCard() } },
                        "الأرصدة" to hs { Section("الأرصدة", "الرصيد = آخر رصيد رسمي جاي في رسالة من كل محفظة ضفتها، وبيتحرك مع كل حركة بعد كده، ويرجع يتثبت على الرصيد الرسمي أول ما توصل رسالة فيها رصيد. المحافظ اللي ماضفتهاش مش بتتحسب.") { BalanceCard(local) } },
                        "الميزانية" to hs { Section("الميزانية", "الميزانية بتقارن اللي صرفته الشهر ده بالحد اللي حطيته. الأرقام من عمليات الصرف بس، والتحويلات بين محافظك مش بتتحسب.") { BudgetCard(noInternal(list)); WeeklyBudgetCard(noInternal(list)); CategoryBudgetCard(noInternal(list)) } },
                        "أهداف ورؤى" to hs { Section("أهداف ورؤى", "الأهداف هي مبالغ بتوفرها، والرؤى ملاحظات بتتحسب من عملياتك على جهازك بس.", startOpen = false) { GoalsCard(); InsightsCard(noInternal(list)) } },
                    )
                    Layout.ordered("home", listOf("تنبيهات", "الأرصدة", "الميزانية", "أهداف ورؤى")).forEach { homeSecs[it]?.invoke() }
                    if (hiddenOld > 0) OldRowsHint(hiddenOld, onRevealOld)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("آخر العمليات", fontWeight = FontWeight.Bold, color = INK, fontSize = 15.sp); Spacer(Modifier.width(8.dp))
                        InfoDot("آخر العمليات", "آخر ١٥ عملية اتقرت من الرسائل. اضغط على أي عملية تفتح تفاصيلها وتعدل تصنيفها.")
                        Spacer(Modifier.weight(1f)); Text("عرض الكل ›", color = GOK, fontSize = 11.sp, modifier = Modifier.clickable { onAll() })
                    }
                } }
                items(list.take(15), key = { it.id }) { t -> TxRow(t, false, false, { onOpen(t) }, { onOpen(t) }) }
            }
        }
    }
}

@Composable
private fun MessagesTab(
    list00: List<Tx>, unassigned: List<Tx>, typeFilter: String, setType: (String) -> Unit, showOld: Boolean, oldAllowed: Boolean, setShowOld: (Boolean) -> Unit,
    selMode: Boolean, selected: MutableList<Long>, setSel: (Boolean) -> Unit, onOpen: (Tx) -> Unit, onDeleteSel: () -> Unit, onDeleteAll: () -> Unit,
    onReadScope: () -> Unit = {}
) {
    val fmtDay = remember { SimpleDateFormat("EEEE d MMMM", Locale("ar")) }
    val today = dayKey(System.currentTimeMillis()); val yest = dayKey(System.currentTimeMillis() - 86_400_000L)
    var query by remember { mutableStateOf("") }
    val ctx = LocalContext.current
    var wFilter by remember { mutableStateOf("") }
    var nFilter by remember { mutableStateOf("") }
    var svcOnly by remember { mutableStateOf(false) }
    var tagF by remember { mutableStateOf("") }
    var saveDlg by remember { mutableStateOf(false) }
    var un by remember { mutableStateOf(false) }
    var manage by remember { mutableStateOf("") }
    var bankDlg by remember { mutableStateOf(false) }
    var editOld by remember { mutableStateOf("") }
    var editTxt by remember { mutableStateOf("") }
    var confirmDelW by remember { mutableStateOf(false) }
    val list0 = if (un) unassigned else list00
    val addedMsg = Wallets.added(ctx)
    val numRx = remember { Regex("محفظتك\\s*:?\\s*(\\d{10,12})") }
    fun wOf(t: Tx) = Wallets.detect(t.sender, t.body)
    fun nOf(t: Tx) = numRx.find(t.body.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString(""))?.groupValues?.get(1) ?: ""
    val wallets = (if (un) list0.map { wOf(it) }.distinct() else addedMsg.toList()).let { WPref.sorted(ctx, it.sorted()) }
    var addDlg by remember { mutableStateOf(false) }
    var addW by remember { mutableStateOf("") }
    var newNum by remember { mutableStateOf("") }
    var numTick by remember { mutableStateOf(0) }
    val numbers = (list0.filter { wFilter.isNotEmpty() && wOf(it) == wFilter }.map { nOf(it) }.filter { it.isNotEmpty() } + (if (wFilter.isNotEmpty()) remember(wFilter, numTick) { Wallets.numbers(ctx, wFilter) } else emptyList())).distinct()
    val base = list0.filter { (wFilter.isEmpty() || wOf(it) == wFilter) && (nFilter.isEmpty() || nOf(it) == nFilter) }
    val list1 = if (svcOnly && wFilter.isNotEmpty()) base.filter { Services.kind(it) != null } else base
    val list1t = if (tagF.isEmpty()) list1 else list1.filter { tagF in TxMeta.tags(ctx, it) }
    var shown by remember { mutableStateOf(Paging.PAGE) }
    // أي تغيير في البحث أو الفلتر بيرجّع العرض لأول صفحة، عشان الصفحات متتقلبش
    LaunchedEffect(query, typeFilter, wFilter, nFilter, svcOnly, tagF, un) { shown = Paging.PAGE }
    val list = if (query.isBlank()) list1t else list1t.filter { t -> val q = query.trim(); t.party.contains(q, true) || t.sender.contains(q, true) || t.body.contains(q, true) || Category.of(t).contains(q) || t.amount.toString().contains(q) || TxMeta.note(ctx, t).contains(q, true) || TxMeta.tags(ctx, t).any { it.contains(q.removePrefix("#"), true) } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = if (selMode) 170.dp else 100.dp)) {
        item(key = "hdr") { Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text("الرسائل", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = INK); Spacer(Modifier.width(8.dp)); InfoDot("شاشة الرسائل", "كل العمليات اللي اتعرفت من رسايل البنوك والمحافظ. البحث بيدور في الاسم والمبلغ والتصنيف والوسوم والملاحظات ونص الرسالة. الأزرار تفلتر بالنوع (دخل/صرف) أو بالمحفظة. اضغط على عملية تفتح تفاصيلها، وزر تحديد بيخليك تحذف أو تحط وسم لأكتر من عملية مرة واحدة.") }
            Pill(if (selMode) "إلغاء التحديد" else "تحديد ☑", selMode) { setSel(!selMode) }
        }
        OutlinedTextField(query, { query = it }, placeholder = { Text("🔎 ابحث بالاسم أو المبلغ أو النوع") }, singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth())
        val tgs = TxMeta.allTags(ctx); val sfs = TxMeta.filters(ctx)
        if (tgs.isNotEmpty() || sfs.isNotEmpty() || query.isNotBlank() || wFilter.isNotEmpty() || tagF.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (query.isNotBlank() || wFilter.isNotEmpty() || tagF.isNotEmpty()) Pill("💾 احفظ الفلتر", false) { saveDlg = true }
            sfs.forEach { f -> WalletChip0("⭐ " + f.name, onLong = { TxMeta.deleteFilter(ctx, f.name); android.widget.Toast.makeText(ctx, "اتمسح الفلتر", android.widget.Toast.LENGTH_SHORT).show() }) { query = f.q; wFilter = f.wallet; nFilter = ""; tagF = f.tag } }
            tgs.forEach { tg -> Pill("#$tg", tagF == tg) { tagF = if (tagF == tg) "" else tg } }
        }
        if (saveDlg) { var fn by remember { mutableStateOf("") }
            AlertDialog(onDismissRequest = { saveDlg = false }, title = { Text("حفظ الفلتر") },
                text = { Column { Text("بحث: " + query.ifBlank { "-" } + " · محفظة: " + wFilter.ifBlank { "الكل" } + " · وسم: " + tagF.ifBlank { "-" }, fontSize = 11.sp); OutlinedTextField(fn, { fn = it }, label = { Text("اسم الفلتر") }, singleLine = true) } },
                confirmButton = { TextButton(enabled = fn.isNotBlank(), onClick = { TxMeta.saveFilter(ctx, TxMeta.Filter(fn.trim(), query, wFilter, tagF)); saveDlg = false }) { Text("حفظ") } },
                dismissButton = { TextButton(onClick = { saveDlg = false }) { Text("إلغاء") } }) }
        if (oldAllowed) Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("إظهار رسائل ما قبل تثبيت التطبيق", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = INK)
                Text("شغّال: تظهر القديمة · مقفول: تختفي", fontSize = 11.sp, color = MUTED)
            }
            Switch(checked = showOld, onCheckedChange = setShowOld)
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftBtn("☑ تحديد رسائل", Th.c(0xFFEEF1FF), Color(0xFF4C5FD5), Modifier.weight(1f)) { setSel(!selMode) }
            SoftBtn("✖ حذف الكل", Th.c(0xFFFDEBEC), RED, Modifier.weight(1f)) { onDeleteAll() }
        }
        if (wallets.size > 0) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(if (un) "رجوع لمحافظي" else "كل المحافظ", wFilter.isEmpty() && !un) { un = false; wFilter = ""; nFilter = "" }
            wallets.forEach { w -> WalletChip(w, wFilter == w, onLong = { if (!un) manage = w }) { wFilter = w; nFilter = "" } }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("➕ إضافة رقم", false) { addW = wFilter; addDlg = true }
            Pill("🏦 إضافة بنك", false) { bankDlg = true }
            if (!un && wFilter.isNotEmpty() && wFilter in addedMsg) Pill("⚙ إدارة $wFilter", false) { manage = wFilter }
            if (!un && unassigned.isNotEmpty()) Pill("رسائل غير مضافة (${unassigned.size})", false) { un = true; wFilter = ""; nFilter = "" }
        }
        if (!un && addedMsg.isEmpty()) Text("أضف محفظتك أو رقمك الأول (➕ إضافة رقم) عشان تظهر عملياتها هنا. الرسائل من جهات ما ضفتهاش بتتحفظ في \"رسائل غير مضافة\" ومبتتحسبش في الإجمالي.", Modifier.padding(horizontal = 20.dp, vertical = 6.dp), fontSize = 12.sp, color = MUTED)
        if (un) Text("دي رسائل من جهات ما ضفتهاش، مش داخلة في الأرصدة ولا الإجماليات.", Modifier.padding(horizontal = 20.dp, vertical = 4.dp), fontSize = 11.sp, color = MUTED)
        if (manage.isNotEmpty()) {
            val mNums = remember(manage, numTick, Wallets.version.value) { Wallets.numbers(ctx, manage) }
            AlertDialog(onDismissRequest = { manage = ""; editOld = "" }, title = { Text("إدارة $manage") },
                text = { Column {
                    if (mNums.isEmpty()) Text("مفيش أرقام مسجلة.", fontSize = 12.sp)
                    mNums.forEach { n ->
                        if (editOld == n) Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(editTxt, { editTxt = it }, singleLine = true, modifier = Modifier.weight(1f))
                            TextButton(onClick = { Wallets.editNumber(ctx, manage, n, editTxt); editOld = ""; numTick++ }) { Text("حفظ") }
                        } else Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(n, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { editOld = n; editTxt = n }) { Text("تعديل", fontSize = 12.sp) }
                            TextButton(onClick = { val last = mNums.size == 1; Wallets.removeNumber(ctx, manage, n); numTick++; if (last) { wFilter = ""; manage = "" } }) { Text("حذف", fontSize = 12.sp, color = RED) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("لون المحفظة", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WPref.palette.forEach { pc -> Box(Modifier.size(28.dp).clip(CircleShape).background(Color(pc)).clickable { WPref.setColor(ctx, manage, pc) }) }
                        TextButton(onClick = { WPref.setColor(ctx, manage, null) }) { Text("افتراضي", fontSize = 11.sp) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("الترتيب", Modifier.weight(1f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { WPref.move(ctx, wallets, manage, -1) }) { Text("◀ قدّم") }
                        TextButton(onClick = { WPref.move(ctx, wallets, manage, 1) }) { Text("أخّر ▶") }
                    }
                    var opn by remember(manage) { mutableStateOf("") }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(opn, { opn = it }, label = { Text("رصيد افتتاحي") }, singleLine = true, modifier = Modifier.weight(1f))
                        TextButton(enabled = opn.toDoubleOrNull() != null, onClick = { val ok = Wallets.setOpening(ctx, manage, opn.toDouble()); opn = ""; android.widget.Toast.makeText(ctx, if (ok) "اتسجل. أي رسالة رصيد جديدة هتحل محله" else "فيه رصيد مسجل بالفعل", android.widget.Toast.LENGTH_SHORT).show(); numTick++ }) { Text("حفظ") }
                    }
                    SoftBtn("أرشفة المحفظة (إخفاء من غير مسح)", Th.c(0xFFEEF1FF), Color(0xFF4C5FD5), Modifier.fillMaxWidth()) { Wallets.archive(ctx, manage); manage = ""; wFilter = ""; nFilter = ""; numTick++ }
                    Spacer(Modifier.height(6.dp))
                    SoftBtn("حذف المحفظة كلها", Th.c(0xFFFDEBEC), RED, Modifier.fillMaxWidth()) { confirmDelW = true }
                    Text("حذف المحفظة بيشيلها من الشاشة، ورسايلها بتروح لـ \"رسائل غير مضافة\" (مبتتمسحش).", fontSize = 10.sp, color = MUTED, modifier = Modifier.padding(top = 4.dp))
                } },
                confirmButton = { TextButton(onClick = { manage = ""; editOld = "" }) { Text("تم") } })
        }
        if (confirmDelW) AlertDialog(onDismissRequest = { confirmDelW = false }, title = { Text("حذف $manage؟") }, text = { Text("هتتشال المحفظة وأرقامها من الشاشة. العمليات مش هتتمسح.") },
            confirmButton = { TextButton(onClick = { Wallets.removeWallet(ctx, manage); confirmDelW = false; manage = ""; wFilter = ""; nFilter = ""; numTick++ }) { Text("حذف", color = RED) } },
            dismissButton = { TextButton(onClick = { confirmDelW = false }) { Text("إلغاء") } })
        if (bankDlg) {
            val det = remember(list0.size, numTick) { Banks.senders(list0.map { it.sender }) }
            val addedNow = Wallets.added(ctx)
            fun addIt(name: String, id: String) {
                val lim = Paywall.numLimit(ctx)
                if (lim > 0 && Wallets.totalNumbers(ctx) >= lim) { bankDlg = false; android.widget.Toast.makeText(ctx, Paywall.limitMsg(ctx), android.widget.Toast.LENGTH_LONG).show(); return }
                Wallets.addSource(ctx, name, id); wFilter = name; nFilter = ""; numTick++; bankDlg = false
            }
            AlertDialog(onDismissRequest = { bankDlg = false }, title = { Text("إضافة بنك أو مصدر") },
                text = { Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("مرسلين ظهروا في رسايلك:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    if (det.isEmpty()) Text("مفيش مرسلين بأسماء لسه.", fontSize = 11.sp, color = MUTED)
                    det.take(25).forEach { (s, cnt) ->
                        val nm = Banks.detect(s) ?: s
                        Row(Modifier.fillMaxWidth().clickable(enabled = nm !in addedNow) { addIt(nm, s) }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(s + (if (nm != s) "  ←  $nm" else ""), Modifier.weight(1f), fontSize = 13.sp)
                            Text(if (nm in addedNow) "مضاف" else "$cnt رسالة", fontSize = 10.sp, color = MUTED)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val arch = Wallets.archived(ctx)
                    if (arch.isNotEmpty()) { Text("مؤرشفة (اضغط للاسترجاع):", fontWeight = FontWeight.Bold, fontSize = 12.sp); arch.forEach { a -> Text(a, Modifier.fillMaxWidth().clickable { Wallets.restore(ctx, a); numTick++; bankDlg = false }.padding(vertical = 7.dp), fontSize = 13.sp) }; Spacer(Modifier.height(10.dp)) }
                    Text("بنوك مصرية وفوري/BNPL:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Banks.all.forEach { b ->
                        Row(Modifier.fillMaxWidth().clickable(enabled = b.name !in addedNow) { addIt(b.name, b.ids.first().uppercase()) }.padding(vertical = 7.dp)) {
                            Text(b.name, Modifier.weight(1f), fontSize = 13.sp); if (b.name in addedNow) Text("مضاف", fontSize = 10.sp, color = MUTED)
                        }
                    }
                    Row(Modifier.fillMaxWidth().clickable(enabled = "كاش في الإيد" !in addedNow) { addIt("كاش في الإيد", "CASH") }.padding(vertical = 7.dp)) { Text("كاش في الإيد (يدوي)", Modifier.weight(1f), fontSize = 13.sp); if ("كاش في الإيد" in addedNow) Text("مضاف", fontSize = 10.sp, color = MUTED) }
                    Text("المعرفات المدمجة أفضل تقدير. لو رسايل بنكك مش بتظهر، اختار اسم المرسل الحقيقي من القائمة اللي فوق.", fontSize = 10.sp, color = MUTED)
                } },
                confirmButton = {}, dismissButton = { TextButton(onClick = { bankDlg = false }) { Text("إغلاق") } })
        }
        if (addDlg) AlertDialog(onDismissRequest = { addDlg = false }, title = { Text("إضافة رقم محفظة") },
            text = { Column {
                Text("اختار المزود:", fontSize = 12.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (Wallets.all.map { it.name }.filter { it != "أخرى" } + wallets).distinct().forEach { w -> WalletChip(w, addW == w) { addW = w } }
                }
                OutlinedTextField(newNum, { newNum = it }, label = { Text("رقم المحفظة") }, singleLine = true)
            } },
            confirmButton = { TextButton(enabled = addW.isNotEmpty() && newNum.filter { it.isDigit() }.length >= 8, onClick = { val lim = Paywall.numLimit(ctx); if (lim > 0 && Wallets.totalNumbers(ctx) >= lim) { addDlg = false; android.widget.Toast.makeText(ctx, Paywall.limitMsg(ctx), android.widget.Toast.LENGTH_LONG).show(); return@TextButton }; Wallets.addNumber(ctx, addW, newNum); wFilter = addW; nFilter = ""; newNum = ""; numTick++; addDlg = false }) { Text("حفظ") } },
            dismissButton = { TextButton(onClick = { addDlg = false }) { Text("إلغاء") } })
        if (numbers.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("كل الأرقام", nFilter.isEmpty()) { nFilter = "" }
            numbers.forEach { n -> Pill(n, nFilter == n) { nFilter = n } }
        }
        if (wFilter.isNotEmpty()) WalletPanel(wFilter, base, { svcOnly = !svcOnly }, svcOnly)
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("الكل", typeFilter == "") { setType("") }; Pill("دخل", typeFilter == "IN") { setType("IN") }; Pill("صرف", typeFilter == "OUT") { setType("OUT") }
        }
        SoftBtn("🔍 إيه اللي بيتقري من رسايلك", Th.c(0xFFEEF1FF), Color(0xFF4C5FD5), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) { onReadScope() }
        if (list.isEmpty()) Text("مفيش رسائل هنا.", Modifier.fillMaxWidth().padding(32.dp), color = MUTED, textAlign = TextAlign.Center)
        } }
            val paged = Paging.page(list, shown)
            val groups = paged.groupBy { dayKey(it.date) }
            groups.forEach { (k, items) ->
                item(key = "h$k") {
                    Text(if (k == today) "اليوم" else if (k == yest) "أمس" else fmtDay.format(Date(items.first().date)), Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp), fontWeight = FontWeight.Bold, color = INK, fontSize = 13.sp)
                }
                items(items, key = { it.id }) { t ->
                    TxRow(t, selMode, t.id in selected,
                        onTap = { if (selMode) { if (t.id in selected) selected.remove(t.id) else selected.add(t.id) } else onOpen(t) },
                        onLong = { if (!selMode) { setSel(true); selected.add(t.id) } })
                }
            }
            if (Paging.remaining(list, shown) > 0) item(key = "more") {
                SoftBtn("المزيد (${Paging.remaining(list, shown)} فاضل)", Th.c(0xFFEEF1FF), Color(0xFF4C5FD5), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    shown = Paging.next(shown, list.size)
                }
            }
    }
}

@Composable
private fun DetailScreen(t: Tx, income: Double, expense: Double, onBack: () -> Unit, onDelete: (Tx) -> Unit) {
    val fmt = remember { SimpleDateFormat("d MMMM yyyy · HH:mm", Locale("ar")) }
    val inc = t.type == "IN"
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                .background(Brush.linearGradient(if (inc) listOf(G1, G2, G3) else listOf(Color(0xFFB42318), RED, Th.c(0xFFFF8787)))).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 80.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = .22f)).clickable { onBack() }, contentAlignment = Alignment.Center) { Text("›", color = Color.White, fontSize = 22.sp) }
                Text("تفاصيل العملية", color = Color.White, fontWeight = FontWeight.Bold)
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = .22f)).clickable(enabled = t.id > 0) { confirm = true }, contentAlignment = Alignment.Center) { Text(if (t.id > 0) "✖" else "", color = Color.White) }
            }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(22.dp)).background(Th.card), contentAlignment = Alignment.Center) { Text(who(t).take(1), color = avColor(who(t)), fontWeight = FontWeight.ExtraBold, fontSize = 26.sp) }
            Text(line(t), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
            Text((if (inc) "+" else "-") + money(t.amount) + " ج.م", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp)
            Text(if (inc) "⬇ دخل · اتحسبت في الرصيد" else "⬆ صرف · اتخصمت من الرصيد", color = Color.White, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .25f)).padding(horizontal = 14.dp, vertical = 4.dp))
        }
        Column(Modifier.offset(y = (-56).dp).padding(horizontal = 16.dp).shadow(6.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(Th.card).padding(horizontal = 16.dp, vertical = 6.dp)) {
            val rows = listOf(
                (if (inc) "المرسل (من)" else "المستلم (إلى)") to who(t), "النوع" to if (inc) "دخل (استلام)" else "صرف (إرسال)", "التاريخ" to fmt.format(Date(t.date)),
                "الرقم" to t.phone.ifBlank { Prefs.phone(LocalContext.current).ifBlank { "غير محدد" } }, "المصدر" to ("SMS من " + t.sender.ifBlank { "غير معروف" }),
                "الرصيد الحالي" to (Parser.rawBalance(t.body) ?: Wallets.load(LocalContext.current)[Wallets.detect(t.sender, t.body)]?.first)?.let { money(it) + " ج.م" }.orEmpty().ifBlank { "غير متاح" }
            )
            rows.forEach { (a, b) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(a, color = MUTED, fontSize = 13.sp); Text(b, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = INK)
                }
                Divider(color = Th.c(0xFFEEF3F1))
            }
        }
        run {
            val sc = LocalContext.current
            TextButton(onClick = { val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, ShareTx.text(t, who(t))); sc.startActivity(Intent.createChooser(i, "مشاركة العملية").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }, modifier = Modifier.offset(y = (-52).dp).padding(horizontal = 16.dp)) { Text("📤 مشاركة العملية (المبلغ والطرف والتاريخ بس)") }
        }
        Column(Modifier.offset(y = (-48).dp).padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.card).padding(14.dp)) {
            val mc = LocalContext.current
            var note by remember(t.id) { mutableStateOf(TxMeta.note(mc, t)) }
            var tags by remember(t.id) { mutableStateOf(TxMeta.tags(mc, t)) }
            var newTag by remember(t.id) { mutableStateOf("") }
            Text("📝 ملاحظة ووسوم", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = INK)
            OutlinedTextField(note, { note = it }, placeholder = { Text("اكتب ملاحظة...") }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (TxMeta.presets + TxMeta.allTags(mc) + tags).distinct().forEach { p -> Pill("#$p", p in tags) { tags = if (p in tags) tags - p else tags + p } }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(newTag, { newTag = it }, placeholder = { Text("وسم جديد") }, singleLine = true, modifier = Modifier.weight(1f))
                TextButton(enabled = newTag.isNotBlank(), onClick = { tags = (tags + newTag.trim().removePrefix("#")).distinct(); newTag = "" }) { Text("➕") }
            }
            var rcpt by remember(t.id) { mutableStateOf(Receipts.bitmap(mc, t)) }
            val rpick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
                if (uri != null) {
                    val ok = Receipts.save(mc, t) { mc.contentResolver.openInputStream(uri) }
                    if (ok) rcpt = Receipts.bitmap(mc, t) else android.widget.Toast.makeText(mc, "الملف ده مش صورة صالحة", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            ReceiptSection(rcpt, { rpick.launch("image/*") }) { Receipts.remove(mc, t); rcpt = null }
            SoftBtn("💾 حفظ", GOK, Color.White, Modifier.fillMaxWidth().padding(top = 6.dp)) { TxMeta.set(mc, t, note, tags); android.widget.Toast.makeText(mc, "اتحفظ", android.widget.Toast.LENGTH_SHORT).show() }
        }
        Column(Modifier.offset(y = (-40).dp)) {
            Text("ليه اتحسبت كده؟", Modifier.padding(horizontal = 18.dp, vertical = 8.dp), fontWeight = FontWeight.Bold, color = INK)
            TxWhy(t)
            Text("نص الرسالة الأصلي", Modifier.padding(horizontal = 18.dp, vertical = 8.dp), fontWeight = FontWeight.Bold, color = INK)
            Text(t.body.ifBlank { "الرسالة دي جاية من رقم تاني، النص الأصلي موجود على موبايله." }, Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(14.dp), fontSize = 12.sp, color = Th.c(0xFF3D5A54), lineHeight = 22.sp)
            if (t.party.isNotBlank()) { val ac = LocalContext.current; var ad by remember { mutableStateOf(false) }; var an by remember { mutableStateOf(Alias.apply(t.party)) }
                SoftBtn("✏ إعادة تسمية/دمج الطرف", Th.c(0xFFEEF1FF), Color(0xFF4C5FD5), Modifier.padding(horizontal = 16.dp).fillMaxWidth()) { ad = true }
                if (ad) AlertDialog(onDismissRequest = { ad = false }, title = { Text("اسم الطرف") },
                    text = { Column { Text("كل العمليات باسم \"${t.party}\" هتظهر بالاسم ده. اكتب نفس الاسم لأكتر من طرف عشان تدمجهم.", fontSize = 11.sp); OutlinedTextField(an, { an = it }, singleLine = true) } },
                    confirmButton = { TextButton(onClick = { Alias.set(ac, t.party, an); ad = false }) { Text("حفظ") } },
                    dismissButton = { TextButton(onClick = { Alias.set(ac, t.party, ""); ad = false }) { Text("رجوع للاسم الأصلي") } }) }
            if (t.id > 0) SoftBtn("✖ حذف العملية", Th.c(0xFFFDEBEC), RED, Modifier.padding(16.dp).fillMaxWidth()) { confirm = true }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false }, title = { Text("حذف العملية؟") }, text = { Text("هتتشال من التطبيق والإحصائيات.") },
        confirmButton = { TextButton(onClick = { confirm = false; onDelete(t) }) { Text("حذف", color = RED) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("إلغاء") } }
    )
}

@Composable
private fun StatsTab(list: List<Tx>, period: String, setPeriod: (String) -> Unit) {
    val now = System.currentTimeMillis()
    val day = 86_400_000L
    val cust = period == "custom"
    val span = if (cust) maxOf(day, StatRange.to.value - StatRange.from.value) else when (period) { "day" -> day; "week" -> 7 * day; "year" -> 365 * day; else -> 30 * day }
    val from = if (cust) StatRange.from.value else now - span
    val l = list.filter { it.date >= from && (!cust || it.date <= StatRange.to.value + day - 1) }
    val sctx = LocalContext.current
    val inc = l.filter { it.type == "IN" }; val out = l.filter { it.type == "OUT" }
    val buckets = when (period) { "day" -> 8; "week" -> 7; "year" -> 12; else -> 10 }
    val bl = span / buckets
    val bi = DoubleArray(buckets); val bo = DoubleArray(buckets)
    l.forEach { t -> val i = ((t.date - from) / bl).toInt().coerceIn(0, buckets - 1); if (t.type == "IN") bi[i] += t.amount else bo[i] += t.amount }
    val mx = maxOf(bi.maxOrNull() ?: 0.0, bo.maxOrNull() ?: 0.0, 1.0)
    val days = maxOf(1.0, span / day.toDouble())
    val people = l.groupBy { who(it) }.map { (n, v) -> Triple(n, v.size, v.sumOf { if (it.type == "IN") it.amount else -it.amount }) }.sortedByDescending { it.second }.take(5)
    val byPhone = l.groupBy { it.phone.ifBlank { "هذا الموبايل" } }.mapValues { it.value.size }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 110.dp)) {
        Text("الإحصائيات", Modifier.padding(20.dp), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = INK)
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("يوم", period == "day") { setPeriod("day") }; Pill("أسبوع", period == "week") { setPeriod("week") }
            Pill("شهر", period == "month") { setPeriod("month") }; Pill("سنة", period == "year") { setPeriod("year") }
            Pill("مخصص", cust) { setPeriod("custom") }
        }
        if (cust) {
            val df = SimpleDateFormat("yyyy/MM/dd", Locale.US)
            fun pick(cur: Long, set: (Long) -> Unit) { val c = Calendar.getInstance().apply { timeInMillis = cur }; android.app.DatePickerDialog(sctx, { _, y, m, d -> set(Calendar.getInstance().apply { set(y, m, d, 0, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis) }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show() }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SoftBtn("من: " + df.format(Date(StatRange.from.value)), Th.c(0xFFEEF1FF), Color(0xFF4C5FD5), Modifier.weight(1f)) { pick(StatRange.from.value) { StatRange.from.value = it } }
                SoftBtn("إلى: " + df.format(Date(StatRange.to.value)), Th.c(0xFFEEF1FF), Color(0xFF4C5FD5), Modifier.weight(1f)) { pick(StatRange.to.value) { StatRange.to.value = it } }
            }
        }
        Column(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Th.card).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text("الدخل مقابل الصرف", fontWeight = FontWeight.Bold, color = INK); Spacer(Modifier.width(8.dp)); InfoDot("الدخل مقابل الصرف", "الفترة بتتقسم لأعمدة متساوية. العمود الأخضر مجموع الدخل والأحمر مجموع الصرف في الجزء ده. التحويلات بين محافظك مش بتتحسب.") }
            Row(Modifier.fillMaxWidth().height(130.dp).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                for (i in 0 until buckets) Row(Modifier.weight(1f).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
                    Box(Modifier.weight(1f).fillMaxHeight((bi[i] / mx).toFloat().coerceAtLeast(0.02f)).clip(RoundedCornerShape(5.dp)).background(Brush.verticalGradient(listOf(G3, GOK))))
                    Box(Modifier.weight(1f).fillMaxHeight((bo[i] / mx).toFloat().coerceAtLeast(0.02f)).clip(RoundedCornerShape(5.dp)).background(Brush.verticalGradient(listOf(Th.c(0xFFFF8787), RED))))
                }
            }
            if (l.isEmpty()) Text("مفيش بيانات في الفترة دي", color = MUTED, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        }
        CustomizeButton(listOf("ملخص الفترة", "تفاصيل أكتر", "التصنيفات", "مقارنات وتقارير", "أكتر الأشخاص تعامل"), "stats")
        val statSecs: Map<String, @Composable () -> Unit> = mapOf(
            "ملخص الفترة" to hs {
        Section("ملخص الفترة", "الأرقام دي لنفس الفترة اللي اخترتها فوق (يوم/أسبوع/شهر/سنة/مخصص).") {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("إجمالي الدخل", "+" + money0(inc.sumOf { it.amount }), GOK, Modifier.weight(1f), "مجموع كل عمليات الدخل في الفترة.")
            StatCard("إجمالي الصرف", "-" + money0(out.sumOf { it.amount }), RED, Modifier.weight(1f), "مجموع كل عمليات الصرف في الفترة.")
            StatCard("الصافي", money0(inc.sumOf { it.amount } - out.sumOf { it.amount }), INK, Modifier.weight(1f), "الدخل ناقص الصرف. لو بالسالب يبقى صرفت أكتر مما دخل.")
        }
        }
            },
            "تفاصيل أكتر" to hs {
        Section("تفاصيل أكتر", "متوسطات وأكبر العمليات في الفترة.", startOpen = false) {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("متوسط الصرف يوميا", money0(out.sumOf { it.amount } / days) + " ج", INK, Modifier.weight(1f), "إجمالي الصرف مقسوم على عدد أيام الفترة.")
            StatCard("أكبر دخل", "+" + money0(inc.maxOfOrNull { it.amount } ?: 0.0), GOK, Modifier.weight(1f))
            StatCard("أكبر صرف", "-" + money0(out.maxOfOrNull { it.amount } ?: 0.0), RED, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("عدد عمليات الدخل", inc.size.toString(), GOK, Modifier.weight(1f))
            StatCard("عدد عمليات الصرف", out.size.toString(), RED, Modifier.weight(1f))
            StatCard("متوسط العملية", money0(if (l.isEmpty()) 0.0 else l.sumOf { it.amount } / l.size), INK, Modifier.weight(1f), "مجموع مبالغ كل العمليات مقسوم على عددها.")
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("أيام من غير صرف", DayStats.noSpendDays(days.toInt(), out).toString(), GOK, Modifier.weight(1f), "عدد أيام الفترة اللي مفيهاش أي عملية صرف مسجلة. لو الفترة لسه شغالة بيتحسب اليوم كله.")
            StatCard("أطول فترة من غير صرف", DayStats.longestGap(out).toString() + " يوم", GOK, Modifier.weight(1f), "أكبر عدد أيام ورا بعض مفيهاش صرف، بين أول وآخر يوم فيه صرف في الفترة.")
            StatCard("أكتر يوم صرف", money0(DayStats.topDayTotal(out)) + " ج", RED, Modifier.weight(1f), "أعلى إجمالي صرف في يوم واحد داخل الفترة.")
            StatCard("أكتر يوم في الأسبوع", DayStats.topWeekday(out)?.let { DayStats.weekdayName(it.first) } ?: "-", INK, Modifier.weight(1f), "اليوم من أيام الأسبوع اللي إجمالي صرفك فيه الأعلى داخل الفترة. محتاج فترة أسبوعين أو أكتر عشان يبقى له معنى.")
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("نسبة الادخار", DayStats.savingsRate(inc.sumOf { it.amount }, out.sumOf { it.amount })?.let { "$it%" } ?: "-", INK, Modifier.weight(1f), "(الدخل ناقص الصرف) ÷ الدخل في الفترة. لو مفيش دخل مسجل بتظهر شرطة لأن مفيش أساس للحساب، ولو بالسالب يبقى صرفت أكتر من الدخل.")
            StatCard("متوسط يوم الصرف", money0(DayStats.avgPerSpendDay(out)) + " ج", INK, Modifier.weight(1f), "إجمالي الصرف مقسوم على عدد الأيام اللي فيها صرف بس (مش كل أيام الفترة).")
            StatCard("أكتر وقت صرف", DayStats.topPartOfDay(out) ?: "-", INK, Modifier.weight(1f), "الفترة من اليوم اللي إجمالي صرفك فيها الأعلى: الصبح 5-12، بعد الضهر 12-5، المسا 5-10، بالليل 10 م-5 ص. حسب وقت وصول رسالة العملية.")
        }
        }
            },
            "التصنيفات" to hs {
        Section("التصنيفات", "الصرف موزع على التصنيفات حسب نوع الجهة. اللي مش واضح تصنيفه بيروح مراجعة بدل التخمين.") { CategoryCard(l) }
        SoftBtn("📤 تصدير الفترة (CSV يفتح في Excel)", Th.c(0xFFEEF1FF), Color(0xFF4C5FD5), Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()) { runCatching { Export.share(sctx, l) } }
        SoftBtn("📄 تصدير الفترة PDF", Th.c(0xFFEEF1FF), Color(0xFF4C5FD5), Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()) { runCatching { PdfExport.share(sctx, l) } }
            },
            "مقارنات وتقارير" to hs {
        Section("مقارنات وتقارير", "مقارنة الشهر بالشهر اللي فات، قاعدة 50/30/20، وملخص السنة. كلها من عملياتك على جهازك.", startOpen = false) { StatsExtra(list, l); SubsCard(list); CardsCard(l) }
            },
            "أكتر الأشخاص تعامل" to hs {
        Section("أكتر الأشخاص تعامل", "أكتر 5 أسماء عدد عملياتهم في الفترة، والرقم هو الصافي (داخل ناقص خارج) معاهم.") {
        people.forEach { (n, c, net) ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(n); Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) { Text(n, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = INK, maxLines = 1); Text("$c عملية", fontSize = 11.sp, color = MUTED) }
                Text((if (net >= 0) "+" else "-") + money0(Math.abs(net)), fontWeight = FontWeight.ExtraBold, color = if (net >= 0) GOK else RED)
            }
        }
        }
            },
        )
        Layout.ordered("stats", listOf("ملخص الفترة", "تفاصيل أكتر", "التصنيفات", "مقارنات وتقارير", "أكتر الأشخاص تعامل")).forEach { statSecs[it]?.invoke() }
        if (byPhone.size > 1) {
            Column(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Th.card).padding(12.dp)) {
                Text("حسب الرقم", fontWeight = FontWeight.Bold, color = INK)
                byPhone.entries.sortedByDescending { it.value }.forEach { (p, n) ->
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text(p, fontSize = 12.sp, color = INK); Text("$n عملية · ${(100 * n / l.size.coerceAtLeast(1))}%", fontSize = 12.sp, color = MUTED) }
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Th.c(0xFFE3F6EF))) { Box(Modifier.fillMaxWidth(n.toFloat() / l.size.coerceAtLeast(1)).fillMaxHeight().background(GOK)) }
                }
            }
        }
    }
}

@Composable
private fun SubsTab(all: List<Tx>) {
    val subs = remember(all) { detectSubs(all) }
    val fmt = remember { SimpleDateFormat("d MMMM", Locale("ar")) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 110.dp)) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) { Text("الاشتراكات", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = INK); Spacer(Modifier.width(8.dp)); InfoDot("شاشة الاشتراكات", "بنقرأ رسايلك ونطلع الاشتراكات (زي Netflix) والدفعات اللي بتتكرر كل شهر، ونجمع مبالغها. موعد التجديد تقريبي من آخر دفعة، وده تخمين مش تأكيد.") }
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(0xFF4C5FD5), Color(0xFF7C5CFC)))).padding(16.dp)) {
            Text("إجمالي الاشتراكات الشهرية", color = Color.White.copy(alpha = .85f), fontSize = 11.sp)
            Text(money0(subs.sumOf { it.amount }) + " ج.م", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
            Text(subs.firstOrNull()?.let { "القادم: ${it.name} · ${fmt.format(Date(it.next))}" } ?: "لسه مفيش اشتراكات مكتشفة", color = Color.White.copy(alpha = .85f), fontSize = 11.sp)
        }
        Spacer(Modifier.height(10.dp))
        subs.forEach { s ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(s.name); Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) { Text(s.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = INK, maxLines = 1); Text("يتجدد تقريبا ${fmt.format(Date(s.next))} · ${s.count} مرة", fontSize = 11.sp, color = MUTED) }
                Text("-" + money0(s.amount), fontWeight = FontWeight.ExtraBold, color = RED)
            }
        }
        Text("بيتم اكتشاف الاشتراكات تلقائيا من الرسائل (كلمات زي اشتراك/Netflix أو دفعات شهرية متكررة). القسم ده بيتحكم فيه الأدمن.", Modifier.padding(16.dp), fontSize = 11.sp, color = MUTED, lineHeight = 18.sp)
    }
}

@Composable
private fun DisabledSubs() {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("🔒", fontSize = 40.sp); Text("قسم الاشتراكات متوقف من الأدمن", fontWeight = FontWeight.Bold, color = INK, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SettingRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = INK); if (sub.isNotBlank()) Text(sub, fontSize = 11.sp, color = MUTED) }
        val more = when (title) {
            "إشعار منبثق لكل عملية" -> "لما تيجي رسالة بنك أو محفظة، يظهر إشعار فيه المبلغ والنوع. لو قفلته العمليات لسه بتتسجل بس من غير إشعار."
            "نبّهني بالرسائل اللي مش مهمة" -> "التطبيق بيتعلم من اختياراتك أي رسائل مش مالية. لو شغلته هتتنبه بيها برضه."
            else -> "إعداد بيتطبق على جهازك أنت بس."
        }
        InfoDot(title, (if (sub.isNotBlank()) sub + "\n\n" else "") + more); Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingsTab(
    local: Boolean, phone: String, label: String, notifOn: Boolean, setNotif: (Boolean) -> Unit, other: Boolean, setOther: (Boolean) -> Unit,
    showOld: Boolean, oldAllowed: Boolean, setShowOld: (Boolean) -> Unit, info: String, smsDenied: Boolean,
    onPhone: () -> Unit, onTest: () -> Unit, onBubble: () -> Unit, onImport: () -> Unit, onSync: () -> Unit, syncing: Boolean,
    onHelp: () -> Unit, onAppInfo: () -> Unit, onLogout: () -> Unit, mine: List<Tx> = emptyList()
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 110.dp)) {
        Text("الإعدادات", Modifier.padding(20.dp), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = INK)
        if (info.isNotBlank()) Text(info, Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Th.c(0xFFE3F6EF)).padding(12.dp), fontSize = 12.sp, color = G1)
        if (!local) Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.card).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("رقم هذا الموبايل", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = INK); Text(phone.ifBlank { "لم يحدد" } + " · " + label, fontSize = 11.sp, color = MUTED) }
            SoftBtn("إدارة الأرقام", Th.c(0xFFE3F6EF), G1, Modifier.width(110.dp)) { onPhone() }
        }
        val setSecs: Map<String, @Composable () -> Unit> = mapOf(
            "المظهر" to hs {
        Section("المظهر", "الوضع الليلي وشكل الأرقام (عربي/إنجليزي). بيتطبق على التطبيق كله.") {
        ThemeCard()
        }
            },
            "الرسائل والإشعارات" to hs {
        Section("الرسائل والإشعارات", "تحكم في الإشعارات واستيراد رسائل البنوك والمحافظ ومزامنتها مع حسابك.") {
        ContactsToggle { on, set -> SettingRow("أسماء جهات الاتصال", "بدل الرقم يظهر اسم الشخص لو محفوظ عندك. القراءة على جهازك بس ومفيش حاجة بتترفع.", on, set) }
        SettingRow("الوضع التجريبي", "بيعرض بيانات وهمية للتجربة والتصوير. مبتتحفظش ومبتتبعتش للسيرفر وبياناتك الحقيقية زي ما هي. اقفله ترجع لبياناتك.", Demo.on.value) { Demo.on.value = it }
        SettingRow("إشعار منبثق لكل عملية", "إشعار عائم فوق الشاشة مع كل رسالة", notifOn, setNotif)
        SettingRow("نبّهني بالرسائل اللي مش مهمة", "الرسائل اللي مش بنكية بتتعلّم مش مهمة", other, setOther)
        if (oldAllowed) SettingRow("إظهار رسائل ما قبل التثبيت", "مقفول: تختفي الرسائل القديمة", showOld, setShowOld)
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftBtn("🔔 إرسال إشعار تجريبي", Th.c(0xFFE3F6EF), G1, Modifier.weight(1f)) { onTest() }
            SoftBtn("🫧 الفقاعة العائمة", Th.c(0xFFEEF1FF), Color(0xFF4C5FD5), Modifier.weight(1f)) { onBubble() }
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftBtn("📥 استيراد الرسائل", GOK, Color.White, Modifier.weight(1f)) { onImport() }
            SoftBtn(if (syncing) "..." else "🔄 مزامنة", Th.c(0xFFEEF1FF), Color(0xFF4C5FD5), Modifier.weight(1f)) { onSync() }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { ImportStatus(ImportRun.state.value) }
        }
            },
            "الأدوات والتنظيم" to hs {
        Section("الأدوات والتنظيم", "الديون والفواتير والتقارير وقواعد التصنيف. كل أداة بتشتغل على بياناتك أنت بس.", startOpen = false) {
        DebtsCard()
        BillsCard()
        ToolsCard()
        MoreToolsCard()
        SmsShareCard()
        NewsAndReportCard()
        CatRulesCard()
        }
            },
            "الأمان والخصوصية" to hs {
        Section("الأمان والخصوصية", "قفل التطبيق، النسخ الاحتياطي المشفر، والتعلم المحلي اللي بيحصل على جهازك. مفيش حاجة بتتشارك من غير موافقتك.", startOpen = false) {
        SecurityCard(); PrivacyCard(mine, local)
        LearnCard()
        }
            },
            "الدعم والتشخيص" to hs {
        Section("الدعم والتشخيص", "دليل الإعدادات، تقرير الأعطال، وفحص حالة التطبيق.", startOpen = false) {
        PhoneGuideCard()
        CrashCard()
        DiagCard()
        }
        if (!local) { MyPurchases(); if (Paywall.gated(LocalContext.current, "support")) Text("الدعم الفني للمشتركين فقط. اشترك من الأدمن.", Modifier.padding(16.dp), fontSize = 12.sp, color = RED) else SupportButton() }
            },
        )
        CustomizeButton(listOf("المظهر", "الرسائل والإشعارات", "الأدوات والتنظيم", "الأمان والخصوصية", "الدعم والتشخيص"), "settings", allowHide = false)
        Layout.ordered("settings", listOf("المظهر", "الرسائل والإشعارات", "الأدوات والتنظيم", "الأمان والخصوصية", "الدعم والتشخيص")).forEach { setSecs[it]?.invoke() }
        if (smsDenied) Column(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Th.c(0xFFFDEBEC)).padding(14.dp)) {
            Text("إذن الرسائل محجوب", color = RED, fontWeight = FontWeight.Bold)
            Text("أندرويد بيمنع إذن SMS للتطبيقات المثبتة من برا جوجل بلاي لحد ما تسمح بالإعدادات المقيّدة.", fontSize = 11.sp, color = INK)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                SoftBtn("افتح معلومات التطبيق", Th.card, RED, Modifier.weight(1f)) { onAppInfo() }
                SoftBtn("الخطوات", Th.card, RED, Modifier.weight(1f)) { onHelp() }
            }
        } else SoftBtn("🔓 السماح بالإعدادات المقيّدة (الخطوات)", Th.c(0xFFFFF4DB), Color(0xFF9A6700), Modifier.padding(16.dp).fillMaxWidth()) { onHelp() }
        Section("الحساب", "الخروج من الحساب أو حذفه نهائيا مع كل بياناته.") {
        SoftBtn("🧭 جولة سريعة في التطبيق", Th.c(0xFFEEF1FF), Color(0xFF4C5FD5), Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()) { Tour.show.value = true }
        if (!local) LogoutAllCard()
        if (!local) DeleteAccountCard(onLogout)
        SoftBtn("خروج من الحساب", Th.c(0xFFFDEBEC), RED, Modifier.padding(horizontal = 16.dp).fillMaxWidth()) { onLogout() }
        }
        Text("B Cash " + BuildConfig.VERSION_NAME, Modifier.fillMaxWidth().padding(16.dp), fontSize = 11.sp, color = MUTED, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun ReceiptSection(rcpt: android.graphics.Bitmap?, onPick: () -> Unit, onRemove: () -> Unit) {
    Column {
        Text("📎 صورة الإيصال", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = INK, modifier = Modifier.padding(top = 10.dp))
        rcpt?.let { b -> androidx.compose.foundation.Image(b.asImageBitmap(), contentDescription = "صورة إيصال العملية", modifier = Modifier.padding(top = 6.dp).fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(12.dp))) }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(if (rcpt == null) "➕ ضيف صورة" else "🔄 غيّر الصورة", false, onPick)
            if (rcpt != null) Pill("🗑 امسح الصورة", false, onRemove)
        }
        Text("الصورة بتتحفظ على موبايلك بس، مبتتبعتش لأي مكان.", fontSize = 10.sp, color = MUTED, modifier = Modifier.padding(top = 4.dp))
    }
}
