package com.example.expenses

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DupDialog(onClose: () -> Unit) {
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<Pair<Tx,Tx>>>(emptyList()) }
    var status by remember { mutableStateOf("جاري الفحص المحلي...") }
    var busy by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<Tx?>(null) }
    val backup=remember { java.io.File(c.filesDir,"duplicate-review-backup.json") }
    fun reload() {scope.launch {
        rows=withContext(Dispatchers.IO) { Dedup.possiblePairs(AppDb.get(c).dao().snapshot()) }
        status="${rows.size} تشابه محتمل. مش دليل تكرار. مفيش حاجة بتتمسح تلقائيًا."
    }}
    LaunchedEffect(Unit) {reload()}
    AlertDialog(onDismissRequest=onClose,title={Text("مراجعة العمليات المتشابهة")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(status)
            rows.take(30).forEach { (a,b) ->
                val f=SimpleDateFormat("dd/MM HH:mm:ss",Locale.US)
                Text("${b.party.ifBlank { b.sender }} · ${b.amount} · ${b.type}\n${f.format(Date(a.date))} و ${f.format(Date(b.date))}")
                OutlinedButton(enabled=!busy,onClick={ask=b}) {Text("مراجعة حذف النسخة الأحدث")}
            }
            if(backup.exists()) OutlinedButton(enabled=!busy,onClick={busy=true;scope.launch {
                val r=withContext(Dispatchers.IO) {runCatching {
                    val dao=AppDb.get(c).dao(); var n=0
                    B11.parseJson(backup.readText()).forEach { if(dao.insert(it)>0)n++ }
                    n
                }}
                busy=false;reload();status=r.fold({"اترجع $it سجل محليًا. النسخة الاحتياطية لسه محفوظة."},{"تعذر الاسترجاع. النسخة الاحتياطية محفوظة."})
            }}) {Text("استرجاع المحذوف من النسخة المحلية")}
        }
    },confirmButton={TextButton(onClick=onClose){Text("إغلاق")}})
    ask?.let { t -> AlertDialog(onDismissRequest={ask=null},title={Text("هل دي فعلًا نسخة مكررة؟")},text={Text("ممكن تكون عمليتين حقيقيتين. حذف ${t.amount} من ${t.party.ifBlank { t.sender }}؟ هتتحفظ نسخة محلية للاسترجاع الأول. الحذف من السيرفر مش مضمون لو النت مقطوع.")},confirmButton={TextButton(onClick={ask=null;busy=true;scope.launch {
        val r=withContext(Dispatchers.IO) {runCatching {
            val old=if(backup.exists())B11.parseJson(backup.readText()) else emptyList()
            val tmp=java.io.File(c.filesDir,"duplicate-review-backup.tmp")
            tmp.writeText(B1.exportJson(old+listOf(t)))
            check(tmp.renameTo(backup))
            val remote=if(Prefs.token(c)!=null)runCatching { Api.deleteRemote(c,listOf(Api.cid(t)),false) }.isSuccess else true
            AppDb.get(c).dao().delete(t)
            remote
        }}
        busy=false;reload();status=r.fold({if(it)"اتحذفت النسخة المختارة. تقدر تسترجعها محليًا هنا." else "اتحذفت محليًا واتحفظت نسخة. حذف السيرفر فشل، لسه محتاج مزامنة."},{"فشل الحذف. مفيش حذف بدون حفظ نسخة."})
    }}){Text("نعم، احذف مع نسخة استرجاع")}},dismissButton={TextButton(onClick={ask=null}){Text("احتفظ بالاتنين")}}) }
}
