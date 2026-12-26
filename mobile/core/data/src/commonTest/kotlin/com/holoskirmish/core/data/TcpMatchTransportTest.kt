package com.holoskirmish.core.data

import com.holoskirmish.core.ports.MatchTransportPort
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.*

class TcpMatchTransportTest {

    @Test
    fun testTcpTransportLoopback() = runBlocking {
        val transport: MatchTransportPort = TcpMatchTransport()
        val port = transport.startHost("match-1", "HostTest", "secret-token", 0)
        assertTrue(port > 0)

        val hosts = transport.discoveredHosts.first { it.isNotEmpty() }
        assertEquals(1, hosts.size)
        assertEquals("match-1", hosts[0].matchId)

        val connected = transport.connectToHost("127.0.0.1", hosts[0].tcpPort, "secret-token")
        assertTrue(connected)
        assertTrue(transport.connected.value)

        val testPayload = "Hello HoloSkirmish LAN".encodeToByteArray()
        val sent = transport.sendToHost(testPayload)
        assertTrue(sent)

        transport.disconnect()
        transport.stopHost()
    }
}
