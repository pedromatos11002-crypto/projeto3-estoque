package com.senac.estoque.service;

import com.senac.estoque.dto.CadastroAdministradorRequest;
import com.senac.estoque.model.Empresa;
import com.senac.estoque.model.Usuario;
import com.senac.estoque.repository.EmpresaRepository;
import com.senac.estoque.repository.UsuarioRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.Locale;
import java.nio.charset.StandardCharsets;

@Service
public class CadastroAdministradorService {
    private final EmpresaRepository empresas;
    private final UsuarioRepository usuarios;
    private final BCryptPasswordEncoder encoder;

    public CadastroAdministradorService(EmpresaRepository empresas, UsuarioRepository usuarios,
                                        BCryptPasswordEncoder encoder) {
        this.empresas = empresas; this.usuarios = usuarios; this.encoder = encoder;
    }

    @Transactional
    public void cadastrar(CadastroAdministradorRequest request) {
        if (request == null || request.nome() == null || request.nome().isBlank()
                || request.nomeEmpresa() == null || request.nomeEmpresa().isBlank()
                || request.email() == null || !request.email().matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Preencha nome, empresa e e-mail válidos.");
        }
        if (request.senha() == null || request.senha().length() < 12
                || request.senha().getBytes(StandardCharsets.UTF_8).length > 72
                || !request.senha().equals(request.confirmarSenha())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "As senhas devem coincidir e ter entre 12 e 72 caracteres.");
        }
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (usuarios.findByEmailIgnoreCase(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este e-mail já está cadastrado.");
        }
        Empresa empresa = empresas.save(new Empresa(request.nomeEmpresa().trim()));
        Usuario administrador = new Usuario();
        administrador.setNome(request.nome().trim());
        administrador.setEmail(email);
        administrador.setSenha(encoder.encode(request.senha()));
        administrador.setPerfil("ADMIN");
        administrador.setAtivo(true);
        administrador.setEmpresa(empresa);
        usuarios.save(administrador);
    }
}
