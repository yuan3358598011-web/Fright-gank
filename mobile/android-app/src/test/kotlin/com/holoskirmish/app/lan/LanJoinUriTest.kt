package com.holoskirmish.app.lan

import kotlin.test.*

class LanJoinUriTest {

    @Test
    fun testEncodeAndDecode() {
        val model = LanJoinUriModel(
            ip = "192.168.1.50",
            port = 17501,
            token = "abc123token",
            name = "AlphaHost"
        )
        val encoded = LanJoinUri.encode(model)
        assertEquals("holo://join?ip=192.168.1.50&port=17501&token=abc123token&name=AlphaHost", encoded)

        val decoded = LanJoinUri.decode(encoded)
        assertNotNull(decoded)
        assertEquals("192.168.1.50", decoded.ip)
        assertEquals(17501, decoded.port)
        assertEquals("abc123token", decoded.token)
        assertEquals("AlphaHost", decoded.name)
    }

    @Test
    fun testInvalidUri() {
        assertNull(LanJoinUri.decode("http://example.com"))
        assertNull(LanJoinUri.decode("holo://join?invalid"))
    }
}
