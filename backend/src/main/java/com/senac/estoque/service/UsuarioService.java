package com.senac.estoque.service;

import com.senac.estoque.model.Usuario;
import com.senac.estoque.repository.UsuarioRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.util.Set;
import java.util.Locale;
import java.util.List;
import java.util.Optional;
import java.nio.charset.StandardCharsets;
import com.senac.estoque.model.Empresa;
import com.senac.estoque.repository.EmpresaRepository;
import com.senac.estoque.security.TenantContext;

@Service
public class UsuarioService {

    public static final Set<String> PERMISSOES_FUNCIONARIO = Set.of(
            "PRODUTO_CADASTRAR",
            "MOVIMENTACAO_REGISTRAR",
            "SOLICITAR_ALTERACAO_PRODUTO",
            "CONSULTAR_HISTORICO_PROPRIO"
    );
    private static final Set<String> PERMISSOES_PADRAO = Set.of(
            "PRODUTO_CADASTRAR",
            "MOVIMENTACAO_REGISTRAR",
            "SOLICITAR_ALTERACAO_PRODUTO",
            "CONSULTAR_HISTORICO_PROPRIO"
    );

    private final UsuarioRepository usuarioRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final EmpresaRepository empresaRepository;

    public UsuarioService(UsuarioRepository usuarioRepository, BCryptPasswordEncoder passwordEncoder,
                          EmpresaRepository empresaRepository) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.empresaRepository = empresaRepository;
    }

    public Usuario criarFuncionario(String nome, String email, String senha, Set<String> permissoes) {
        validarIdentidade(nome, email);
        validarSenha(senha);
        String emailNormalizado = email.trim().toLowerCase(Locale.ROOT);
        if (usuarioRepository.findByEmailIgnoreCase(emailNormalizado).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este e-mail já está cadastrado.");
        }
        Usuario usuario = new Usuario();
        usuario.setNome(nome.trim());
        usuario.setEmail(emailNormalizado);
        usuario.setSenha(passwordEncoder.encode(senha));
        usuario.setPerfil("FUNCIONARIO");
        usuario.setAtivo(true);
        usuario.setEmpresa(empresaRepository.findById(TenantContext.get() == null ? 1L : TenantContext.get())
                .orElseThrow(() -> new IllegalStateException("Empresa da sessão não encontrada.")));
        usuario.setPermissoes(permissoes == null ? PERMISSOES_PADRAO : permissoes);
        validarPermissoes(usuario.getPermissoes());
        return usuarioRepository.save(usuario);
    }

    public Optional<Usuario> porEmail(String email) {
        return usuarioRepository.findByEmailIgnoreCase(email);
    }

    public List<Usuario> listarFuncionarios() {
        Long empresaId = TenantContext.get() == null ? 1L : TenantContext.get();
        return usuarioRepository.findByEmpresaIdAndPerfilIgnoreCase(empresaId, "FUNCIONARIO").stream()
                .filter(usuario -> "FUNCIONARIO".equalsIgnoreCase(JwtUtilRole.normalize(usuario.getPerfil())))
                .toList();
    }

    public Optional<Usuario> porId(Long id) {
        Long empresaId = TenantContext.get() == null ? 1L : TenantContext.get();
        return usuarioRepository.findByIdAndEmpresaId(id, empresaId);
    }

    @Transactional
    public Usuario atualizarFuncionario(Long id, String nome, String email, Set<String> permissoes) {
        Usuario existing = buscarFuncionario(id);
        validarIdentidade(nome, email);
        String emailNormalizado = email.trim().toLowerCase(Locale.ROOT);
        usuarioRepository.findByEmailIgnoreCase(emailNormalizado)
                .filter(usuario -> !usuario.getId().equals(id))
                .ifPresent(usuario -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Este e-mail já está cadastrado.");
                });
        Set<String> novasPermissoes = permissoes == null ? existing.getPermissoes() : permissoes;
        validarPermissoes(novasPermissoes);
        existing.setNome(nome.trim());
        existing.setEmail(emailNormalizado);
        existing.setPermissoes(novasPermissoes);
        return usuarioRepository.save(existing);
    }

    @Transactional
    public Usuario alterarStatus(Long id, boolean ativo) {
        Usuario usuario = buscarFuncionario(id);
        usuario.setAtivo(ativo);
        return usuarioRepository.save(usuario);
    }

    @Transactional
    public void redefinirSenha(Long id, String senha) {
        validarSenha(senha);
        Usuario usuario = buscarFuncionario(id);
        usuario.setSenha(passwordEncoder.encode(senha));
        usuarioRepository.save(usuario);
    }

    public Usuario buscarFuncionario(Long id) {
        Long empresaId = TenantContext.get() == null ? 1L : TenantContext.get();
        Usuario usuario = usuarioRepository.findByIdAndEmpresaId(id, empresaId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Funcionário não encontrado."));
        if (!"FUNCIONARIO".equalsIgnoreCase(JwtUtilRole.normalize(usuario.getPerfil()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Somente contas de funcionário podem ser gerenciadas aqui.");
        }
        return usuario;
    }

    @Transactional
    public Usuario atualizarPerfil(String emailAtual, String nome, String email, String senha) {
        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(emailAtual)
                .filter(Usuario::isAtivo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        validarIdentidade(nome, email);
        String emailNormalizado = email.trim().toLowerCase(Locale.ROOT);
        usuarioRepository.findByEmailIgnoreCase(emailNormalizado)
                .filter(outro -> !outro.getId().equals(usuario.getId()))
                .ifPresent(outro -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Este e-mail já está cadastrado.");
                });
        usuario.setNome(nome.trim());
        usuario.setEmail(emailNormalizado);
        if (senha != null && !senha.isBlank()) {
            validarSenha(senha);
            usuario.setSenha(passwordEncoder.encode(senha));
        }
        return usuarioRepository.save(usuario);
    }

    private void validarIdentidade(String nome, String email) {
        if (nome == null || nome.isBlank() || email == null || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe nome e e-mail válidos.");
        }
    }

    private void validarSenha(String senha) {
        if (senha == null || senha.length() < 12 || senha.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A senha deve ter pelo menos 12 caracteres.");
        }
    }

    private void validarPermissoes(Set<String> permissoes) {
        if (permissoes == null || !PERMISSOES_FUNCIONARIO.containsAll(permissoes)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A lista contém permissões incompatíveis com o cargo FUNCIONARIO.");
        }
    }

    private static class JwtUtilRole {
        private static String normalize(String role) {
            if (role == null) return "";
            String normalized = role.trim().toUpperCase(Locale.ROOT).replace("ROLE_", "");
            return "ADMINISTRADOR".equals(normalized) ? "ADMIN" : normalized;
        }
    }
}
