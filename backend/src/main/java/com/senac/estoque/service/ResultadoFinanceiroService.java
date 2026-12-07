package com.senac.estoque.service;

import com.senac.estoque.dto.ProdutoVendidoDto;
import com.senac.estoque.dto.ProdutoPerdidoDto;
import com.senac.estoque.dto.ResultadoFinanceiroDto;
import com.senac.estoque.model.Movimentacao;
import com.senac.estoque.model.MotivoMovimentacao;
import com.senac.estoque.model.TipoMovimentacao;
import com.senac.estoque.repository.MovimentacaoRepository;
import com.senac.estoque.repository.ProdutoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class ResultadoFinanceiroService {

    private final MovimentacaoRepository movimentacaoRepository;
    private final ProdutoRepository produtoRepository;

    public ResultadoFinanceiroService(
            MovimentacaoRepository movimentacaoRepository,
            ProdutoRepository produtoRepository
    ) {
        this.movimentacaoRepository = movimentacaoRepository;
        this.produtoRepository = produtoRepository;
    }

    @Transactional(readOnly = true)
    public ResultadoFinanceiroDto calcular(LocalDate inicio, LocalDate fim) {
        if (inicio == null || fim == null || fim.isBefore(inicio)) {
            throw new IllegalArgumentException("Informe um período válido.");
        }

        LocalDateTime inicioDoDia = inicio.atStartOfDay();
        LocalDateTime fimExclusivo = fim.plusDays(1).atStartOfDay();
        var saidas = movimentacaoRepository.findByTipoAndDataGreaterThanEqualAndDataLessThan(
                TipoMovimentacao.SAIDA, inicioDoDia, fimExclusivo);

        BigDecimal faturamento = BigDecimal.ZERO;
        BigDecimal cmv = BigDecimal.ZERO;
        BigDecimal perdasMercadorias = BigDecimal.ZERO;
        long quantidadeVendida = 0;
        long quantidadePerdida = 0;
        long quantidadeSaidasNaoVendas = 0;
        long quantidadeVendasSemValoresHistoricos = 0;
        long quantidadePerdasSemCustoHistorico = 0;
        Map<Long, ProdutoAgregado> produtos = new LinkedHashMap<>();
        var produtosPerdidos = new ArrayList<ProdutoPerdidoDto>();

        for (Movimentacao saida : saidas) {
            if (saida.getMotivo() == MotivoMovimentacao.PERDA) {
                if (saida.getQuantidade() == null || saida.getQuantidade() <= 0) {
                    continue;
                }
                quantidadePerdida += saida.getQuantidade();

                BigDecimal custoUnitario = saida.getCustoCompraUnitarioSnapshot();
                if (custoUnitario == null || custoUnitario.signum() < 0) {
                    quantidadePerdasSemCustoHistorico += saida.getQuantidade();
                    continue;
                }

                BigDecimal valorPerdido = custoUnitario.multiply(BigDecimal.valueOf(saida.getQuantidade()));
                perdasMercadorias = perdasMercadorias.add(valorPerdido);
                produtosPerdidos.add(new ProdutoPerdidoDto(
                        saida.getId(),
                        saida.getProdutoId(),
                        saida.getNomeProdutoSnapshot() == null
                                ? "Produto removido ou sem nome histórico"
                                : saida.getNomeProdutoSnapshot(),
                        saida.getQuantidade(),
                        dinheiro(custoUnitario),
                        dinheiro(valorPerdido)
                ));
                continue;
            }

            if (saida.getMotivo() != MotivoMovimentacao.VENDA) {
                quantidadeSaidasNaoVendas += saida.getQuantidade() == null ? 0 : saida.getQuantidade();
                continue;
            }

            if (saida.getQuantidade() == null || saida.getQuantidade() <= 0) {
                continue;
            }
            quantidadeVendida += saida.getQuantidade();

            if (saida.getCustoCompraUnitarioSnapshot() == null
                    || saida.getPrecoVendaUnitarioSnapshot() == null
                    || saida.getCustoCompraUnitarioSnapshot().signum() < 0
                    || saida.getPrecoVendaUnitarioSnapshot().signum() < 0) {
                quantidadeVendasSemValoresHistoricos += saida.getQuantidade();
                continue;
            }

            BigDecimal quantidade = BigDecimal.valueOf(saida.getQuantidade());
            BigDecimal receitaDaVenda = saida.getPrecoVendaUnitarioSnapshot().multiply(quantidade);
            BigDecimal custoDaVenda = saida.getCustoCompraUnitarioSnapshot().multiply(quantidade);
            faturamento = faturamento.add(receitaDaVenda);
            cmv = cmv.add(custoDaVenda);

            Long produtoId = saida.getProdutoId();
            ProdutoAgregado agregado = produtos.computeIfAbsent(produtoId,
                    ignored -> new ProdutoAgregado(produtoId, saida.getNomeProdutoSnapshot()));
            agregado.adicionar(saida.getQuantidade(), receitaDaVenda, custoDaVenda);
        }

        BigDecimal lucroBruto = faturamento.subtract(cmv);
        BigDecimal prejuizo = lucroBruto.signum() < 0 ? lucroBruto.negate() : BigDecimal.ZERO;
        BigDecimal resultado = lucroBruto.subtract(perdasMercadorias);
        var produtosVendidos = produtos.values().stream()
                .map(ProdutoAgregado::paraDto)
                .toList();

        return new ResultadoFinanceiroDto(
                inicio,
                fim,
                quantidadeVendida,
                dinheiro(faturamento),
                dinheiro(cmv),
                dinheiro(lucroBruto),
                dinheiro(prejuizo),
                quantidadePerdida,
                dinheiro(perdasMercadorias),
                dinheiro(resultado),
                quantidadeSaidasNaoVendas,
                quantidadeVendasSemValoresHistoricos,
                quantidadePerdasSemCustoHistorico,
                produtoRepository.countComDadosFinanceirosIncompletos(),
                produtosVendidos,
                produtosPerdidos
        );
    }

    private static BigDecimal dinheiro(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }

    private static class ProdutoAgregado {
        private final Long produtoId;
        private final String nomeProduto;
        private long quantidade;
        private BigDecimal faturamento = BigDecimal.ZERO;
        private BigDecimal cmv = BigDecimal.ZERO;

        private ProdutoAgregado(Long produtoId, String nomeProduto) {
            this.produtoId = produtoId;
            this.nomeProduto = nomeProduto == null ? "Produto removido ou sem nome histórico" : nomeProduto;
        }

        private void adicionar(long quantidade, BigDecimal faturamento, BigDecimal cmv) {
            this.quantidade += quantidade;
            this.faturamento = this.faturamento.add(faturamento);
            this.cmv = this.cmv.add(cmv);
        }

        private ProdutoVendidoDto paraDto() {
            return new ProdutoVendidoDto(
                    produtoId,
                    nomeProduto,
                    quantidade,
                    dinheiro(faturamento),
                    dinheiro(cmv),
                    dinheiro(faturamento.subtract(cmv))
            );
        }
    }
}