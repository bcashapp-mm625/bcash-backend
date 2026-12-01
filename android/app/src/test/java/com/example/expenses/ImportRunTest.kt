package com.example.expenses

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ImportRunTest {
    @Test fun labels() {
        assertEquals("", ImportRun.label(ImportState.Idle))
        assertEquals("جاري القراءة... 50 من 400", ImportRun.label(ImportState.Running(50, 400)))
        assertEquals("جاري القراءة...", ImportRun.label(ImportState.Running(0, 0)))
        assertEquals("لقينا 3 رسالة جديدة من 120 اتقرت", ImportRun.label(ImportState.Done(3, 120)))
        assertTrue(ImportRun.label(ImportState.Done(0, 120)).contains("مفيش عمليات جديدة"))
        assertTrue(ImportRun.label(ImportState.Failed("x")).contains("فشل"))
    }
    @Test fun fractionClamped() {
        assertEquals(0.5f, ImportRun.fraction(ImportState.Running(50, 100)), 0.001f)
        assertEquals(1f, ImportRun.fraction(ImportState.Running(150, 100)), 0.001f)
        assertEquals(0f, ImportRun.fraction(ImportState.Running(5, 0)), 0.001f)
    }
    @Test fun runSuccessReportsProgressThenDone() {
        ImportRun.state.value = ImportState.Idle
        val seen = ArrayList<ImportState>()
        runBlocking { ImportRun.run { p -> p(10, 100); seen.add(ImportRun.state.value); p(100, 100); 4 } }
        assertEquals(ImportState.Running(10, 100), seen[0])
        assertEquals(ImportState.Done(4, 100), ImportRun.state.value)
    }
    @Test fun runFailureShowsError() {
        ImportRun.state.value = ImportState.Idle
        runBlocking { ImportRun.run { throw IllegalStateException("boom") } }
        assertEquals(ImportState.Failed("boom"), ImportRun.state.value)
    }
    @Test fun secondRunIgnoredWhileRunning() {
        ImportRun.state.value = ImportState.Running(1, 2)
        var called = false
        runBlocking { ImportRun.run { called = true; 0 } }
        assertFalse(called)
        ImportRun.state.value = ImportState.Idle
    }
    @Test fun closedWallets() {
        assertEquals(listOf("بنك مصر", "فودافون كاش"), ImportRun.closedWallets(setOf("فودافون كاش", "بنك مصر", "CIB"), setOf("CIB")))
        assertTrue(ImportRun.closedWallets(setOf("CIB"), setOf("CIB")).isEmpty())
        assertTrue(ImportRun.closedWallets(emptySet(), emptySet()).isEmpty())
    }
    @Test fun skipKeyForOtpIsAd() {
        assertEquals("ad", Importer.skipKey("Your OTP is 556677. Do not share it with anyone"))
        assertEquals("ad", Importer.skipKey("كود التحقق الخاص بك هو 482913. لا تشاركه مع أحد"))
    }
    @Test fun skipLineFormatsOnlyNonZero() {
        assertEquals("", ImportRun.skipLine(emptyMap()))
        assertEquals("", ImportRun.skipLine(mapOf("ad" to 0)))
        assertEquals("اللي اتخطيناه: 4 إعلان أو رمز تحقق، 2 اتسجلت قبل كده أو في المراجعة", ImportRun.skipLine(mapOf("dupOrReview" to 2, "ad" to 4)))
    }
    @Test fun doneCarriesSkips() {
        ImportRun.state.value = ImportState.Idle
        runBlocking { ImportRun.run({ mapOf("ad" to 3) }) { 1 } }
        assertEquals(ImportState.Done(1, 0, mapOf("ad" to 3)), ImportRun.state.value)
    }
}
