package com.senac.estoque.dto;

import com.senac.estoque.model.Usuario;
import com.senac.estoque.security.JwtUtil;

import java.util.Set;

public record UsuarioResponse(Long id, String nome, String email, String perfil, boolean ativo,
                              Set<String> permissoes, String nomeEmpresa) {
    public static UsuarioResponse from(Usuario usuario) {
        return new UsuarioResponse(usuario.getId(), usuario.getNome(), usuario.getEmail(),
                JwtUtil.normalizeRole(usuario.getPerfil()), usuario.isAtivo(), Set.copyOf(usuario.getPermissoes()),
                usuario.getEmpresa() == null ? null : usuario.getEmpresa().getNome());
    }
}
