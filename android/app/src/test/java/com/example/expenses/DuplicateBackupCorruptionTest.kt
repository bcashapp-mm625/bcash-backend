package com.example.expenses

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Corruption cases for the private recovery journal. Synthetic rows only; nothing uploaded. */
class DuplicateBackupCorruptionTest {
    private fun tx(date: Long) = Tx(amount = 1297.5, type = "IN", party = "SYNTHETIC", sender = "TEST", body = "synthetic receipt", date = date)

    private fun withDir(block: (File) -> Unit) {
        val dir = kotlin.io.path.createTempDirectory("backup-corrupt").toFile()
        try { block(dir) } finally { dir.deleteRecursively() }
    }

    @Test fun truncatedJsonIsRefusedAndLeftUntouched() = withDir { dir ->
        val f = File(dir, "originals.json")
        val original = "{\"transactions\":[{\"date\":1000,\"amount\":1297.5,\"type\":\"IN\",\"party\":\"SYNTHETIC\",\"sender\":\"TEST\",\"body\":\"synthetic receipt\"}"
        f.writeText(original)
        assertTrue(runCatching { DuplicateBackup.read(f) }.isFailure)
        assertTrue(runCatching { DuplicateBackup.append(f, tx(2000)) }.isFailure)
        assertEquals(original, f.readText())
    }

    @Test fun emptyFileIsRefusedAndLeftUntouched() = withDir { dir ->
        val f = File(dir, "originals.json")
        f.writeText("")
        assertTrue(runCatching { DuplicateBackup.read(f) }.isFailure)
        assertTrue(runCatching { DuplicateBackup.append(f, tx(2000)) }.isFailure)
        assertEquals("", f.readText())
    }

    @Test fun missingTransactionsKeyIsRefused() = withDir { dir ->
        val f = File(dir, "originals.json")
        val original = "{\"rows\":[]}"
        f.writeText(original)
        assertTrue(runCatching { DuplicateBackup.read(f) }.isFailure)
        assertTrue(runCatching { DuplicateBackup.append(f, tx(2000)) }.isFailure)
        assertEquals(original, f.readText())
    }

    @Test fun corruptJournalAfterGoodWritesIsNeverOverwritten() = withDir { dir ->
        val f = File(dir, "originals.json")
        DuplicateBackup.append(f, tx(1000))
        DuplicateBackup.append(f, tx(5000))
        val good = f.readText()
        assertEquals(2, DuplicateBackup.read(f).size)
        // Damage the file the way a half-written or truncated write would.
        f.writeText(good.dropLast(good.length / 3))
        val damaged = f.readText()
        assertTrue(runCatching { DuplicateBackup.append(f, tx(9000)) }.isFailure)
        assertEquals(damaged, f.readText())
        assertFalse(File(dir, "originals.json.tmp").exists())
    }

    @Test fun successfulAppendLeavesNoTempFileAndKeepsBothOriginals() = withDir { dir ->
        val f = File(dir, "originals.json")
        DuplicateBackup.append(f, tx(1000))
        DuplicateBackup.append(f, tx(5000))
        assertFalse(File(dir, "originals.json.tmp").exists())
        assertEquals(listOf(1000L, 5000L), DuplicateBackup.read(f).map { it.date })
    }

    @Test fun sameSourceDuplicateIsDedupedButDifferentAmountsAreKept() = withDir { dir ->
        val f = File(dir, "originals.json")
        DuplicateBackup.append(f, tx(1000))
        DuplicateBackup.append(f, tx(1000))
        assertEquals(1, DuplicateBackup.read(f).size)
        DuplicateBackup.append(f, Tx(amount = 250.0, type = "OUT", party = "SYNTHETIC", sender = "TEST", body = "synthetic debit", date = 1000))
        assertEquals(2, DuplicateBackup.read(f).size)
    }
}
