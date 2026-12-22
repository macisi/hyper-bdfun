package com.aritxonly.bdfun.cast

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

class DlnaHostPolicyTest {

    @Test
    fun `allows private link-local loopback and ipv6 ula addresses`() {
        assertTrue(isLocalNetworkHost("192.168.1.50"))
        assertTrue(isLocalNetworkHost("10.0.0.12"))
        assertTrue(isLocalNetworkHost("172.16.4.8"))
        assertTrue(isLocalNetworkHost("169.254.1.20"))
        assertTrue(isLocalNetworkHost("127.0.0.1"))
        assertTrue(isLocalNetworkHost("[fe80::1]"))
        assertTrue(isLocalNetworkHost("[fd12:3456:789a::1]"))
    }

    @Test
    fun `rejects public ips and blank hosts`() {
        assertFalse(isLocalNetworkHost(""))
        assertFalse(isLocalNetworkHost("   "))
        assertFalse(isLocalNetworkHost("8.8.8.8"))
        assertFalse(isLocalNetworkHost("1.1.1.1"))
        assertFalse(isLocalNetworkHost("93.184.216.34"))
    }

    @Test
    fun `enforces local network restriction for http dlna endpoints`() {
        assertTrue(isAllowedDlnaEndpoint(URI("http://192.168.31.100:49152/description.xml")))
        assertFalse(isAllowedDlnaEndpoint(URI("http://8.8.8.8:8080/description.xml")))
        assertTrue(isAllowedDlnaEndpoint(URI("https://tv.local/control")))
        assertFalse(isAllowedDlnaEndpoint(URI("file:///etc/passwd")))
    }
}
