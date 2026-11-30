package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class Batch12Test {
    private val json = "[{\"name\":\"t\",\"rx\":\"تم خصم ([0-9,.]+) جنيه لصالح (\\\\S+)\",\"type\":\"OUT\",\"amount\":1,\"party\":2},{\"rx\":\"(\",\"type\":\"IN\",\"amount\":1},{\"rx\":\"x\",\"type\":\"BAD\",\"amount\":1}]"
    @Test fun parse() { assertEquals(1, RemoteRules.parseRules(json).size); assertEquals(0, RemoteRules.parseRules("zzz").size) }
    @Test fun apply() {
        val r = RemoteRules.parseRules(json)
        val p = RemoteRules.applyWith(r, "تم خصم ١,٢٥٠.٥ جنيه لصالح كارفور")
        assertNotNull(p); assertEquals(1250.5, p!!.amount, 0.001); assertEquals("OUT", p.type); assertEquals("كارفور", p.party)
        assertNull(RemoteRules.applyWith(r, "رسالة تانية"))
        assertNull(RemoteRules.applyWith(emptyList(), "تم خصم 5 جنيه لصالح x"))
    }
}
