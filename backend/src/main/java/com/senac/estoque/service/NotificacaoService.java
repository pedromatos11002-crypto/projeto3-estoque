package com.senac.estoque.service;

import com.senac.estoque.model.Notificacao;
import com.senac.estoque.model.Usuario;
import com.senac.estoque.repository.NotificacaoRepository;
import com.senac.estoque.repository.UsuarioRepository;
import com.senac.estoque.security.JwtUtil;
import com.senac.estoque.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class NotificacaoService {

    private final NotificacaoRepository notificacaoRepository;
    private final UsuarioRepository usuarioRepository;

    public NotificacaoService(NotificacaoRepository notificacaoRepository, UsuarioRepository usuarioRepository) {
        this.notificacaoRepository = notificacaoRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @Transactional
    public void notificarAdmins(String tipo, String titulo, String descricao, Long registroId) {
        Long empresaId = TenantContext.get() == null ? 1L : TenantContext.get();
        List<Usuario> admins = usuarioRepository.findByEmpresaIdAndPerfilIgnoreCase(empresaId, "ADMIN").stream()
                .filter(usuario -> usuario.isAtivo() && "ADMIN".equals(JwtUtil.normalizeRole(usuario.getPerfil())))
                .toList();
        admins.forEach(admin -> salvar(admin.getId(), tipo, titulo, descricao, registroId));
    }

    @Transactional
    public void notificarUsuario(Long usuarioId, String tipo, String titulo, String descricao, Long registroId) {
        salvar(usuarioId, tipo, titulo, descricao, registroId);
    }

    @Transactional(readOnly = true)
    public List<Notificacao> listar(Long usuarioId) {
        return notificacaoRepository.findByUsuarioIdOrderByDataHoraDesc(usuarioId);
    }

    @Transactional
    public void marcarComoLida(Long id, Long usuarioId) {
        Notificacao notificacao = notificacaoRepository.findByIdAndUsuarioId(id, usuarioId)
                .orElseThrow(() -> new java.util.NoSuchElementException("Notificação não encontrada."));
        notificacao.setLida(true);
        notificacaoRepository.save(notificacao);
    }

    private void salvar(Long usuarioId, String tipo, String titulo, String descricao, Long registroId) {
        Notificacao notificacao = new Notificacao();
        notificacao.setUsuarioId(usuarioId);
        notificacao.setTipo(tipo);
        notificacao.setTitulo(titulo);
        notificacao.setDescricao(descricao);
        notificacao.setRegistroId(registroId);
        notificacao.setDataHora(LocalDateTime.now());
        notificacao.setLida(false);
        notificacaoRepository.save(notificacao);
    }
}
