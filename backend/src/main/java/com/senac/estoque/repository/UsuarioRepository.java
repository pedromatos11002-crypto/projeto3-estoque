package com.senac.estoque.repository;

import com.senac.estoque.model.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

import java.util.Optional;
import java.util.List;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    @EntityGraph(attributePaths = {"empresa", "permissoes"})
    Optional<Usuario> findByEmailIgnoreCase(String email);
    @EntityGraph(attributePaths = {"empresa", "permissoes"})
    List<Usuario> findByEmpresaIdAndPerfilIgnoreCase(Long empresaId, String perfil);
    @EntityGraph(attributePaths = {"empresa", "permissoes"})
    Optional<Usuario> findByIdAndEmpresaId(Long id, Long empresaId);
}
