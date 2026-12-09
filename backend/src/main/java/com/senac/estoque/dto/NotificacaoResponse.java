package com.senac.estoque.dto;

import com.senac.estoque.model.Notificacao;

import java.time.LocalDateTime;

public record NotificacaoResponse(Long id, String tipo, String titulo, String descricao,
                                  LocalDateTime dataHora, boolean lida, String rota) {
    public static NotificacaoResponse from(Notificacao notificacao) {
        return new NotificacaoResponse(notificacao.getId(), notificacao.getTipo(),
                notificacao.getTitulo(), notificacao.getDescricao(), notificacao.getDataHora(),
                notificacao.isLida(), rotaPara(notificacao.getTipo()));
    }

    public static NotificacaoResponse operacional(String tipo, String titulo, String descricao,
                                                   LocalDateTime dataHora, String rota) {
        return new NotificacaoResponse(null, tipo, titulo, descricao, dataHora, false, rota);
    }

    private static String rotaPara(String tipo) {
        return switch (tipo) {
            case "SOLICITACAO_PENDENTE" -> "/solicitacoes";
            case "SOLICITACAO_APROVADA", "SOLICITACAO_RECUSADA" -> "/solicitacoes";
            default -> "/atividades";
        };
    }
}
