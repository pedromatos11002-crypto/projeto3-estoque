package com.senac.estoque.controller;

import com.senac.estoque.model.RegistroAuditoria;
import com.senac.estoque.service.AuditoriaService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/atividades")
@PreAuthorize("hasRole('ADMIN') or @accessService.hasPermission(authentication, 'CONSULTAR_HISTORICO_PROPRIO')")
public class AuditoriaController {

    private final AuditoriaService auditoriaService;

    public AuditoriaController(AuditoriaService auditoriaService) {
        this.auditoriaService = auditoriaService;
    }

    @GetMapping
    public List<RegistroAuditoria> listar(Authentication authentication,
                                          @RequestParam(required = false) Long usuarioId) {
        return auditoriaService.listar(authentication, usuarioId);
    }
}
