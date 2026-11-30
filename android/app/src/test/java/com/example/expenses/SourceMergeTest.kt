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
}
