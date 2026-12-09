package com.senac.estoque.dto;

import com.senac.estoque.model.Movimentacao;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record MovimentacaoResponse(Long id, Long produtoId, Long usuarioId, String nomeProdutoSnapshot,
                                   String tipo, String motivo, Integer quantidade, LocalDateTime data,
                                   String observacao, BigDecimal custoCompraUnitarioSnapshot,
                                   BigDecimal precoVendaUnitarioSnapshot) {
    public static MovimentacaoResponse from(Movimentacao movimentacao, boolean financeiro) {
        return new MovimentacaoResponse(movimentacao.getId(), movimentacao.getProdutoId(),
                movimentacao.getUsuarioId(), movimentacao.getNomeProdutoSnapshot(),
                movimentacao.getTipo() == null ? null : movimentacao.getTipo().name(),
                movimentacao.getMotivo() == null ? null : movimentacao.getMotivo().name(),
                movimentacao.getQuantidade(), movimentacao.getData(), movimentacao.getObservacao(),
                financeiro ? movimentacao.getCustoCompraUnitarioSnapshot() : null,
                financeiro ? movimentacao.getPrecoVendaUnitarioSnapshot() : null);
    }
}
