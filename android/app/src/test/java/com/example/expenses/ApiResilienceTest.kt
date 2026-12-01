package com.example.expenses

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Synthetic resilience checks for the parts of upload/sync that are pure: idempotency key and response decoding. */
class ApiResilienceTest {
    private val a = Tx(id = 1, amount = 10.0, type = "OUT", party = "p", sender = "S", body = "synthetic body", date = 1000)

    @Test fun cidIsStableSoARetriedUploadIsTheSameRow() {
        assertEquals(Api.cid(a), Api.cid(a.copy(id = 99, amount = 10.0)))
        assertEquals(40, Api.cid(a).length)
        assertTrue(Api.cid(a).all { it in "0123456789abcdef" })
    }
    @Test fun cidIgnoresLocalOnlyFields() {
        assertEquals(Api.cid(a), Api.cid(a.copy(phone = "01000000000", party = "other")))
    }
    @Test fun cidDiffersForDifferentMessages() {
        assertNotEquals(Api.cid(a), Api.cid(a.copy(date = 1001)))
        assertNotEquals(Api.cid(a), Api.cid(a.copy(body = "synthetic body 2")))
        assertNotEquals(Api.cid(a), Api.cid(a.copy(sender = "T")))
    }
    @Test fun emptyOrMissingItemsDecodeToEmptyList() {
        assertTrue(Api.parseTxItems(JSONObject()).isEmpty())
        assertTrue(Api.parseTxItems(JSONObject("""{"items":[]}""")).isEmpty())
        assertTrue(Api.parseFeedTxs(JSONObject()).isEmpty())
    }
    @Test fun badTimestampDoesNotDropTheRow() {
        val r = JSONObject("""{"items":[{"seq":5,"phone":"010","amount":12.5,"kind":"IN","party":"p","sender":"S","ts":"not-a-date","cid":"abc"}]}""")
        val x = Api.parseTxItems(r).single()
        assertEquals(0L, x.ts)
        assertEquals(12.5, x.amount, 0.001)
        assertEquals("abc", x.cid)
    }
    @Test fun goodTimestampIsDecoded() {
        val r = JSONObject("""{"items":[{"seq":1,"amount":1,"kind":"OUT","ts":"1970-01-01T00:00:01Z"}]}""")
        assertEquals(1000L, Api.parseTxItems(r).single().ts)
    }
    @Test fun missingCidDecodesToBlankSoMergeDoesNotGuess() {
        val r = JSONObject("""{"items":[{"seq":1,"amount":1,"kind":"OUT"}]}""")
        assertEquals("", Api.parseTxItems(r).single().cid)
    }
    @Test fun retryScheduleIsBoundedAndIncreasing() {
        assertTrue(NetMsg.DELAYS.sum() <= 10_000L)
        assertEquals(NetMsg.DELAYS.sorted(), NetMsg.DELAYS.toList())
    }
    @Test fun networkErrorsAreDistinctFromServerRefusals() {
        assertTrue(Api.NetErr("x") is Api.Err)
        assertFalse(Api.Err("x") is Api.NetErr)
    }
}
