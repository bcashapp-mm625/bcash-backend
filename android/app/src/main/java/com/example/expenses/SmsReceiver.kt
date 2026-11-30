package com.example.expenses

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(i) ?: return
        val sender = msgs.firstOrNull()?.originatingAddress ?: ""
        val body = msgs.joinToString("") { it.messageBody ?: "" }
        val pr = goAsync()
        RemoteRules.load(c)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val sourceTime = msgs.firstOrNull()?.timestampMillis?.takeIf { it > 0 } ?: System.currentTimeMillis()
                val t = Importer.save(c, sender, body, sourceTime)
                runCatching { SmsShare.onNew(c, sender, body, System.currentTimeMillis()) }
                if (Parser.parseBalance(body) != null) BalanceWidget.refresh(c)
                if (Parser.parseBalance(body) != null) c.sendBroadcast(Intent("com.bcash.REFRESH").setPackage(c.packageName))
                if (t == null) {
                    if (Parser.parseBalance(body) == null) Notify.ignored(c, sender, body)
                } else {
                    val sign = if (t.type == "IN") "+" else "-"
                    val label = "%.2f ج.م $sign".format(t.amount)
                    Notify.tx(c, t)
                    runCatching { BudgetAlert.check(c); Digest.maybe(c) }
                    Bubble.show(c, "B Cash: $label", t.type == "IN")
                    runCatching {
                        val d = AppDb.get(c).dao()
                        DupReview.visible(c, d.snapshot()).let { v -> Api.pushTotals(c, v.filter { it.type == "IN" }.sumOf { it.amount }, v.filter { it.type == "OUT" }.sumOf { it.amount }, v.size) }
                        Api.pushTransactions(c, listOf(t))
                    }
                }
            } finally {
                pr.finish()
            }
        }
    }
}
