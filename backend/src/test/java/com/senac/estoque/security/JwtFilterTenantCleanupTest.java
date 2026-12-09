package com.senac.estoque.security;

import com.senac.estoque.repository.UsuarioRepository;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtFilterTenantCleanupTest {

    @Test
    void clearsTenantContextWhenRequestChainThrows() {
        JwtFilter filter = new JwtFilter(null, (UsuarioRepository) null, null);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThrows(ServletException.class, () -> filter.doFilterInternal(request, response,
                (servletRequest, servletResponse) -> {
                    TenantContext.set(42L);
                    throw new ServletException("expected test exception");
                }));

        assertNull(TenantContext.get());
        assertThrows(IllegalStateException.class, TenantContext::resolveTenantIdentifier);
    }
}
