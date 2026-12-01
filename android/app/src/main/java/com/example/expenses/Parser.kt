package com.example.expenses

data class Parsed(val amount: Double, val type: String, val party: String)

object Parser {
    private val amountRx = Regex("""(\d[\d,]*(?:\.\d+)?)\s*(?:جنيه|جنية|ج\.?م|EGP|LE|L\.E)""", RegexOption.IGNORE_CASE)
    private val amountRx2 = Regex("""(?:EGP|LE|L\.E|مبلغ)\s*:?\s*(\d[\d,]*(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    private val amountRx3 = Regex("""(?:خصم|موبايلك\s+ب)\s*(\d[\d,]*(?:\.\d+)?)""")
    private val toRx = Regex("""(?:إلى|الى)\s*:?\s*(\+?\d{8,}|[\p{L}][\p{L} .]{1,32})""")
    private val partyRx = Regex("""(?:من|إلى|الى|الي|to|from)\s*:?\s*(?:رقم\s*|الرقم\s*|المحفظة\s*)?(\+?\d{8,}|[\p{L}][\p{L} .]{1,32})""", RegexOption.IGNORE_CASE)
    private val stopRx = Regex("""\s+(?:(?:رقم|بتاريخ|تاريخ|في|يوم|رصيدك|رصيد|الساعة|عبر|خلال|بنجاح|وتم|و|برقم|مبلغ|بمبلغ|عمولة|رسوم|المرجع|العملية|عملية|(?i:balance|bal|avail|available|ref|reference))(?=[\s.،:]|$)|\d).*$""")
    private val selfRx = Regex("^(?:محفظتك|حسابك|رصيدك|your account|your wallet|your card)$", RegexOption.IGNORE_CASE)
    private fun clean(raw: String): String {
        val c = raw.replace(stopRx, "").trim(' ', '.', ':', '،', '-').replace(Regex("^(?:محفظتك|حسابك|رصيدك)\\s+لصالح\\s+"), "").take(30)
        return if (selfRx.matches(c)) "" else c
    }
    private val outWords = listOf("سداد", "تسديد", "شحن", "تم خصم", "خصم", "دفع", "سحب", "قمت بتحويل", "تم تحويل", "تحويل", "شراء", "paid", "sent", "debited", "deducted", "withdraw", "purchase", "spent at", "spent on", "spent egp", "spent le")
    private val inWords = listOf("استرداد", "refund", "تم رد ", "رد مبلغ", "استلام", "استقبال", "تم اضافة", "تم إضافة", "اضافة مبلغ", "إضافة مبلغ", "استلمت", "استلم", "استقبل", "تم ايداع", "تم إيداع", "ايداع", "إيداع", "وارد", "received", "credited", "deposit")

    private fun normalize(s: String) = s.map {
        when (it) { in '٠'..'٩' -> '0' + (it - '٠'); '٫' -> '.'; '٬' -> ','; else -> it }
    }.joinToString("")

    private val regRx = Regex("(?:المسجل|المسجله|المسجّل)\\s*(?:ب|ب)?(?:اسم|إسم|إسم|أسم)\\s*:?\\s*([^\\n]+?)\\s+(?:علي|على|برقم|رقم|بتاريخ|تاريخ|محفظه|محفظة|رسوم|مصاريف|عمولة|رصيدك|الرصيد)(?=[\\s.،:]|$)")
    private val footerRx = Regex("(?:تقدر|تقدري|للمزيد|حمل |انا فودافون|أنا فودافون|http)")
    fun parse(raw: String): Parsed? {
        val p = parseCore(raw) ?: return RemoteRules.apply(raw)
        val reg = regRx.find(normalize(raw))?.groupValues?.get(1)?.trim(' ', '.', ':', '،')?.take(40)
        return if (!reg.isNullOrBlank()) p.copy(party = reg) else p
    }
    private fun parseCore(raw: String): Parsed? {
        if (Classifier.classify(raw) != Kind.TRANSACTION) return null
        val t = normalize(raw).let { x -> footerRx.find(x)?.let { x.substring(0, it.range.first) } ?: x }
        val l = t.lowercase()
        // نتجاهل المبالغ اللي قبلها كلمة "رصيد" (ده رصيدك مش العملية)
        val m = (amountRx.findAll(t) + amountRx2.findAll(t)).firstOrNull { r ->
            val before = t.substring(maxOf(0, r.range.first - 15), r.range.first)
            (!before.contains("رصيد") || Regex("شحن\\s+رصيد\\s*$").containsMatchIn(before)) && !before.lowercase().contains("balance")
        } ?: amountRx3.find(t) ?: return null
        val amount = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        val atm = Regex("atm|ماكينه|ماكينة|صراف|سحب نقدي|ايداع نقدي|إيداع نقدي", RegexOption.IGNORE_CASE).containsMatchIn(l)
        if (atm) {
            if (Regex("سحب|withdraw").containsMatchIn(l)) return Parsed(amount, "OUT", "ATM سحب")
            if (Regex("ايداع|إيداع|deposit").containsMatchIn(l)) return Parsed(amount, "IN", "ATM إيداع")
        }
        // شحن محفظتك/رصيدك = دخل
        if (Regex("شحن\\s+(?:محفظتك|رصيدك|حسابك|خطك)").containsMatchIn(t) && !t.contains("خصم")) return Parsed(amount, "IN", partyRx.find(t)?.groupValues?.get(1)?.let { clean(it) } ?: "")
        // "الى محفظتك/حسابك" = وصلك فلوس
        val toYou = Regex("(?:الى|إلى|الي|الى)\\s*(?:محفظتك|حسابك|رصيدك|حسابكم|محفظتكم)").find(t)
        if (toYou != null) {
            val nm = Regex("من\\s*:?\\s*(?:رقم\\s*)?(\\+?\\d{8,}|[\\p{L}][\\p{L} .]{1,32})").find(t.substring(toYou.range.last))?.groupValues?.get(1)?.let { clean(it) } ?: ""
            return Parsed(amount, "IN", nm)
        }
        if (Regex("\\bcredit\\s+(?:of\\s+)?(?:egp|le\\b)").containsMatchIn(l)) return Parsed(amount, "IN", "")
        if (Regex("\\bdebit\\s+(?:of\\s+)?(?:egp|le\\b)").containsMatchIn(l)) return Parsed(amount, "OUT", "")
        // صيغ "فلان بعتلك" = دخل، "انت بعت" = صرف
        val inPhrase = Regex("(بعتلك|بعت لك|بعتلكم|ارسل لك|أرسل لك|ارسل إليك|أرسل إليك|حولك|حوّل لك|حول لك|حوّلك|وصلك|وصلتك|ارسلك|أرسلك)").find(t)
        val outPhrase = Regex("(انت بعت|أنت بعت|انت حولت|أنت حولت|قمت بإرسال|قمت بارسال|ارسلت|أرسلت|بعتّ|حولت)").find(t)
        if (inPhrase != null && (outPhrase == null || inPhrase.range.first < outPhrase.range.first)) {
            val name = clean(t.substring(0, inPhrase.range.first).trim().split(Regex("[\\n.،:]")).last().trim().takeLast(30))
            return Parsed(amount, "IN", name.ifBlank { partyRx.find(t)?.groupValues?.get(1)?.let { clean(it) } ?: "" })
        }
        if (outPhrase != null) {
            val p2 = Regex("(?:الى|إلى|الي|ل|to)\\s*:?\\s*(?:رقم\\s*)?(\\+?\\d{8,}|[\\p{L}][\\p{L} .]{1,32})", RegexOption.IGNORE_CASE).find(t.substring(outPhrase.range.last))?.groupValues?.get(1)?.let { clean(it) }
            return Parsed(amount, "OUT", p2 ?: partyRx.find(t)?.groupValues?.get(1)?.let { clean(it) } ?: "")
        }
        val inIdx = inWords.map { l.indexOf(it) }.filter { it >= 0 }.minOrNull()
        val outIdx = outWords.map { l.indexOf(it) }.filter { it >= 0 }.minOrNull()
        val type = when {
            inIdx == null && outIdx == null -> return null
            outIdx == null -> "IN"
            inIdx == null -> "OUT"
            inIdx < outIdx -> "IN"
            else -> "OUT"
        }
        val party = (if (type == "OUT") toRx.find(t)?.groupValues?.get(1)?.let { clean(it) } else null) ?: partyRx.find(t)?.groupValues?.get(1)?.let { clean(it) } ?: ""
        return Parsed(amount, type, party)
    }

    /** أول مبلغ في الرسالة (مش الرصيد) للمراجعة اليدوية */
    fun firstAmount(raw: String): Double? {
        val t = normalize(raw)
        val m = (amountRx.findAll(t) + amountRx2.findAll(t)).sortedBy { it.range.first }.firstOrNull { r ->
            val before = t.substring(maxOf(0, r.range.first - 15), r.range.first)
            (!before.contains("رصيد") || Regex("شحن\\s+رصيد\\s*$").containsMatchIn(before)) && !before.lowercase().contains("balance")
        } ?: return null
        return m.groupValues[1].replace(",", "").toDoubleOrNull()
    }

    private val balRx = Regex("""(?<!شحن\s)(?:رصيدك|رصيد|الرصيد|balance|avail\w*\.?\s*bal)[^\d\n]{0,40}?(\d[\d,]*(?:\.\d+)?)""", RegexOption.IGNORE_CASE)
    /** يطلع الرصيد الحالي من الرسالة لو موجود (رسالة رصيد أو عملية فيها "رصيدك الحالي") */
    fun parseBalance(raw: String): Double? {
        val k = Classifier.classify(raw)
        if (k != Kind.TRANSACTION && k != Kind.BALANCE) return null
        return rawBalance(raw)
    }
    fun rawBalance(raw: String): Double? {
        val t = normalize(raw)
        val m = balRx.findAll(t).lastOrNull() ?: return null
        return m.groupValues[1].replace(",", "").trimEnd('.').toDoubleOrNull()
    }
}
