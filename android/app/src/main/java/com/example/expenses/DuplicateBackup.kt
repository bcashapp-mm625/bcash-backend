package com.example.expenses

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import org.json.JSONObject

/** Private local recovery journal. Never uploads original SMS or silently overwrites corrupt backups. */
object DuplicateBackup {
    @Synchronized fun append(file: File, transaction: Tx) {
        val existing=if(file.exists()) read(file) else emptyList()
        val all=(existing+transaction).distinctBy { "${it.sender}|${it.date}|${it.body}" }
        val bytes=B1.exportJson(all).toByteArray(Charsets.UTF_8)
        val tmp=File(file.parentFile,file.name+".tmp")
        FileOutputStream(tmp).use { it.write(bytes);it.flush();it.fd.sync() }
        check(read(tmp).size==all.size) { "Recovery backup verification failed" }
        // Same-directory atomic replace, or fail without deleting any transaction.
        Files.move(tmp.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
        check(read(file).size==all.size) { "Recovery backup verification failed" }
    }
    fun read(file: File): List<Tx> {
        val text=file.readText(Charsets.UTF_8)
        val root=JSONObject(text)
        val arr=root.getJSONArray("transactions")
        val list=B11.parseJson(text)
        require(list.size==arr.length()) { "Damaged recovery backup: refusing to discard originals" }
        return list
    }
}
