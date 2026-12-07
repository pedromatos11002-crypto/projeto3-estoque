package com.senac.estoque.controller;

import com.senac.estoque.model.Produto;
import com.senac.estoque.dto.ProdutoRequest;
import com.senac.estoque.service.ProdutoService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/produtos")
@CrossOrigin(origins = "*")
public class ProdutoController {

    private final ProdutoService produtoService;

    public ProdutoController(ProdutoService produtoService) {
        this.produtoService = produtoService;
    }

    @GetMapping
    public List<Produto> listar() {
        return produtoService.listarTodos();
    }

    @GetMapping("/{id}")
    public Produto buscarPorId(@PathVariable Long id) {
        return produtoService.buscarPorId(id);
    }

    @GetMapping("/estoque-baixo")
    public List<Produto> estoqueBaixo() {
        return produtoService.listarComEstoqueBaixo();
    }

    @GetMapping("/valor-total")
    public Map<String, BigDecimal> valorTotal() {
        return Map.of("valorTotal", produtoService.calcularValorTotalEmEstoque());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Produto criar(@Valid @RequestBody ProdutoRequest produto) {
        return produtoService.salvar(produto.toProduto());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Produto atualizar(@PathVariable Long id, @Valid @RequestBody ProdutoRequest produto) {
        return produtoService.atualizar(id, produto.toProduto());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void excluir(@PathVariable Long id) {
        produtoService.excluir(id);
    }
}
