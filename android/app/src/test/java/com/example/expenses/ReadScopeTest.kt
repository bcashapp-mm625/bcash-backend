package com.example.expenses

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * شاشة الشفافية لازم تطابق الكود: كل محفظة وكل بنك في الكود لازم يظهر في الشاشة،
 * والقايمة نفسها متولدة منهم مش مكتوبة بالإيد.
 */
class ReadScopeTest {
    @Test fun everyWalletAndBankTheCodeReadsAppearsOnTheScreen() {
        val labels = ReadScope.sources.map { it.label }.toSet()
        Wallets.all.forEach { w -> assertTrue("محفظة ناقصة من الشاشة: ${w.name}", w.name in labels) }
        Banks.all.forEach { b -> assertTrue("بنك ناقص من الشاشة: ${b.name}", b.name in labels) }
    }

    @Test fun theListIsBuiltFromTheCodeListsNotHandWritten() {
        assertEquals(Wallets.all.size + Banks.all.size, ReadScope.sources.size)
        val extra = Wallets.all + WalletInfo("محفظة اختبار", null, "")
        assertEquals(ReadScope.sources.size + 1, ReadScope.sources(extra, Banks.all).size)
        assertTrue(ReadScope.sources(extra, Banks.all).any { it.label == "محفظة اختبار" })
    }

    @Test fun theScreenCoversWhatIsRecordedSentIgnoredAndKept() {
        assertEquals(5, ReadScope.ignored.size)
        assertTrue(ReadScope.recorded.isNotEmpty())
        assertTrue(ReadScope.uploaded.isNotEmpty())
        assertTrue(ReadScope.localOnly.isNotEmpty())
        // اللي بيتبعت لازم يذكر نص الرسالة، لأن Api.pushTransactions بيبعته فعلًا
        assertTrue(ReadScope.uploaded.any { it.contains("نص الرسالة") })
    }
}
