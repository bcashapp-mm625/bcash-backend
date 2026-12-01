package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class PartyCleanTest {
    @Test fun englishPartyStopsBeforeBalanceWord() = assertEquals("Ahmed", Parser.parse("You have received EGP 500.00 from Ahmed. Balance EGP 1,200.00")!!.party)
    @Test fun merchantAfterLesalehIsTheParty() = assertEquals("شركة الكهرباء", Parser.parse("تم خصم 75 جنيه من محفظتك لصالح شركة الكهرباء. رصيدك 925")!!.party)
    @Test fun selfAccountIsNotAParty() {
        assertEquals("", Parser.parse("تم تحويل مبلغ 150 جنيه من حسابك رقم ****1234")!!.party)
        assertEquals("", Parser.parse("Salary credited EGP 12,000.00 to your account")!!.party)
    }
    @Test fun normalNamesUnchanged() {
        assertEquals("احمد علي", Parser.parse("تم استلام مبلغ 1,250.50 جنيه من احمد علي رصيدك الحالي 3,400.00 جنيه")!!.party)
        assertEquals("Mohamed", Parser.parse("Received EGP 1000 from Mohamed")!!.party)
        assertEquals("محمد", Parser.parse("تم تحويل ٥٠٠ جنيه إلى محمد")!!.party)
    }
}
