package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class SourceMergeTest {
    private val a=Tx(id=1,amount=1297.5,type="IN",party="SYNTHETIC",sender="TEST",body="synthetic income",date=100000,phone="01000000000")
    private fun remote(t:Tx,phone:String)=Api.RTx(10,phone,t.amount,t.type,t.party,t.sender,t.date,Api.cid(t))
    @Test fun localPlusRemoteDifferentNumberIsOne() {
        assertEquals(0,SourceMerge.withoutLocalEchoes(listOf(remote(a,"+201000000000")),listOf(a)).size)
        assertEquals(0,SourceMerge.withoutLocalEchoes(listOf(remote(a,"01100000000")),listOf(a)).size)
    }
    @Test fun identicalRealTransfersDifferentSourceTimesStay() {
        val b=a.copy(date=a.date+1000)
        assertEquals(1,SourceMerge.withoutLocalEchoes(listOf(remote(b,b.phone)),listOf(a)).size)
    }
    @Test fun missingCidDoesNotCauseGuessing() {
        assertEquals(1,SourceMerge.withoutLocalEchoes(listOf(remote(a,a.phone).copy(cid="")),listOf(a)).size)
    }
    @Test fun differentMessageAtSameTimeStays() {
        assertEquals(1,SourceMerge.withoutLocalEchoes(listOf(remote(a.copy(body="different message"),a.phone)),listOf(a)).size)
    }
    @Test fun mergedConsumersShareOneSource() {
        val merged=SourceMerge.merge(listOf(a),listOf(remote(a,"01100000000")))
        assertEquals(1,merged.size)
        assertEquals(1297.5,merged.filter{it.type=="IN"}.sumOf{it.amount},0.001)
        assertEquals(0,Reconcile.gaps(merged).size)
        val b=a.copy(id=2,date=a.date+1000)
        val separate=SourceMerge.merge(listOf(a),listOf(remote(b,"01100000000")))
        assertEquals(2,separate.size)
        assertEquals(2595.0,separate.sumOf{it.amount},0.001)
    }
    @Test fun localArrivingAfterRemoteRefreshRecomputesEcho() {
        val r=listOf(remote(a,"01100000000"))
        assertEquals(1,SourceMerge.merge(emptyList(),r).size)
        assertEquals(1,SourceMerge.merge(listOf(a),r).size)
    }
    @Test fun reconcileAndCountUseExactSourceNotPhoneAttribution() {
        val t=a.copy(sender="Vodafone",body="تم استلام 1297.50 جنيه رصيدك 1305.14")
        val r=remote(t,"01100000000")
        val merged=SourceMerge.merge(listOf(t),listOf(r))
        assertEquals(1,merged.size)
        assertEquals(1297.5,merged.sumOf{it.amount},0.001)
        assertTrue(Reconcile.gaps(merged).isEmpty())
        // Historical local duplicates remain visible for explicit review,
        // rather than silently assuming two real transfers are one.
        val localDuplicate=t.copy(id=2,date=t.date+1000)
        val historical=SourceMerge.merge(listOf(t,localDuplicate),emptyList())
        assertEquals(2,historical.size)
        val gap=Reconcile.gaps(historical).single()
        assertEquals(-1297.5,gap.diff,0.001)
    }
}
