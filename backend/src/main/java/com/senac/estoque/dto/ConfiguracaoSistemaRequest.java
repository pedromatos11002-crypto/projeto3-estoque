package com.senac.estoque.dto;

public record ConfiguracaoSistemaRequest(
        String nomeComercio,
        String documento,
        String emailContato,
        String telefone,
        Integer estoqueBaixoPadrao,
        Integer diasAlertaValidade) {
}
