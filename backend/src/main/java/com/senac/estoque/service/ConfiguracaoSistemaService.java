package com.senac.estoque.service;

import com.senac.estoque.dto.ConfiguracaoSistemaRequest;
import com.senac.estoque.model.ConfiguracaoSistema;
import com.senac.estoque.repository.ConfiguracaoSistemaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.regex.Pattern;
import com.senac.estoque.security.TenantContext;

@Service
public class ConfiguracaoSistemaService {

    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final ConfiguracaoSistemaRepository repository;
    private final AuditoriaService auditoriaService;

    public ConfiguracaoSistemaService(ConfiguracaoSistemaRepository repository, AuditoriaService auditoriaService) {
        this.repository = repository;
        this.auditoriaService = auditoriaService;
    }

    @Transactional
    public ConfiguracaoSistema obter() {
        Long empresaId = TenantContext.get() == null ? 1L : TenantContext.get();
        return repository.findById(empresaId).orElseGet(() -> repository.save(configuracaoPadrao(empresaId)));
    }

    @Transactional
    public ConfiguracaoSistema atualizar(ConfiguracaoSistemaRequest request, Authentication authentication) {
        if (request == null || request.nomeComercio() == null || request.nomeComercio().isBlank()
                || request.nomeComercio().trim().length() > 120) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe um nome de comércio com até 120 caracteres.");
        }
        if (request.estoqueBaixoPadrao() == null || request.estoqueBaixoPadrao() < 0
                || request.estoqueBaixoPadrao() > 10000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O limite padrão de estoque deve estar entre 0 e 10000.");
        }
        if (request.diasAlertaValidade() == null || request.diasAlertaValidade() < 0
                || request.diasAlertaValidade() > 365) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O prazo de alerta deve estar entre 0 e 365 dias.");
        }

        String documento = normalizarOpcional(request.documento(), 32, "documento");
        String email = normalizarOpcional(request.emailContato(), 255, "e-mail");
        String telefone = normalizarOpcional(request.telefone(), 40, "telefone");
        if (email != null && !EMAIL.matcher(email).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe um e-mail de contato válido.");
        }

        ConfiguracaoSistema config = obter();
        config.setNomeComercio(request.nomeComercio().trim());
        config.setDocumento(documento);
        config.setEmailContato(email);
        config.setTelefone(telefone);
        config.setEstoqueBaixoPadrao(request.estoqueBaixoPadrao());
        config.setDiasAlertaValidade(request.diasAlertaValidade());
        ConfiguracaoSistema saved = repository.save(config);
        auditoriaService.registrar(authentication, "ALTERACAO_CONFIGURACAO", "SISTEMA", saved.getId(),
                "Atualização das configurações gerais do comércio.");
        return saved;
    }

    private String normalizarOpcional(String value, int maxLength, String label) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O campo " + label + " excede o limite permitido.");
        }
        return normalized;
    }

    private ConfiguracaoSistema configuracaoPadrao(Long empresaId) {
        ConfiguracaoSistema config = new ConfiguracaoSistema();
        config.setId(empresaId);
        config.setNomeComercio("Estoque Master");
        config.setEstoqueBaixoPadrao(5);
        config.setDiasAlertaValidade(30);
        return config;
    }
}
