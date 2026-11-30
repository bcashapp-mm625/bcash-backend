package com.example.expenses

object Dedup {
    /** معرفات التكرار: نفس المرسل والنص في نطاق windowMs من أول نسخة. العمليات اليدوي مش بتتمسح. بتسيب الأقدم. */
    fun duplicateIds(list: List<Tx>, windowMs: Long): List<Long> {
        val out = ArrayList<Long>()
        val lastKept = HashMap<String, Long>()
        for (t in list.filter { !it.body.startsWith("[يدوي]") }.sortedWith(compareBy({ it.date }, { it.id }))) {
            val k = t.sender + "\u0001" + t.body
            val prev = lastKept[k]
            if (prev != null && t.date - prev <= windowMs) out.add(t.id) else lastKept[k] = t.date
        }
        return out
    }
}
