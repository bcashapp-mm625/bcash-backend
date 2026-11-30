package com.example.expenses

object Dedup {
    /** Possible matches only, never proof and never auto-deleted. */
    fun possiblePairs(list: List<Tx>): List<Pair<Tx,Tx>> {
        val last=HashMap<String,Tx>(); val out=ArrayList<Pair<Tx,Tx>>()
        for(t in list.filter { !it.body.startsWith("[يدوي]") && !it.body.startsWith("csv|") && !it.body.startsWith("json|") }.sortedBy { it.date }) {
            val k="${t.sender}|${t.body}|${t.type}|${t.amount}|${t.party}"
            val a=last[k]
            if(a!=null && t.date-a.date<=10*60_000L) out.add(a to t)
            last[k]=t
        }
        return out
    }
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
