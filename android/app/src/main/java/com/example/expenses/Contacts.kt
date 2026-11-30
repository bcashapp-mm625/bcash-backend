package com.example.expenses

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/** عرض اسم جهة الاتصال بدل الرقم (اختياري، محتاج إذن جهات الاتصال). القراءة محلية ومفيش حاجة بتترفع. */
object ContactNames {
    val on = mutableStateOf(false)
    @Volatile private var app: Context? = null
    private val cache = HashMap<String, String>()
    private fun sp(c: Context) = c.getSharedPreferences("bcash", Context.MODE_PRIVATE)
    fun load(c: Context) {
        app = c.applicationContext
        on.value = sp(c).getBoolean("contact_names", false) && has(c)
    }
    fun has(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
    fun set(c: Context, v: Boolean) { sp(c).edit().putBoolean("contact_names", v).apply(); synchronized(cache) { cache.clear() }; on.value = v && has(c) }

    fun isPhone(s: String): Boolean {
        val d = s.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.filter { it.isDigit() }.joinToString("")
        return d.length in 10..13 && s.all { it.isDigit() || it in '٠'..'٩' || it in "+ -" }
    }
    /** لو الاسم رقم تليفون وموجود في جهات الاتصال يرجع الاسم، غير كده يرجع نفس النص. */
    fun resolve(party: String): String {
        if (!on.value || !isPhone(party)) return party
        val c = app ?: return party
        synchronized(cache) { cache[party]?.let { return it.ifEmpty { party } } }
        val name = runCatching {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(party))
            c.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull().orEmpty()
        synchronized(cache) { cache[party] = name }
        return name.ifEmpty { party }
    }
}

@Composable
fun ContactsToggle(row: @Composable (Boolean, (Boolean) -> Unit) -> Unit) {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> ContactNames.set(ctx, ok) }
    row(ContactNames.on.value) { v -> if (!v) ContactNames.set(ctx, false) else if (ContactNames.has(ctx)) ContactNames.set(ctx, true) else launcher.launch(Manifest.permission.READ_CONTACTS) }
}
