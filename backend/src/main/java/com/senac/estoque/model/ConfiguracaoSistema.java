package com.senac.estoque.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "configuracoes_sistema")
public class ConfiguracaoSistema {

    @Id
    private Long id;

    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "nome_comercio", nullable = false, length = 120)
    private String nomeComercio;

    @Column(length = 32)
    private String documento;

    @Column(name = "email_contato", length = 255)
    private String emailContato;

    @Column(length = 40)
    private String telefone;

    @Column(name = "estoque_baixo_padrao", nullable = false)
    private int estoqueBaixoPadrao;

    @Column(name = "dias_alerta_validade", nullable = false)
    private int diasAlertaValidade;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNomeComercio() { return nomeComercio; }
    public void setNomeComercio(String nomeComercio) { this.nomeComercio = nomeComercio; }
    public String getDocumento() { return documento; }
    public void setDocumento(String documento) { this.documento = documento; }
    public String getEmailContato() { return emailContato; }
    public void setEmailContato(String emailContato) { this.emailContato = emailContato; }
    public String getTelefone() { return telefone; }
    public void setTelefone(String telefone) { this.telefone = telefone; }
    public int getEstoqueBaixoPadrao() { return estoqueBaixoPadrao; }
    public void setEstoqueBaixoPadrao(int estoqueBaixoPadrao) { this.estoqueBaixoPadrao = estoqueBaixoPadrao; }
    public int getDiasAlertaValidade() { return diasAlertaValidade; }
    public void setDiasAlertaValidade(int diasAlertaValidade) { this.diasAlertaValidade = diasAlertaValidade; }
}
