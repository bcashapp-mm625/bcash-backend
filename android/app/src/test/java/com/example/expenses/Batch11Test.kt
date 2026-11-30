package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class Batch11Test {
    @Test fun csv() {
        val t = "\uFEFFالتاريخ,النوع,المبلغ,الطرف,المرسل,الرقم,الوسوم,الملاحظة\n2026-01-05 14:30,صرف,150.50,\"محل, كبير\",CIB,0100,,\n2026-01-06 09:00,دخل,2000.00,مرتب,CIB,0100,,\nbad,row\n"
        val l = B11.parseCsv(t)
        assertEquals(2, l.size)
        assertEquals("محل, كبير", l[0].party); assertEquals("OUT", l[0].type); assertEquals(150.5, l[0].amount, 0.001); assertEquals("IN", l[1].type)
    }
    @Test fun splitQuotes() { assertEquals(listOf("a\"b", "c"), B11.splitCsv("x,y\n\"a\"\"b\",c\n")[1]) }
    @Test fun json() {
        val j = "{\"transactions\":[{\"date\":1000,\"type\":\"IN\",\"amount\":5.0,\"party\":\"p\",\"sender\":\"s\",\"body\":\"b\"},{\"date\":0,\"type\":\"IN\",\"amount\":5.0}]}"
        assertEquals(1, B11.parseAny(j).size)
        assertEquals(0, B11.parseJson("nope").size)
    }
    @Test fun dedupe() {
        val a = Tx(amount = 5.0, type = "IN", party = "p", sender = "s", body = "b", date = 60000)
        val b = a.copy(body = "other", sender = "x")
        assertEquals(0, B11.dedupe(listOf(b), listOf(a)).size)
        assertEquals(1, B11.dedupe(listOf(b, b), emptyList()).size)
    }
}
