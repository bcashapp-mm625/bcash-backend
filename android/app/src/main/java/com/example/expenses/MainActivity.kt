package com.example.expenses

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import android.content.BroadcastReceiver
import android.content.IntentFilter
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

fun openAppInfo(ctx: Context) {
    runCatching {
        ctx.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.onFailure {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

class MainActivity : ComponentActivity() {
    override fun onStop() { AppLock.onStop(); BalanceWidget.refresh(this); super.onStop() }
    override fun onStart() { super.onStart(); AppLock.onStart(this, false) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notify.ensure(this)
        RemoteRules.load(this)
        Thread { RemoteRules.refresh(applicationContext) }.start()
        Thread { runCatching { kotlinx.coroutines.runBlocking { Importer.rescan(applicationContext); Importer.dedupeExisting(applicationContext); Digest.maybe(applicationContext); Receipts.prune(applicationContext, AppDb.get(applicationContext).dao().snapshot()) } } }.start()
        AppLock.onStart(this, true)
        CatRules.load(this)
        CrashLog.install(this)
        Th.load(this)
        Alias.load(this)
        Transfers.load(this)
        if (AppLock.shotsBlocked(this)) window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            Th.sysDark.value = androidx.compose.foundation.isSystemInDarkTheme()
            val d = Th.dark
            MaterialTheme(colorScheme = if (d) darkColorScheme(primary = Color(0xFF2FD1A0), background = Color(0xFF111816), surface = Color(0xFF111816)) else lightColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = Th.bg) { Root() }
            }
        }
    }
}

@Composable
fun Root() {
    if (AppLock.locked.value) { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) { LockScreen() }; return }
    val ctx = LocalContext.current
    var signedIn by remember { mutableStateOf(Prefs.token(ctx) != null || Prefs.localMode(ctx)) }
    var ready by remember { mutableStateOf(Req.all(ctx)) }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
        if (!ready) SetupScreen(onReady = { ready = true })
        else if (!signedIn) AuthScreen(onDone = { signedIn = true }) else Home(onLogout = { signedIn = false })
    }
}
