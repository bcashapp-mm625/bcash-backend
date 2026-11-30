package com.example.expenses

import org.junit.Assert.*
import org.junit.Test

class NetMsgTest {
    @Test fun dns() { assertTrue(NetMsg.friendly(java.net.UnknownHostException("x")).contains("dns.google")) }
    @Test fun timeout() { assertTrue(NetMsg.friendly(java.net.SocketTimeoutException()).contains("اتأخر")) }
    @Test fun other() { assertTrue(NetMsg.friendly(RuntimeException("boom")).contains("boom")) }
    @Test fun backoff() { assertEquals(2, NetMsg.DELAYS.size); assertTrue(NetMsg.DELAYS[0] < NetMsg.DELAYS[1]) }
}
