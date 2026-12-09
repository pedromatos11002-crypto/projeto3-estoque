package com.senac.estoque.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CadastroAdministradorRequest(
        @NotBlank @Size(max = 120) String nome,
        @NotBlank @Size(max = 120) String nomeEmpresa,
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 12, max = 72) String senha,
        @NotBlank @Size(min = 12, max = 72) String confirmarSenha) {}
