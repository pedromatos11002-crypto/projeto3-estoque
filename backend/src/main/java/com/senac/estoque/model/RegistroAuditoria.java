package com.senac.estoque.model;

import jakarta.persistence.*;
import org.hibernate.annotations.TenantId;

import java.time.LocalDateTime;

@Entity
@Table(name = "auditoria_atividades")
public class RegistroAuditoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;
    @Column(updatable = false)
    private Long usuarioId;
    @Column(nullable = false, updatable = false)
    private String nomeUsuario;
    @Column(nullable = false, length = 40, updatable = false)
    private String perfil;
    @Column(nullable = false, length = 80, updatable = false)
    private String operacao;
    @Column(name = "registro_tipo", nullable = false, length = 80, updatable = false)
    private String registroTipo;
    @Column(updatable = false)
    private Long registroId;
    @Column(nullable = false, length = 1000, updatable = false)
    private String descricao;
    @Column(name = "data_hora", nullable = false, updatable = false)
    private LocalDateTime dataHora;

    public Long getId() { return id; }
    public Long getUsuarioId() { return usuarioId; }
    public void setUsuarioId(Long usuarioId) { this.usuarioId = usuarioId; }
    public String getNomeUsuario() { return nomeUsuario; }
    public void setNomeUsuario(String nomeUsuario) { this.nomeUsuario = nomeUsuario; }
    public String getPerfil() { return perfil; }
    public void setPerfil(String perfil) { this.perfil = perfil; }
    public String getOperacao() { return operacao; }
    public void setOperacao(String operacao) { this.operacao = operacao; }
    public String getRegistroTipo() { return registroTipo; }
    public void setRegistroTipo(String registroTipo) { this.registroTipo = registroTipo; }
    public Long getRegistroId() { return registroId; }
    public void setRegistroId(Long registroId) { this.registroId = registroId; }
    public String getDescricao() { return descricao; }
    public void setDescricao(String descricao) { this.descricao = descricao; }
    public LocalDateTime getDataHora() { return dataHora; }
    public void setDataHora(LocalDateTime dataHora) { this.dataHora = dataHora; }
}
