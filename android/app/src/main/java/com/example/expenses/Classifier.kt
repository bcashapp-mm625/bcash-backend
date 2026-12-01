package com.example.expenses

enum class Kind { TRANSACTION, BALANCE, OTP, PROMO, FAILED, OTHER }

/** مصنّف رسائل بالقواعد (على الجهاز، من غير ما أي نص يطلع برا). بيسجل بس العمليات اللي تمت فعلا. */
object Classifier {
    private fun n(s: String) = s.map { when (it) { in '٠'..'٩' -> '0' + (it - '٠'); 'أ', 'إ', 'آ' -> 'ا'; 'ى' -> 'ي'; 'ة' -> 'ه'; else -> it } }.joinToString("").lowercase()

    private val otp = Regex("otp|verification code|رمز التحقق|كود التحقق|كود التفعيل|رمز التفعيل|كلمه مرور لمره|كلمه السر لمره|لا تشارك|do not share|don't share|one.?time|رمز الامان|الرمز السري المؤقت|pin code|الرقم السري")
    private val failed = Regex("فشلت|فشل |لم تتم|لم يتم|رفض|غير ناجح|مرفوض|failed|declined|rejected|insufficient|رصيد غير كاف|رصيدك غير كاف|تعذر|ملغي|تم الغاء|تم إلغاء|cancelled|canceled|reversed")
    private val request = Regex("طلب (?:تحويل|اموال|مبلغ)|يطلب منك|طلبت منك|request(?:ed)? money|payment request|اطلب|لتاكيد العمليه|للتاكيد ادخل|لتأكيد")
    private val promo = Regex(
        "اربح|اكسب|ربحك|هتكسب|تكسب|فرصه|سحب على|جايزه|جائزه|مسابقه|مبروك|فزت|فوز|win |winner|congrat|reward|prize|gift|هديه|عرض|عروض|offer|promo|discount|خصم حتي|خصم يصل|خصومات|وفر |وفري|كاش باك|cashback|احصل على|للاشتراك|اشترك|اشتراك مجاني|حمل التطبيق|حمّل|حمل تطبيق|كود الخصم|كوبون|coupon|لفتره محدوده|لفتره قصيره|لا تفوت|لاتفوت|استمتع|بمناسبه|حصريا|حصري|جدد باقتك|باقه|للمزيد|لمعرفه المزيد|للاستفسار|اتصل بنا|زور|بادر|سارع|http|www\\.|bit\\.ly|\\.com|رابط|اضغط|اطلب الان|ادخل على|ادخل علي|اشحن|عميلنا العزيز|عزيزي العميل|يسعدنا|نتشرف|تهنئه|تهنيه|ترقيه|upgrade|subscribe|sale|%|بدل|مجانا|مجاني|free")
    private val conditional = Regex("عند |عندما|لما |اذا |لو |بمجرد|عن طريق|هتحصل|هتاخد|هتاخذ|حول |حوّل|حوًل|ادفع |اشتري |اطلب |حقق|كرر|عند تحويل|خلال المده|for every|when you|if you|transfer to get|pay to get|get up to|up to ")
    /** عبارات بتدل إن العملية تمت فعلا */
    private val done = Regex(
        "تم (?:تنفيذ|شحن|استلام|استقبال|تحويل|خصم|ايداع|سحب|دفع|شراء|اضافه|سداد|الدفع|اضافه|تحصيل|ارسال|تسديد)|تمت (?:عمليه|عملية|الحوال|الحواله|الاضافه|العمليه|عمليه ناجحه)|" +
            "استلمت|استقبلت|وصلك|وصلتك|بعتلك|بعت لك|حولك|حوّلك|حول لك|ارسل لك|ارسل اليك|انت بعت|انت حولت|قمت ب(?:تحويل|ارسال|سحب|دفع|شراء|سداد)|ارسلت|حولت |دفعت|سحبت|اشتريت|خصم مبلغ|تم خصم|" +
            "(?:credit|debit)\\s+(?:of\\s+)?(?:egp|le\\b)|withdrawal\\s+of\\s+(?:egp|le\\b)|(?:egp|le)\\s*\\d[\\d,.]*\\s+spent\\s+(?:at|on)\\b|spent\\s+(?:egp|le)\\s*\\d[\\d,.]*\\s+(?:at|on)\\b|خصم\\s*\\d[\\d,.]*\\s*(?:جنيه|جنيها|ج\\.?م|egp)?\\s*(?:رسوم|مصاريف|عموله)|تم (?:رد|استرداد)|استرداد مبلغ|رد مبلغ|refund(?:ed)?|received|credited|debited|deducted|sent|paid|withdrawn|purchase|transferred|deposit(?:ed)?|you have (?:sent|received)|successful|ايداع|إيداع|وارد|مدفوعات|عمليه ناجحه|سحب نقدي")
    private val ref = Regex("رصيد|balance|رقم المرجع|مرجع|ref|reference|رقم العمليه|transaction id|txn")
    private val amountRx = Regex("\\d[\\d,]*(?:\\.\\d+)?\\s*(?:جنيه|جنيها|ج\\.?م|egp|le\\b|l\\.e)|(?:egp|le|l\\.e|مبلغ)\\s*:?\\s*\\d|خصم\\s*\\d")

