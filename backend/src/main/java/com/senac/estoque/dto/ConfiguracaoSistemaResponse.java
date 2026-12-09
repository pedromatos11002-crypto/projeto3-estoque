package com.senac.estoque.dto;

import com.senac.estoque.model.ConfiguracaoSistema;

public record ConfiguracaoSistemaResponse(
        String nomeComercio,
        String documento,
        String emailContato,
        String telefone,
        int estoqueBaixoPadrao,
        int diasAlertaValidade) {

    public static ConfiguracaoSistemaResponse from(ConfiguracaoSistema config) {
        return new ConfiguracaoSistemaResponse(
                config.getNomeComercio(),
                config.getDocumento(),
                config.getEmailContato(),
                config.getTelefone(),
                config.getEstoqueBaixoPadrao(),
                config.getDiasAlertaValidade());
    }
}
