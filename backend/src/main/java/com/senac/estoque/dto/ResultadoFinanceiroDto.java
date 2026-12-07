package com.senac.estoque.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ResultadoFinanceiroDto(
        LocalDate inicio,
        LocalDate fim,
        long quantidadeVendida,
        BigDecimal faturamento,
        BigDecimal custoMercadoriasVendidas,
        BigDecimal lucroBruto,
        BigDecimal prejuizo,
        long quantidadePerdida,
        BigDecimal perdasMercadorias,
        BigDecimal resultadoFinanceiro,
        long quantidadeSaidasNaoVendas,
        long quantidadeVendasSemValoresHistoricos,
        long quantidadePerdasSemCustoHistorico,
        long produtosComDadosFinanceirosIncompletos,
        List<ProdutoVendidoDto> produtosVendidos,
        List<ProdutoPerdidoDto> produtosPerdidos
) {}