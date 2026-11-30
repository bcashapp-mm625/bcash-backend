package com.example.expenses
import org.junit.Assert.*
import org.junit.Test
class SmsIdentityTest {
    @Test fun inboxProviderAliasesPreventOldReceiptCopyReimport() {
        val existing=2000L
        assertTrue(existing in SmsIdentity.timestamps(1000,2000))
        assertFalse(1500L in SmsIdentity.timestamps(1000,2000))
    }
    @Test fun missingReceiptNeverCreatesTimeWindow() {
        assertEquals(listOf(1000L),SmsIdentity.timestamps(1000,null))
        assertEquals(listOf(1000L),SmsIdentity.timestamps(1000,0))
        assertEquals(listOf(1000L),SmsIdentity.timestamps(1000,1000))
    }
}
