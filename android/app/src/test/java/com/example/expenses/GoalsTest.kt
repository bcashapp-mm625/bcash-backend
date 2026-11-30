package com.example.expenses
import org.junit.Assert.*
import org.junit.Test
class GoalsTest {
    @Test fun roundTrip() { val l = listOf(Goal("موبايل \"جديد\"", 5000.0, 1250.0), Goal("سفر", 100.0, 0.0)); assertEquals(l, Goals.decode(Goals.encode(l))) }
    @Test fun percent() { assertEquals(25, Goals.percent(Goal("a", 100.0, 25.0))); assertEquals(100, Goals.percent(Goal("a", 100.0, 500.0))); assertEquals(0, Goals.percent(Goal("a", 0.0, 5.0))) }
    @Test fun badJson() { assertTrue(Goals.decode("xx").isEmpty()) }
}
class ReviewStoreTest {
    @Test fun roundTrip() { val l = listOf(ReviewItem("VF-Cash", "نص\nبسطرين 100 جنيه", 5L), ReviewItem("NBE", "x", 9L)); assertEquals(l, ReviewStore.decode(ReviewStore.encode(l))) }
    @Test fun firstAmount() {
        assertEquals(100.0, Parser.firstAmount("تم تجديد باقة فليكس 100 بقيمة 100 جنيه. رصيدك 50 جنيه")!!, 0.0)
        assertEquals(100.0, Parser.firstAmount("العملية رقم 123 تم الغاؤها وإعادة 100 جنيه الى رصيدك")!!, 0.0)
    }
}
