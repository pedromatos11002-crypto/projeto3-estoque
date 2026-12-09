package com.senac.estoque.controller;

import com.senac.estoque.dto.ConfiguracaoSistemaRequest;
import com.senac.estoque.dto.ConfiguracaoSistemaResponse;
import com.senac.estoque.service.ConfiguracaoSistemaService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/configuracoes/sistema")
@PreAuthorize("hasRole('ADMIN')")
public class ConfiguracaoSistemaController {

    private final ConfiguracaoSistemaService service;

    public ConfiguracaoSistemaController(ConfiguracaoSistemaService service) {
        this.service = service;
    }

    @GetMapping
    public ConfiguracaoSistemaResponse obter() {
        return ConfiguracaoSistemaResponse.from(service.obter());
    }

    @PutMapping
    public ConfiguracaoSistemaResponse atualizar(@RequestBody ConfiguracaoSistemaRequest request,
                                                 Authentication authentication) {
        return ConfiguracaoSistemaResponse.from(service.atualizar(request, authentication));
    }
}
