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
import org.json.JSONObject

@Composable
fun PairDialog(onClose: () -> Unit) {
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    var active by remember { mutableStateOf(Pairing.enrolled(c)) }
    var devices by remember { mutableStateOf<List<Pair<String,String>>>(emptyList()) }
    var pending by remember { mutableStateOf<List<Pair<String,String>>>(emptyList()) }
    var request by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf("") }
    var shownUntil by remember { mutableStateOf(0L) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun runTask(task: () -> Unit) {
        busy=true
        scope.launch { val r=withContext(Dispatchers.IO) { runCatching { task() } }; busy=false; r.onFailure { message=it.message ?: "فشل الاتصال" } }
    }
    fun refresh() = runTask {
        val ds=Pairing.call(c,"list").getJSONArray("devices")
        val ps=Pairing.call(c,"pending").getJSONArray("requests")
        devices=(0 until ds.length()).map { ds.getJSONObject(it).let { o -> o.getString("id") to (o.optString("label")+" · "+o.optString("phone")+if(o.optBoolean("paired")) " · ربط مؤكد بالتطبيق" else " · غير مربوط") } }
        pending=(0 until ps.length()).map { ps.getJSONObject(it).let { o -> o.getString("id") to o.optString("label") } }
    }
    LaunchedEffect(shownUntil) {
        if(shownUntil>0) { kotlinx.coroutines.delay(maxOf(0L,shownUntil-System.currentTimeMillis())); shown="" }
    }
    AlertDialog(onDismissRequest=onClose,title={Text("ربط جهازين · أكواد التحقق")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("الاتنين لازم يكونوا على نفس الحساب وآخر نسخة. فعّل كل موبايل هنا مرة، وبعدين حدّث. ده تأكيد وصولك للتطبيق التاني، مش إثبات ملكية الشريحة. مفيش SMS ولا تكلفة إرسال.")
            if(!active) Button(enabled=!busy,onClick={runTask { Pairing.enroll(c); active=true; message="اتفعّل. افتح نفس القسم على الموبايل التاني وفعّله." }}) {Text("تفعيل الموبايل ده للربط")}
            else {
                OutlinedButton(enabled=!busy,onClick={runTask { Pairing.revoke(c); active=false; shown=""; request=""; message="اتلغى تفعيل الجهاز وطلبات الربط بتاعته." }}) {Text("إلغاء تفعيل الموبايل ده للربط")}
                OutlinedButton(enabled=!busy,onClick={refresh()}) {Text("تحديث الأجهزة وطلبات التحقق")}
                devices.forEach { (id,label) ->
                    Button(enabled=!busy,onClick={runTask { request=Pairing.call(c,"request",JSONObject().put("target",id)).getString("id"); code=""; message="الطلب صالح 5 دقايق. افتح القسم ده على الموبايل التاني واضغط تحديث، واعرض الكود هناك." }}) {Text("طلب ربط: $label")}
                }
                if(request.isNotBlank()) {
                    OutlinedTextField(code,{code=it.filter(Char::isDigit).take(6)},label={Text("كود من الموبايل التاني")},singleLine=true)
                    Button(enabled=!busy && code.length==6,onClick={runTask { Pairing.call(c,"confirm",JSONObject().put("request_id",request).put("code",code)); code=""; request=""; message="تم تأكيد الربط بالجهاز التاني. ده مش تحقق من ملكية الرقم." }}) {Text("تأكيد الربط")}
                }
                pending.forEach { (id,label) ->
                    OutlinedButton(enabled=!busy,onClick={runTask { val r=Pairing.call(c,"issue",JSONObject().put("request_id",id)); shown=r.getString("code"); shownUntil=System.currentTimeMillis()+r.optLong("remaining_seconds",0)*1000; message="اعرضه بس لو إنت اللي طلبت ربط الجهاز: $label. الكود مرة واحدة." }}) {Text("عرض كود طلب من $label")}
                }
                if(shown.isNotBlank() && System.currentTimeMillis()<shownUntil) Text("كود الربط: $shown")
            }
            if(message.isNotBlank()) Text(message)
        }
    },confirmButton={TextButton(onClick=onClose){Text("إغلاق")}})
}
