package com.example.expenses

import org.junit.Test
import java.io.File

/** مش بيفشل: بيكتب نتيجة قراءة رسائل مصنوعة في ملف عشان نراجعها بالعين. الاسم بينتهي بـ RenderTest عشان يشتغل في workflow الرندر. */
class CorpusProbeRenderTest {
    private val corpus = listOf(
        "IN" to "تم استلام مبلغ 1,250.50 جنيه من احمد علي رصيدك الحالي 3,400.00 جنيه",
        "IN" to "You have received EGP 500.00 from Ahmed. Balance EGP 1,200.00",
        "OUT" to "تم خصم 75 جنيه من محفظتك لصالح شركة الكهرباء. رصيدك 925",
        "OUT" to "تم تحويل 300 جنيه الى 01012345678 بنجاح. رصيدك 1,000",
        "OUT" to "Purchase of EGP 1,850.00 at CARREFOUR with card ending 1234. Avail. bal EGP 12,400.00",
        "OUT" to "تم سحب 2000 جنيه من ماكينة ATM. الرصيد المتاح 8000",
        "IN" to "تم ايداع 1000 جنيه نقدا في حسابك",
        "NONE" to "رصيدك الحالي هو 450.75 جنيه",
        "NONE" to "كود التحقق 4821 لا تشاركه مع احد",
        "NONE" to "اكسب 100 جنيه كاش باك عند شحن 200 جنيه",
        "NONE" to "عرض خاص: حول 500 جنيه واحصل على 50 جنيه هدية",
        "OUT" to "تم شحن 25 جنيه على رقمك 01012345678",
        "OUT" to "Debit of EGP 300 at UBER. Balance EGP 2,000",
        "IN" to "Credit of EGP 5,000.00 salary. Balance EGP 9,000",
        "OUT" to "تم تحويل ٥٠٠ جنيه إلى محمد",
        "NONE" to "فشلت عملية تحويل 200 جنيه",
        "NONE" to "تم رفض عملية الدفع بمبلغ 300 جنيه",
        "NONE" to "شهادة ادخار بعائد 15% سنويا عند ايداع 100000 جنيه",
        "NONE" to "فاتورة الكهرباء المستحقة 350 جنيه برجاء السداد قبل يوم 25",
        "OUT" to "تم سداد فاتورة 350 جنيه بنجاح",
        "NONE" to "Your OTP is 9988 for payment of EGP 500",
        "IN" to "Received EGP 1000 from Mohamed",
        "OUT" to "تم تحويل مبلغ 150 جنيه من حسابك رقم ****1234",
        "IN" to "تم استلام 150 جنيه الى حسابك من ****5678",
        "OUT" to "Withdrawal of EGP 500 from ATM. Balance 4500",
        "OUT" to "تم دفع 120 جنيه عبر فوري. رصيدك الحالي 880",
        "IN" to "تم رد مبلغ 99 جنيه لحسابك استرداد",
        "NONE" to "باقة جديدة: 10 جيجا ب 50 جنيه. للاشتراك اضغط *550#",
        "OUT" to "خصم 12 جنيه رسوم خدمة شهرية",
        "IN" to "حول لك محمد 200 جنيه عبر انستاباي",
        "OUT" to "انت حولت 80 جنيه الى سارة",
        "OUT" to "EGP 450.00 spent at AMAZON using card 5678",
        "IN" to "Salary credited EGP 12,000.00 to your account",
        "NONE" to "Congratulations! You won EGP 1000. Click link to claim",
        "NONE" to "رصيدك 5 جنيه فقط. اشحن الان واحصل على 100 جنيه"
    )
    @Test fun probe() {
        val sb = StringBuilder()
        corpus.forEachIndexed { i, (exp, m) ->
            val k = Classifier.classify(m)
            val p = Parser.parse(m)
            val got = p?.type ?: "NONE"
            val bal = Parser.parseBalance(m)
            sb.append("${if (got == exp) "ok  " else "DIFF"} #$i exp=$exp got=$got amt=${p?.amount} party='${p?.party}' kind=$k bal=$bal | $m\n")
        }
        val d = File("build/render-out"); d.mkdirs(); File(d, "corpus.txt").writeText(sb.toString())
    }
}
