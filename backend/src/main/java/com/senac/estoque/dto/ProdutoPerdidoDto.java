package com.senac.estoque.dto;

import java.math.BigDecimal;

public record ProdutoPerdidoDto(
        Long movimentacaoId,
        Long produtoId,
        String nomeProduto,
        long quantidadePerdida,
        BigDecimal custoUnitarioHistorico,
        BigDecimal valorTotalPerdido
) {}