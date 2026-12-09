package com.senac.estoque.repository;

import com.senac.estoque.model.RegistroAuditoria;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RegistroAuditoriaRepository extends JpaRepository<RegistroAuditoria, Long> {
    List<RegistroAuditoria> findAllByOrderByDataHoraDesc();
    List<RegistroAuditoria> findByUsuarioIdOrderByDataHoraDesc(Long usuarioId);
}
