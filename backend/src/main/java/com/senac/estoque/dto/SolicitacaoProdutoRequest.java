package com.senac.estoque.dto;

import java.time.LocalDate;

public record SolicitacaoProdutoRequest(Long produtoId, String tipo, String justificativa,
                                        String nome, String descricao, Integer estoqueMinimo,
                                        Long categoriaId, LocalDate dataValidade) {
}
