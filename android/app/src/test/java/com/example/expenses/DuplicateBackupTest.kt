package com.example.expenses

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class DuplicateBackupTest {
    private fun tx(date:Long)=Tx(amount=1297.5,type="IN",party="SYNTHETIC",sender="TEST",body="synthetic receipt",date=date)
    @Test fun preservesDistinctOriginalsAndDedupesOnlySameSource() {
        val dir=kotlin.io.path.createTempDirectory("backup-test").toFile()
        try {
            val f=File(dir,"originals.json")
            DuplicateBackup.append(f,tx(1000));DuplicateBackup.append(f,tx(5000));DuplicateBackup.append(f,tx(1000))
            assertEquals(2,DuplicateBackup.read(f).size)
            assertEquals(listOf(1000L,5000L),DuplicateBackup.read(f).map{it.date})
        } finally {dir.deleteRecursively()}
    }
    @Test fun corruptExistingBackupIsNeverOverwritten() {
        val dir=kotlin.io.path.createTempDirectory("backup-test").toFile()
        try {
            val f=File(dir,"originals.json");f.writeText("broken original")
            assertTrue(runCatching{DuplicateBackup.append(f,tx(1000))}.isFailure)
            assertEquals("broken original",f.readText())
        }finally{dir.deleteRecursively()}
    }
    @Test fun malformedTransactionDoesNotDisappearSilently() {
        val dir=kotlin.io.path.createTempDirectory("backup-test").toFile()
        try {
            val f=File(dir,"originals.json")
            f.writeText("{\"transactions\":[{\"date\":0,\"amount\":1,\"type\":\"IN\"}]}")
            assertTrue(runCatching{DuplicateBackup.read(f)}.isFailure)
        }finally{dir.deleteRecursively()}
    }
}
