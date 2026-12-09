package com.senac.estoque.dto;

import java.util.Set;

public record FuncionarioRequest(String nome, String email, String senha, Set<String> permissoes) {
}
