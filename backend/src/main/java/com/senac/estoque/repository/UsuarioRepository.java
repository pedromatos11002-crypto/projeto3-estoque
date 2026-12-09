package com.senac.estoque.repository;

import com.senac.estoque.model.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    Optional<Usuario> findByEmailIgnoreCase(String email);
    List<Usuario> findByEmpresaIdAndPerfilIgnoreCase(Long empresaId, String perfil);
    Optional<Usuario> findByIdAndEmpresaId(Long id, Long empresaId);
}
