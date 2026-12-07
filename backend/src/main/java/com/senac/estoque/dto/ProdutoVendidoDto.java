package com.senac.estoque.dto;

import java.math.BigDecimal;

public record ProdutoVendidoDto(
        Long produtoId,
        String nomeProduto,
        long quantidadeVendida,
        BigDecimal faturamento,
        BigDecimal cmv,
        BigDecimal lucroBruto
) {}