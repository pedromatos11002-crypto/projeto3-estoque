package com.senac.estoque.security;

import com.senac.estoque.repository.UsuarioRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component("accessService")
public class AccessService {

    private final UsuarioRepository usuarioRepository;

    public AccessService(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    public boolean hasPermission(Authentication authentication, String permission) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        return usuarioRepository.findByEmailIgnoreCase(authentication.getName())
                .filter(usuario -> usuario.isAtivo()
                        && "FUNCIONARIO".equals(JwtUtil.normalizeRole(usuario.getPerfil())))
                .map(usuario -> usuario.getPermissoes().contains(permission))
                .orElse(false);
    }
}
