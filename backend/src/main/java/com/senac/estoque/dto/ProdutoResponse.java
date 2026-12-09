
package com.senac.estoque.dto;

import com.senac.estoque.model.Produto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ProdutoResponse(
        Long id,
        String nome,
        String descricao,
        Double precoUnitario,
        BigDecimal custoCompraUnitario,
        BigDecimal precoVendaUnitario,
        BigDecimal lucroBrutoUnitario,
        Integer quantidadeEstoque,
        Integer estoqueMinimo,
        Long categoriaId,
        LocalDate dataValidade) {

    public static ProdutoResponse from(
            Produto produto, boolean financeiro) {

        return new ProdutoResponse(
                produto.getId(),
                produto.getNome(),
                produto.getDescricao(),
                financeiro ? produto.getPrecoUnitario() : null,
                financeiro ? produto.getCustoCompraUnitario() : null,
                financeiro ? produto.getPrecoVendaUnitario() : null,
                financeiro ? produto.getLucroBrutoUnitario() : null,
                produto.getQuantidadeEstoque(),
                produto.getEstoqueMinimo(),
                produto.getCategoriaId(),
                produto.getDataValidade()
        );
    }
}
