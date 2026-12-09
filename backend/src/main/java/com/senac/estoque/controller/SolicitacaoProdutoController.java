package com.senac.estoque.controller;

import com.senac.estoque.dto.DecisaoSolicitacaoRequest;
import com.senac.estoque.dto.SolicitacaoProdutoRequest;
import com.senac.estoque.dto.SolicitacaoProdutoResponse;
import com.senac.estoque.model.Usuario;
import com.senac.estoque.repository.UsuarioRepository;
import com.senac.estoque.service.AuditoriaService;
import com.senac.estoque.service.SolicitacaoProdutoService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/solicitacoes-produto")
public class SolicitacaoProdutoController {

    private final SolicitacaoProdutoService solicitacaoService;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaService auditoriaService;

    public SolicitacaoProdutoController(
            SolicitacaoProdutoService solicitacaoService,
            UsuarioRepository usuarioRepository,
            AuditoriaService auditoriaService) {

        this.solicitacaoService = solicitacaoService;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or @accessService.hasPermission(authentication, 'SOLICITAR_ALTERACAO_PRODUTO')")
    public List<SolicitacaoProdutoResponse> listar(Authentication authentication) {

        Usuario actor = usuarioRepository
                .findByEmailIgnoreCase(authentication.getName())
                .orElseThrow();

        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));

        return solicitacaoService.listar(actor.getId(), admin).stream()
                .map(SolicitacaoProdutoResponse::from)
                .toList();
    }

    @PostMapping
    @PreAuthorize("@accessService.hasPermission(authentication, 'SOLICITAR_ALTERACAO_PRODUTO')")
    public SolicitacaoProdutoResponse criar(
            @RequestBody SolicitacaoProdutoRequest request,
            Authentication authentication) {

        Usuario actor = usuarioRepository
                .findByEmailIgnoreCase(authentication.getName())
                .orElseThrow();

        var saved = solicitacaoService.criar(actor.getId(), request);

        auditoriaService.registrar(
                authentication,
                "SOLICITACAO",
                "PRODUTO",
                saved.getProdutoId(),
                "Solicitação " + saved.getTipo().toLowerCase()
                        + " registrada para " + saved.getNomeProduto());

        return SolicitacaoProdutoResponse.from(saved);
    }

    @PatchMapping("/{id}/decisao")
    @PreAuthorize("hasRole('ADMIN')")
    public SolicitacaoProdutoResponse decidir(
            @PathVariable Long id,
            @RequestBody DecisaoSolicitacaoRequest request,
            Authentication authentication) {

        Usuario admin = usuarioRepository
                .findByEmailIgnoreCase(authentication.getName())
                .orElseThrow();

        var saved = solicitacaoService.decidir(
                id,
                admin.getId(),
                request.status(),
                request.resposta());

        auditoriaService.registrar(
                authentication,
                saved.getStatus().equals("APROVADA") ? "APROVACAO" : "RECUSA",
                "SOLICITACAO_PRODUTO",
                id,
                "Solicitação " + saved.getStatus().toLowerCase()
                        + " para " + saved.getNomeProduto());

        if (saved.getStatus().equals("APROVADA")
                && !saved.getTipo().equals("AUTORIZACAO_EDICAO")) {

            String operacaoProduto = saved.getTipo().equals("EXCLUSAO")
                    ? "EXCLUSAO"
                    : "EDICAO";

            auditoriaService.registrar(
                    authentication,
                    operacaoProduto,
                    "PRODUTO",
                    saved.getProdutoId(),
                    "Solicitação aprovada para " + saved.getNomeProduto());
        }

        return SolicitacaoProdutoResponse.from(saved);
    }
}