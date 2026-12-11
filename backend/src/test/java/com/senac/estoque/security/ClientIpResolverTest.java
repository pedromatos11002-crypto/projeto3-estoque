package com.senac.estoque.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientIpResolverTest {
    private final ClientIpResolver resolver = new ClientIpResolver();

    @Test
    void ignoresClientControlledForwardingHeadersAndUsesSocketPeer() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.25");
        request.addHeader("X-Forwarded-For", "203.0.113.99, 198.51.100.25");
        request.addHeader("X-Real-IP", "203.0.113.98");
        request.addHeader("CF-Connecting-IP", "203.0.113.97");

        assertEquals("198.51.100.25", resolver.resolve(request));
    }

    @Test
    void returnsIpv6SocketPeerWithoutParsingHeaders() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("2001:db8::7");
        request.addHeader("X-Forwarded-For", "not-an-ip");

        assertEquals("2001:db8::7", resolver.resolve(request));
    }
}
