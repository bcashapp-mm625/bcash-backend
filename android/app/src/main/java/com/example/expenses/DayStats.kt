package com.example.expenses

import java.util.Calendar

object DayStats {
    private fun key(ts: Long): Long { val c = Calendar.getInstance(); c.timeInMillis = ts; return c.get(Calendar.YEAR) * 1000L + c.get(Calendar.DAY_OF_YEAR) }
    /** عدد الأيام اللي فيها صرف. */
    fun spendDays(out: List<Tx>): Int = out.map { key(it.date) }.toSet().size
    /** أيام من غير صرف = أيام الفترة ناقص أيام الصرف (مش أقل من صفر). */
    fun noSpendDays(periodDays: Int, out: List<Tx>): Int = (periodDays - spendDays(out)).coerceAtLeast(0)
    /** أكتر يوم صرف: إجمالي اليوم. */
    fun topDayTotal(out: List<Tx>): Double = out.groupBy { key(it.date) }.values.maxOfOrNull { d -> d.sumOf { it.amount } } ?: 0.0
    /** أكتر يوم في الأسبوع صرف فيه (Calendar.DAY_OF_WEEK) بإجمالي الصرف، أو null لو مفيش صرف. */
    fun topWeekday(out: List<Tx>): Pair<Int, Double>? =
        out.groupBy { val c = Calendar.getInstance(); c.timeInMillis = it.date; c.get(Calendar.DAY_OF_WEEK) }
            .mapValues { e -> e.value.sumOf { it.amount } }.maxByOrNull { it.value }?.toPair()
    fun weekdayName(d: Int) = when (d) { Calendar.SATURDAY -> "السبت"; Calendar.SUNDAY -> "الأحد"; Calendar.MONDAY -> "الاتنين"; Calendar.TUESDAY -> "التلات"; Calendar.WEDNESDAY -> "الأربع"; Calendar.THURSDAY -> "الخميس"; else -> "الجمعة" }
    /** نسبة الادخار % = (دخل - صرف) / دخل. null لو مفيش دخل (مفيش أساس للحساب). */
    fun savingsRate(income: Double, expense: Double): Int? = if (income <= 0.0) null else Math.round((income - expense) / income * 100).toInt()
    /** أطول فترة أيام متتالية من غير صرف بين أول وآخر يوم فيه صرف في القايمة. 0 لو أقل من يومين صرف. */
    fun longestGap(out: List<Tx>): Int {
        val days = out.map { val c = Calendar.getInstance(); c.timeInMillis = it.date; c.set(Calendar.HOUR_OF_DAY, 12); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0); c.timeInMillis }.toSortedSet().toList()
        if (days.size < 2) return 0
        return days.zipWithNext { a, b -> Math.round((b - a) / 86_400_000.0).toInt() - 1 }.max().coerceAtLeast(0)
    }
    fun partOf(ts: Long): String { val c = Calendar.getInstance(); c.timeInMillis = ts; val h = c.get(Calendar.HOUR_OF_DAY); return when (h) { in 5..11 -> "الصبح"; in 12..16 -> "بعد الضهر"; in 17..21 -> "المسا"; else -> "بالليل" } }
    /** أكتر فترة في اليوم بتصرف فيها (حسب إجمالي المبلغ) أو null. */
    fun topPartOfDay(out: List<Tx>): String? = out.groupBy { partOf(it.date) }.mapValues { e -> e.value.sumOf { it.amount } }.maxByOrNull { it.value }?.key
    /** متوسط الصرف في الأيام اللي فيها صرف بس. 0 لو مفيش صرف. */
    fun avgPerSpendDay(out: List<Tx>): Double { val n = spendDays(out); return if (n == 0) 0.0 else out.sumOf { it.amount } / n }
}
