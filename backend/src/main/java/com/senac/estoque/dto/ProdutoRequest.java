package com.senac.estoque.dto;

import com.senac.estoque.model.Produto;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

public record ProdutoRequest(
        @NotBlank String nome,
        String descricao,
        Double precoUnitario,
        @NotNull @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal custoCompraUnitario,
        @NotNull @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal precoVendaUnitario,
        @PositiveOrZero Integer quantidadeEstoque,
        @PositiveOrZero Integer estoqueMinimo,
        Long categoriaId
) {
    public Produto toProduto() {
        Produto produto = new Produto();
        produto.setNome(nome);
        produto.setDescricao(descricao);
        produto.setPrecoUnitario(precoUnitario);
        produto.setCustoCompraUnitario(custoCompraUnitario);
        produto.setPrecoVendaUnitario(precoVendaUnitario);
        produto.setQuantidadeEstoque(quantidadeEstoque);
        produto.setEstoqueMinimo(estoqueMinimo);
        produto.setCategoriaId(categoriaId);
        return produto;
    }
}