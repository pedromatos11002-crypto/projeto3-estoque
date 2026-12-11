package com.senac.estoque.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/** Uses socket metadata until trusted proxy CIDRs are explicitly configured and verified. */
@Component
public class ClientIpResolver {
    public String resolve(HttpServletRequest request) {
        String peerAddress = request.getRemoteAddr();
        return peerAddress == null || peerAddress.isBlank() ? "unknown" : peerAddress.trim();
    }
}
