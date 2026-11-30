package com.example.expenses

import android.content.Context

data class Bank(val name: String, val ids: List<String>)

/** البنوك المصرية ومعرفات المرسل المعروفة (أفضل معلومة متاحة، مش مؤكدة من البنوك؛ لو مرسل بنكك مش هنا اختاره من المرسلين المكتشفين). */
object Banks {
    val all = listOf(
        Bank("بنك مصر", listOf("banquemisr", "banque misr", "misr", "bm")),
        Bank("البنك الأهلي المصري", listOf("nbe", "ahly", "nationalbank", "nbeegypt")),
        Bank("البنك التجاري الدولي CIB", listOf("cib", "cibeg")),
        Bank("بنك القاهرة", listOf("banqueducaire", "bdc", "cairobank")),
        Bank("QNB مصر", listOf("qnb", "qnbalahli")),
        Bank("بنك الإسكندرية", listOf("alexbank", "alexandriabank")),
        Bank("HSBC مصر", listOf("hsbc")),
        Bank("بنك أبوظبي الأول FAB", listOf("fab", "firstabudhabi")),
        Bank("بنك فيصل الإسلامي", listOf("faisalbank", "faisal", "fibe")),
        Bank("بنك التعمير والإسكان HDB", listOf("hdb", "hdbank")),
        Bank("البنك العربي الأفريقي AAIB", listOf("aaib")),
        Bank("بنك قناة السويس", listOf("scbank", "suezcanalbank")),
        Bank("البنك المصري الخليجي EGBANK", listOf("egbank")),
        Bank("المصرف المتحد", listOf("ub", "unitedbank")),
        Bank("بنك الكويت الوطني NBK", listOf("nbk")),
        Bank("بنك التنمية الصناعية IDB", listOf("idb")),
        Bank("بنك البركة", listOf("albaraka", "barakabank")),
        Bank("SAIB", listOf("saib")),
        Bank("بنك ADIB مصر", listOf("adib")),
        Bank("بنك بلوم BLOM", listOf("blom")),
        Bank("البنك العقاري المصري العربي", listOf("arebank", "ereb")),
        Bank("بنك الاستثمار العربي", listOf("aib")),
        Bank("فوري", listOf("fawry", "fawrypay")),
        Bank("ڤاليو valU", listOf("valu")),
        Bank("سوهولة Souhoola", listOf("souhoola")),
        Bank("كونتكت Contact", listOf("contact", "contactpay")),
        Bank("ميزة Mogo/Aman", listOf("aman", "amanpay")),
        Bank("ميزة MNT-Halan", listOf("halan", "mnthalan")),
        Bank("بنك الشركة المصرفية العربية الدولية SAIB", listOf("saibbank"))
    )
    fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
    /** اسم البنك من اسم المرسل (مطابقة تامة للمعرفات القصيرة، أو احتواء للطويلة). مش من نص الرسالة. */
    fun detect(sender: String): String? {
        val n = norm(sender); if (n.isEmpty() || n.all { it.isDigit() }) return null
        return all.firstOrNull { b -> b.ids.any { id -> val i = norm(id); n == i || (i.length >= 5 && n.contains(i)) } }?.name
    }
    /** مرسلين نصيين (مش أرقام موبايل) من الرسائل، مرتبين بعدد الرسائل */
    fun senders(all: List<String>): List<Pair<String, Int>> =
        all.filter { s -> val n = norm(s); n.isNotEmpty() && !n.all { it.isDigit() } }.groupingBy { it.trim() }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value }
}
