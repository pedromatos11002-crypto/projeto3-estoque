package com.senac.estoque.controller;

import com.senac.estoque.model.Produto;
import com.senac.estoque.model.Usuario;
import com.senac.estoque.dto.ProdutoRequest;
import com.senac.estoque.dto.ProdutoResponse;
import com.senac.estoque.service.ProdutoService;
import com.senac.estoque.service.AuditoriaService;
import com.senac.estoque.service.SolicitacaoProdutoService;
import com.senac.estoque.repository.UsuarioRepository;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/produtos")
@CrossOrigin(origins = "*")
public class ProdutoController {

    private final ProdutoService produtoService;
    private final AuditoriaService auditoriaService;
    private final SolicitacaoProdutoService solicitacaoService;
    private final UsuarioRepository usuarioRepository;

    public ProdutoController(
            ProdutoService produtoService,
            AuditoriaService auditoriaService,
            SolicitacaoProdutoService solicitacaoService,
            UsuarioRepository usuarioRepository) {

        this.produtoService = produtoService;
        this.auditoriaService = auditoriaService;
        this.solicitacaoService = solicitacaoService;
        this.usuarioRepository = usuarioRepository;
    }

    @GetMapping
    public List<ProdutoResponse> listar(Authentication authentication) {
        boolean financeiro = isAdmin(authentication);

        return produtoService.listarTodos().stream()
                .map(produto -> ProdutoResponse.from(produto, financeiro))
                .toList();
    }

    @GetMapping("/{id}")
    public ProdutoResponse buscarPorId(
            @PathVariable Long id,
            Authentication authentication) {

        return ProdutoResponse.from(
                produtoService.buscarPorId(id),
                isAdmin(authentication));
    }

    @GetMapping("/{id}/autorizacao-edicao")
    @PreAuthorize("hasRole('ADMIN') or @accessService.hasPermission(authentication, 'SOLICITAR_ALTERACAO_PRODUTO')")
    public Map<String, Boolean> consultarAutorizacao(
            @PathVariable Long id,
            Authentication authentication) {

        if (isAdmin(authentication)) {
            return Map.of("autorizado", true);
        }

        Usuario funcionario = buscarUsuario(authentication);

        boolean autorizado = solicitacaoService.possuiAutorizacaoEdicao(
                funcionario.getId(), id);

        return Map.of("autorizado", autorizado);
    }

    @GetMapping("/estoque-baixo")
    public List<ProdutoResponse> estoqueBaixo(Authentication authentication) {

        boolean financeiro = isAdmin(authentication);

        return produtoService.listarComEstoqueBaixo().stream()
                .map(produto -> ProdutoResponse.from(produto, financeiro))
                .toList();
    }

    @GetMapping("/valor-total")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, BigDecimal> valorTotal() {

        return Map.of(
                "valorTotal",
                produtoService.calcularValorTotalEmEstoque());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or @accessService.hasPermission(authentication, 'PRODUTO_CADASTRAR')")
    public ProdutoResponse criar(
            @Valid @RequestBody ProdutoRequest produto,
            Authentication authentication) {

        Produto salvo = isAdmin(authentication)
                ? produtoService.salvar(produto.toProduto())
                : produtoService.salvarFuncionario(produto.toProduto());

        auditoriaService.registrar(
                authentication,
                "CADASTRO",
                "PRODUTO",
                salvo.getId(),
                "Produto cadastrado: " + salvo.getNome());

        return ProdutoResponse.from(salvo, isAdmin(authentication));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or @accessService.hasPermission(authentication, 'SOLICITAR_ALTERACAO_PRODUTO')")
    public ProdutoResponse atualizar(
            @PathVariable Long id,
            @Valid @RequestBody ProdutoRequest produto,
            Authentication authentication) {

        boolean admin = isAdmin(authentication);

        Produto atualizado;

        if (admin) {

            atualizado = produtoService.atualizar(
                    id, produto.toProduto());

        } else {

            Usuario funcionario = buscarUsuario(authentication);

            atualizado = solicitacaoService.editarComAutorizacao(
                    funcionario.getId(),
                    id,
                    produto.toProduto());
        }

        auditoriaService.registrar(
                authentication,
                "EDICAO",
                "PRODUTO",
                id,
                admin
                        ? "Produto atualizado: " + atualizado.getNome()
                        : "Produto atualizado com autorização: " + atualizado.getNome());

        return ProdutoResponse.from(atualizado, admin);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void excluir(
            @PathVariable Long id,
            Authentication authentication) {

        Produto produto = produtoService.buscarPorId(id);

        produtoService.excluir(id);

        auditoriaService.registrar(
                authentication,
                "EXCLUSAO",
                "PRODUTO",
                id,
                "Produto excluído: " + produto.getNome());
    }

    private Usuario buscarUsuario(Authentication authentication) {

        return usuarioRepository
                .findByEmailIgnoreCase(authentication.getName())
                .filter(Usuario::isAtivo)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN));
    }

    private boolean isAdmin(Authentication authentication) {

        return authentication.getAuthorities().stream()
                .anyMatch(authority ->
                        authority.getAuthority().equals("ROLE_ADMIN"));
    }
}