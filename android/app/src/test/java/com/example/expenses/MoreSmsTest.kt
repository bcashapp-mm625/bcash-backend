package com.example.expenses
import org.junit.Assert.*
import org.junit.Test

class MoreSmsTest {
    private fun tx(m: String, type: String, amt: Double) { val p = Parser.parse(m); assertNotNull("null: $m", p); assertEquals("type: $m", type, p!!.type); assertEquals("amt: $m", amt, p.amount, 0.001) }
    private fun no(m: String) { assertNull("should be ignored: $m", Parser.parse(m)) }
    @Test fun realish() {
        tx("تم تحويل مبلغ 250.00 جنيه من محفظتك الى رقم 01012345678 بنجاح. رصيدك الحالي 1,200.50 جنيه. رقم العملية 123456", "OUT", 250.0)
        tx("تم استلام مبلغ 500.00 جنيه من رقم 01123456789 المسجل بإسم Ahmed Ali على محفظتك. رصيدك الحالي 900 جنيه", "IN", 500.0)
        tx("تم سحب مبلغ 1000 جنيه من حسابك عن طريق ماكينة ATM. رصيدك 4,000 جنيه", "OUT", 1000.0)
        tx("تم إيداع مبلغ 2,000 جنيه في حسابك رقم xxx1234 بتاريخ 29-11-2026", "IN", 2000.0)
        tx("تم خصم 35.00 جنيه من محفظتك لشراء باقة انترنت. رصيدك الحالي 120.00 جنيه", "OUT", 35.0)
        tx("تم دفع فاتورة 150 جنيه بنجاح. رقم المرجع 998877", "OUT", 150.0)
        tx("You have sent EGP 100.00 to 01012345678. Your balance is EGP 50.00. Ref 12345", "OUT", 100.0)
        tx("You have received EGP 300.00 from 01212345678. Your balance is EGP 450.00", "IN", 300.0)
        tx("Credit card purchase of EGP 450.00 at AMAZON approved. Ref 556677", "OUT", 450.0)
    }
    @Test fun ignored() {
        no("كود التفعيل 5566 لا تشاركه مع احد")
        no("عرض خاص! اشحن 50 جنيه واحصل على 100 ميجا هدية")
        no("خصم 20% على جميع المشتريات حتى نهاية الشهر. للمزيد www.shop.example")
        no("Win a free iPhone! Send 10 EGP now")
        no("رصيدك غير كاف لإتمام العملية 100 جنيه")
        no("طلب تحويل 200 جنيه من احمد بانتظار موافقتك")
        no("مرحبا بك في خدمة المحفظة الالكترونية. حمل التطبيق الان")
        no("تذكير: موعد سداد القسط 500 جنيه يوم 5 ديسمبر")
        no("قم بتحويل 1000 جنيه واحصل على 50 جنيه كاش باك")
        no("باقتك على وشك الانتهاء، جدد الان بـ 100 جنيه")
    }
}
