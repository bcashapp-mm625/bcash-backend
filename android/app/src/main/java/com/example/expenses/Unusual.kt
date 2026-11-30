package com.example.expenses

/** كشف العمليات غير المعتادة: صرف كبير جدا مقارنة بوسيط صرفك في آخر 90 يوم. تلميح للمراجعة بس، مش حكم. */
object Unusual {
    @Volatile var current: Set<Long> = emptySet()
    private const val DAY = 86_400_000L
    fun ids(all: List<Tx>, skip: Set<Long> = emptySet()): Set<Long> {
        val outs = all.filter { it.type == "OUT" && it.id !in skip }.sortedBy { it.date }
        val res = HashSet<Long>()
        for (t in outs) {
            val prior = outs.filter { it.date < t.date && it.date >= t.date - 90 * DAY }.map { it.amount }.sorted()
            if (prior.size < 8) continue
            val med = prior[prior.size / 2]
            if (t.amount >= 500.0 && t.amount >= 5 * med) res.add(t.id)
        }
        return res
    }
}
