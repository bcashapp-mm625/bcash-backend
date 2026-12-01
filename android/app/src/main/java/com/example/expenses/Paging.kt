package com.example.expenses

/** عرض الرسايل على صفحات: البحث والفلترة والاستبعاد بيتطبقوا على القايمة كلها الأول، وبعدين بنعرض صفحة. */
object Paging {
    const val PAGE = 50
    fun page(all: List<Tx>, shown: Int): List<Tx> = if (shown <= 0) emptyList() else all.take(shown)
    fun next(shown: Int, total: Int): Int = minOf(shown + PAGE, total)
    fun remaining(all: List<Tx>, shown: Int): Int = (all.size - page(all, shown).size).coerceAtLeast(0)
}
