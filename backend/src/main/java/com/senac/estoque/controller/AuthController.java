package com.senac.estoque.controller;

import com.senac.estoque.dto.CadastroAdministradorRequest;
import com.senac.estoque.dto.PerfilUsuarioRequest;
import com.senac.estoque.dto.UsuarioResponse;
import com.senac.estoque.model.Usuario;
import com.senac.estoque.repository.UsuarioRepository;
import com.senac.estoque.security.CadastroRateLimit;
import com.senac.estoque.security.ClientIpResolver;
import com.senac.estoque.security.JwtUtil;
import com.senac.estoque.security.JwtCookieService;
import com.senac.estoque.security.LoginRateLimit;
import com.senac.estoque.security.TenantContext;
import com.senac.estoque.service.CadastroAdministradorService;
import com.senac.estoque.service.UsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final String INVALID_CREDENTIALS = "E-mail ou senha inv\u00e1lidos.";
    private static final String LOGIN_LIMIT_MESSAGE = "Muitas tentativas de acesso. Aguarde alguns minutos e tente novamente.";
    private static final String REGISTRATION_MESSAGE = "Cadastro processado. Se j\u00e1 houver uma conta com esse e-mail, entre nela; caso contr\u00e1rio, fa\u00e7a login com os dados informados.";

    private final UsuarioService usuarioService;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final UsuarioRepository usuarioRepository;
    private final com.senac.estoque.service.AuditoriaService auditoriaService;
    private final CadastroAdministradorService cadastroAdministradorService;
    private final CadastroRateLimit cadastroRateLimit;
    private final LoginRateLimit loginRateLimit;
    private final ClientIpResolver clientIpResolver;
    private final JwtCookieService jwtCookieService;
    private final CsrfTokenRepository csrfTokenRepository;
    private final String dummyPasswordHash;

    public AuthController(UsuarioService usuarioService, BCryptPasswordEncoder passwordEncoder,
                          JwtUtil jwtUtil, UsuarioRepository usuarioRepository,
                          com.senac.estoque.service.AuditoriaService auditoriaService,
                          CadastroAdministradorService cadastroAdministradorService,
                          CadastroRateLimit cadastroRateLimit, LoginRateLimit loginRateLimit,
                          ClientIpResolver clientIpResolver,
                          JwtCookieService jwtCookieService, CsrfTokenRepository csrfTokenRepository) {
        this.usuarioService = usuarioService;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.usuarioRepository = usuarioRepository;
        this.auditoriaService = auditoriaService;
        this.cadastroAdministradorService = cadastroAdministradorService;
        this.cadastroRateLimit = cadastroRateLimit;
        this.loginRateLimit = loginRateLimit;
        this.clientIpResolver = clientIpResolver;
        this.jwtCookieService = jwtCookieService;
        this.csrfTokenRepository = csrfTokenRepository;
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public static class LoginRequest {
        public String email;
        public String senha;
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(@RequestAttribute("_csrf") CsrfToken csrfToken) {
        return Map.of("headerName", csrfToken.getHeaderName());
    }

    @PostMapping("/cadastro-administrador")
    public ResponseEntity<?> cadastrarAdministrador(@Valid @RequestBody CadastroAdministradorRequest request,
                                                     HttpServletRequest servletRequest) {
        cadastroRateLimit.verificar(clientIpResolver.resolve(servletRequest));
        TenantContext.setBootstrapTenant();
        try {
            cadastroAdministradorService.cadastrar(request);
        } catch (DataIntegrityViolationException duplicateOrConcurrentRegistration) {
            // A concurrent duplicate receives the same response as an existing account.
        } finally {
            TenantContext.clear();
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", REGISTRATION_MESSAGE));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest req, HttpServletRequest servletRequest,
                                   HttpServletResponse servletResponse) {
        String email = req == null || req.email == null ? "" : req.email.trim().toLowerCase(Locale.ROOT);
        String senha = req == null || req.senha == null ? "" : req.senha;
        String address = clientIpResolver.resolve(servletRequest);
        loginRateLimit.verificar(email, address);

        TenantContext.setBootstrapTenant();
        Usuario user;
        try {
            user = email.isBlank() ? null : usuarioService.porEmail(email).orElse(null);
        } finally {
            TenantContext.clear();
        }

        boolean senhaCorreta = passwordEncoder.matches(senha, user == null ? dummyPasswordHash : user.getSenha());
        String perfilNormalizado = user == null ? "" : JwtUtil.normalizeRole(user.getPerfil());
        boolean contaAutenticavel = user != null && user.isAtivo()
                && (perfilNormalizado.equals("ADMIN") || perfilNormalizado.equals("FUNCIONARIO"));
        if (!senhaCorreta || !contaAutenticavel) {
            boolean limitReached = loginRateLimit.registrarFalha(email, address);
            return ResponseEntity.status(limitReached ? HttpStatus.TOO_MANY_REQUESTS : HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", limitReached ? LOGIN_LIMIT_MESSAGE : INVALID_CREDENTIALS));
        }

        loginRateLimit.registrarSucesso(email, address);
        String token = jwtUtil.generateToken(user.getEmail(), perfilNormalizado, user.getId(), user.getNome());
        // Rotate the pre-authentication CSRF token after login.
        csrfTokenRepository.saveToken(null, servletRequest, servletResponse);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, jwtCookieService.create(token).toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(Map.of("user", UsuarioResponse.from(user)));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(HttpServletRequest request,
                                                       HttpServletResponse response) {
        csrfTokenRepository.saveToken(null, request, response);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, jwtCookieService.clear().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(Map.of("message", "Sessão encerrada."));
    }

    @GetMapping("/me")
    public UsuarioResponse me(Authentication authentication) {
        return usuarioRepository.findByEmailIgnoreCase(authentication.getName())
                .filter(Usuario::isAtivo)
                .map(UsuarioResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    @PatchMapping("/me")
    public ResponseEntity<Map<String, Object>> atualizarPerfil(@RequestBody PerfilUsuarioRequest request,
                                                Authentication authentication, HttpServletRequest servletRequest) {
        Usuario usuario = usuarioService.atualizarPerfil(authentication.getName(),
                request.nome(), request.email(), request.senha());
        var updatedAuthentication = new UsernamePasswordAuthenticationToken(usuario.getEmail(), null,
                AuthorityUtils.createAuthorityList("ROLE_" + JwtUtil.normalizeRole(usuario.getPerfil())));
        auditoriaService.registrar(updatedAuthentication, "ALTERACAO_PERFIL", "USUARIO", usuario.getId(),
                "Perfil atualizado.");
        String token = jwtUtil.generateToken(usuario.getEmail(), usuario.getPerfil(), usuario.getId(), usuario.getNome());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, jwtCookieService.create(token).toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(Map.of("user", UsuarioResponse.from(usuario)));
    }
}
