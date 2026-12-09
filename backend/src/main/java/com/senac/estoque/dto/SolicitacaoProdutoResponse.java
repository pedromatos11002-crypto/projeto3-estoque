package com.senac.estoque.dto;

import com.senac.estoque.model.SolicitacaoProduto;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record SolicitacaoProdutoResponse(Long id, Long funcionarioId, String nomeFuncionario,
                                         Long produtoId, String nomeProduto, String tipo,
                                         String justificativa, String nomeProposto,
                                         String descricaoProposta, Integer estoqueMinimoProposto,
                                         Long categoriaIdProposta, LocalDate dataValidadeProposta,
                                         String status, String resposta, LocalDateTime dataHora,
                                         LocalDateTime dataRevisao) {
    public static SolicitacaoProdutoResponse from(SolicitacaoProduto request) {
        return new SolicitacaoProdutoResponse(request.getId(), request.getFuncionarioId(),
                request.getNomeFuncionario(), request.getProdutoId(), request.getNomeProduto(),
                request.getTipo(), request.getJustificativa(), request.getNomeProposto(),
                request.getDescricaoProposta(), request.getEstoqueMinimoProposto(),
                request.getCategoriaIdProposta(), request.getDataValidadeProposta(),
                request.getStatus(), request.getResposta(), request.getDataHora(), request.getDataRevisao());
    }
}