    fun classify(raw: String): Kind {
        val t = n(raw)
        if (otp.containsMatchIn(t)) return Kind.OTP
        val hasDone = done.containsMatchIn(t)
        val hasAmount = amountRx.containsMatchIn(t)
        val isPromo = promo.containsMatchIn(t.replace(Regex("عزيزي العميل|عميلنا العزيز"), " ")) || (promo.containsMatchIn(t) && hasDoneEarly(t))
        val isCond = conditional.containsMatchIn(t)
        if (failed.containsMatchIn(t) && !hasDone.let { it && !Regex("لم |فشل|رفض").containsMatchIn(t) }) return Kind.FAILED
        if (Regex("payment request|money request|request(?:ed)? money|طلب (?:تحويل|اموال|مبلغ|دفع)").containsMatchIn(t)) return Kind.PROMO
        if (request.containsMatchIn(t) && !hasDone) return Kind.PROMO
        val lead = Regex("^\\s*(?:تم|تمت)\\s+(?:شحن|استلام|تحويل|تنفيذ|خصم|ايداع|سحب|دفع|شراء|اضافه|سداد|ارسال)")
        if (lead.containsMatchIn(t) && hasAmount && ref.containsMatchIn(t)) return Kind.TRANSACTION
        val hardPromo = Regex("هتحصل|هتاخد|لو حولت|لو دفعت|اذا حولت|اربح|اكسب|فرصه|جايزه|جائزه|مسابقه|مبروك|فزت|win |winner|congrat|prize|عرض|عروض|offer|promo|خصم حتي|كاش باك|cashback|احصل على|لفتره محدوده|حصريا|http|www\\.|bit\\.ly|اضغط|للاشتراك|كوبون|coupon|هديه|gift|sale|مجانا").containsMatchIn(if (hasDone && hasAmount) t else t.replace(Regex("عزيزي العميل|عميلنا العزيز"), " "))
        val greetHard = hasDone && hasAmount && Regex("عزيزي العميل|عميلنا العزيز").containsMatchIn(t)
        if (hardPromo || greetHard) {
            // استثناء: رسالة عملية فعلية فيها رصيد/مرجع ومفيش صيغة شرطية
            if (!(hasDone && hasAmount && ref.containsMatchIn(t) && !isCond && !Regex("اربح|اكسب|فرصه|جايزه|جائزه|مسابقه|مبروك|win |congrat|prize|عرض|offer").containsMatchIn(t))) return Kind.PROMO
        }
        if (hasDone && hasAmount && !(isCond && isPromo)) return Kind.TRANSACTION
        if (isPromo && !hasDone) return Kind.PROMO
        if (Parser.rawBalance(raw) != null && ref.containsMatchIn(t) && !promo.containsMatchIn(t.replace(Regex("عزيزي العميل|عميلنا العزيز"), " "))) return Kind.BALANCE
        return Kind.OTHER
    }

    private fun hasDoneEarly(t: String) = done.containsMatchIn(t)
    private val reviewDone = Regex("تم (?:تجديد|تفعيل|اشتراك|الغاء|الغاء|عكس|رد|استرداد|اعاده)|تمت (?:اعاده|الاعاده)|اعاده|استرداد|refund|reversal|reversed|cancel")
    private val noReview = Regex("http|www\\.|مبروك|ربحت|فزت|اربح|اكسب|win |congrat|prize|جايزه|مسابقه|كوبون|coupon|كاش باك|cashback|احصل على|عرض |عروض|offer|تهنئه|تهانينا")
    /** رسالة فيها مبلغ وحدث مالي لكن مش واضحة: نعرضها للمستخدم يقرر بدل ما نخمن */
    fun needsReview(raw: String): Boolean {
        val k = classify(raw)
        if (k == Kind.TRANSACTION || k == Kind.BALANCE || k == Kind.OTP || k == Kind.FAILED) return false
        val t = n(raw)
        if (noReview.containsMatchIn(t)) return false
        return amountRx.containsMatchIn(t) && (done.containsMatchIn(t) || reviewDone.containsMatchIn(t))
    }
}
