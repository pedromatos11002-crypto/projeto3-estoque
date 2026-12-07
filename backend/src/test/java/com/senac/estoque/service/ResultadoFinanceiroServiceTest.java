package com.senac.estoque.service;

import com.senac.estoque.model.Movimentacao;
import com.senac.estoque.model.MotivoMovimentacao;
import com.senac.estoque.model.TipoMovimentacao;
import com.senac.estoque.repository.MovimentacaoRepository;
import com.senac.estoque.repository.ProdutoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ResultadoFinanceiroServiceTest {

    @Mock
    private MovimentacaoRepository movimentacaoRepository;

    @Mock
    private ProdutoRepository produtoRepository;

    private ResultadoFinanceiroService service;

    @BeforeEach
    void setUp() {
        service = new ResultadoFinanceiroService(movimentacaoRepository, produtoRepository);
        when(produtoRepository.countComDadosFinanceirosIncompletos()).thenReturn(2L);
    }

    @Test
    void calculaSomenteVendasComSnapshotsEIgnoraAjustesELegado() {
        Movimentacao venda = movimentacao(1L, 3, MotivoMovimentacao.VENDA, "5.25", "10.00");
        venda.setNomeProdutoSnapshot("Caderno");
        Movimentacao ajuste = movimentacao(1L, 8, MotivoMovimentacao.AJUSTE, "5.25", "10.00");
        Movimentacao saidaLegada = movimentacao(1L, 4, null, null, null);
        when(movimentacaoRepository.findByTipoAndDataGreaterThanEqualAndDataLessThan(
                eq(TipoMovimentacao.SAIDA), any(), any()))
                .thenReturn(List.of(venda, ajuste, saidaLegada));

        var resultado = service.calcular(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));

        assertEquals(3L, resultado.quantidadeVendida());
        assertEquals(new BigDecimal("30.00"), resultado.faturamento());
        assertEquals(new BigDecimal("15.75"), resultado.custoMercadoriasVendidas());
        assertEquals(new BigDecimal("14.25"), resultado.lucroBruto());
        assertEquals(new BigDecimal("14.25"), resultado.resultadoFinanceiro());
        assertEquals(12L, resultado.quantidadeSaidasNaoVendas());
        assertEquals(1, resultado.produtosVendidos().size());
        assertEquals("Caderno", resultado.produtosVendidos().get(0).nomeProduto());
        assertEquals(new BigDecimal("14.25"), resultado.produtosVendidos().get(0).lucroBruto());
        assertEquals(2L, resultado.produtosComDadosFinanceirosIncompletos());
    }

    @Test
    void separaPrejuizoEContaVendaSemSnapshotsComoIncompleta() {
        Movimentacao vendaComPrejuizo = movimentacao(2L, 2, MotivoMovimentacao.VENDA, "12.00", "8.00");
        Movimentacao vendaIncompleta = movimentacao(3L, 5, MotivoMovimentacao.VENDA, null, "8.00");
        when(movimentacaoRepository.findByTipoAndDataGreaterThanEqualAndDataLessThan(
                eq(TipoMovimentacao.SAIDA), any(), any()))
                .thenReturn(List.of(vendaComPrejuizo, vendaIncompleta));

        var resultado = service.calcular(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));

        assertEquals(new BigDecimal("16.00"), resultado.faturamento());
        assertEquals(new BigDecimal("24.00"), resultado.custoMercadoriasVendidas());
        assertEquals(new BigDecimal("-8.00"), resultado.lucroBruto());
        assertEquals(new BigDecimal("8.00"), resultado.prejuizo());
        assertEquals(new BigDecimal("-8.00"), resultado.resultadoFinanceiro());
        assertEquals(5L, resultado.quantidadeVendasSemValoresHistoricos());
        assertEquals(7L, resultado.quantidadeVendida());
    }

    @Test
    void calculaPerdaFisicaPeloCustoHistoricoSemMisturarComPrejuizoDeVendas() {
        Movimentacao venda = movimentacao(1L, 10, MotivoMovimentacao.VENDA, "40.00", "60.00");
        venda.setNomeProdutoSnapshot("Mouse");

        Movimentacao perda = movimentacao(2L, 37, MotivoMovimentacao.PERDA, "10.00", "999.00");
        perda.setId(22L);
        perda.setNomeProdutoSnapshot("Biscoito");

        Movimentacao perdaSemCusto = movimentacao(3L, 2, MotivoMovimentacao.PERDA, null, "99.00");
        Movimentacao ajuste = movimentacao(4L, 3, MotivoMovimentacao.AJUSTE, "5.00", "10.00");

        when(movimentacaoRepository.findByTipoAndDataGreaterThanEqualAndDataLessThan(
                eq(TipoMovimentacao.SAIDA), any(), any()))
                .thenReturn(List.of(venda, perda, perdaSemCusto, ajuste));

        var resultado = service.calcular(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));

        assertEquals(new BigDecimal("600.00"), resultado.faturamento());
        assertEquals(new BigDecimal("400.00"), resultado.custoMercadoriasVendidas());
        assertEquals(new BigDecimal("200.00"), resultado.lucroBruto());
        assertEquals(new BigDecimal("0.00"), resultado.prejuizo());
        assertEquals(39L, resultado.quantidadePerdida());
        assertEquals(new BigDecimal("370.00"), resultado.perdasMercadorias());
        assertEquals(new BigDecimal("-170.00"), resultado.resultadoFinanceiro());
        assertEquals(2L, resultado.quantidadePerdasSemCustoHistorico());
        assertEquals(3L, resultado.quantidadeSaidasNaoVendas());
        assertEquals(1, resultado.produtosPerdidos().size());
        assertEquals("Biscoito", resultado.produtosPerdidos().get(0).nomeProduto());
        assertEquals(37L, resultado.produtosPerdidos().get(0).quantidadePerdida());
        assertEquals(new BigDecimal("10.00"), resultado.produtosPerdidos().get(0).custoUnitarioHistorico());
        assertEquals(new BigDecimal("370.00"), resultado.produtosPerdidos().get(0).valorTotalPerdido());
    }

    private Movimentacao movimentacao(Long produtoId, int quantidade, MotivoMovimentacao motivo,
                                      String custo, String venda) {
        Movimentacao movimentacao = new Movimentacao();
        movimentacao.setProdutoId(produtoId);
        movimentacao.setTipo(TipoMovimentacao.SAIDA);
        movimentacao.setMotivo(motivo);
        movimentacao.setQuantidade(quantidade);
        movimentacao.setCustoCompraUnitarioSnapshot(custo == null ? null : new BigDecimal(custo));
        movimentacao.setPrecoVendaUnitarioSnapshot(venda == null ? null : new BigDecimal(venda));
        return movimentacao;
    }
}