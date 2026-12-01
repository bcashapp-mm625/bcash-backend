package com.example.expenses

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** الصفحات: الفلترة والاستبعاد بيتطبقوا قبل التقسيم، والاستبعاد مايظهرش في أي صفحة. */
class PagingTest {
    private fun row(i: Int, type: String) = Tx(amount = i.toDouble(), type = type, party = "", sender = "S", body = "b$i", date = 1_700_000_000_000L + i, id = i.toLong())

    @Test fun firstPageIsOnePageWorth() {
        val all = (1..120).map { row(it, "OUT") }
        assertEquals(Paging.PAGE, Paging.page(all, Paging.PAGE).size)
        assertEquals(120, Paging.page(all, 1000).size)
        assertEquals(0, Paging.page(all, 0).size)
    }

    @Test fun nextPageNeverGoesPastTheEnd() {
        assertEquals(Paging.PAGE * 2, Paging.next(Paging.PAGE, 120))
        assertEquals(120, Paging.next(Paging.PAGE * 2, 120))
        assertEquals(0, Paging.remaining((1..50).map { row(it, "OUT") }, Paging.PAGE))
        assertEquals(70, Paging.remaining((1..120).map { row(it, "OUT") }, Paging.PAGE))
    }

    @Test fun filterAndSearchApplyBeforePaging() {
        val all = (1..120).map { row(it, if (it % 2 == 0) "IN" else "OUT") }
        val filtered = all.filter { it.type == "OUT" }
        val first = Paging.page(filtered, Paging.PAGE)
        assertEquals(50, first.size)
        assertTrue("كله صرف", first.all { it.type == "OUT" })
        val searched = all.filter { it.body.contains("11") }
        assertEquals(searched.size, Paging.page(searched, 1000).size)
        assertTrue(Paging.page(searched, Paging.PAGE).size <= Paging.PAGE)
    }

    @Test fun excludedRowsNeverAppearOnAnyPage() {
        val all = (1..120).map { row(it, "OUT") }
        val excluded = setOf(all[0], all[51], all[119]).map { DupReview.keyOf(it) }.toSet()
        val visible = all.filter { DupReview.keyOf(it) !in excluded }
        val p1 = Paging.page(visible, Paging.PAGE)
        val p2 = Paging.page(visible, Paging.next(Paging.PAGE, visible.size))
        assertFalse(p1.any { DupReview.keyOf(it) in excluded })
        assertFalse(p2.any { DupReview.keyOf(it) in excluded })
        assertEquals(minOf(visible.size, Paging.PAGE * 2), p2.size)
        assertEquals("الصفحة الأخيرة بتوصل لآخر صف", visible.size, Paging.page(visible, 1000).size)
    }
}
