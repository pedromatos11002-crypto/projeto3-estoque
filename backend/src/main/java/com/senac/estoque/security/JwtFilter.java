package com.senac.estoque.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import com.senac.estoque.model.Usuario;
import com.senac.estoque.security.TenantContext;
import com.senac.estoque.repository.UsuarioRepository;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

@Component
public class JwtFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final UsuarioRepository usuarioRepository;
    private final JwtCookieService jwtCookieService;

    public JwtFilter(JwtUtil jwtUtil, UsuarioRepository usuarioRepository,
                     JwtCookieService jwtCookieService) {
        this.jwtUtil = jwtUtil;
        this.usuarioRepository = usuarioRepository;
        this.jwtCookieService = jwtCookieService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
        try {
            String token = jwtCookieService == null ? null : jwtCookieService.getToken(request);
            if (token != null && !token.isBlank()) {
                try {
                    Jws<Claims> claims = jwtUtil.validateToken(token);
                    TenantContext.setBootstrapTenant();
                    Usuario user = usuarioRepository.findByEmailIgnoreCase(claims.getBody().getSubject())
                            .filter(Usuario::isAtivo)
                            .orElse(null);
                    TenantContext.clear();
                    if (user != null) {
                        String role = JwtUtil.normalizeRole(user.getPerfil());
                        if ((role.equals("ADMIN") || role.equals("FUNCIONARIO")) && user.getEmpresa() != null) {
                            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                                    user.getEmail(), null,
                                    List.of(new SimpleGrantedAuthority("ROLE_" + role))
                            );
                            SecurityContextHolder.getContext().setAuthentication(auth);
                            TenantContext.set(user.getEmpresa().getId());
                        }
                    }
                } catch (JwtException | IllegalArgumentException ex) {
                    SecurityContextHolder.clearContext();
                    TenantContext.clear();
                }
            }
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
            SecurityContextHolder.clearContext();
        }
    }
}
