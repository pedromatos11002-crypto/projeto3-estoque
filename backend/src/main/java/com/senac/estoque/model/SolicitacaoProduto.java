package com.senac.estoque.model;

import jakarta.persistence.*;
import org.hibernate.annotations.TenantId;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "solicitacoes_produto")
public class SolicitacaoProduto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;
    private Long funcionarioId;
    @Column(nullable = false)
    private String nomeFuncionario;
    private Long produtoId;
    @Column(nullable = false)
    private String nomeProduto;
    @Column(nullable = false, length = 30)
    private String tipo;
    @Column(nullable = false, length = 1000)
    private String justificativa;
    private String nomeProposto;
    @Column(length = 1000)
    private String descricaoProposta;
    private Integer estoqueMinimoProposto;
    private Long categoriaIdProposta;
    private LocalDate dataValidadeProposta;
    @Column(nullable = false, length = 30)
    private String status;
    private Long administradorId;
    @Column(length = 1000)
    private String resposta;
    @Column(name = "data_hora", nullable = false)
    private LocalDateTime dataHora;
    private LocalDateTime dataRevisao;

    public Long getId() { return id; }
    public Long getFuncionarioId() { return funcionarioId; }
    public void setFuncionarioId(Long funcionarioId) { this.funcionarioId = funcionarioId; }
    public String getNomeFuncionario() { return nomeFuncionario; }
    public void setNomeFuncionario(String nomeFuncionario) { this.nomeFuncionario = nomeFuncionario; }
    public Long getProdutoId() { return produtoId; }
    public void setProdutoId(Long produtoId) { this.produtoId = produtoId; }
    public String getNomeProduto() { return nomeProduto; }
    public void setNomeProduto(String nomeProduto) { this.nomeProduto = nomeProduto; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public String getJustificativa() { return justificativa; }
    public void setJustificativa(String justificativa) { this.justificativa = justificativa; }
    public String getNomeProposto() { return nomeProposto; }
    public void setNomeProposto(String nomeProposto) { this.nomeProposto = nomeProposto; }
    public String getDescricaoProposta() { return descricaoProposta; }
    public void setDescricaoProposta(String descricaoProposta) { this.descricaoProposta = descricaoProposta; }
    public Integer getEstoqueMinimoProposto() { return estoqueMinimoProposto; }
    public void setEstoqueMinimoProposto(Integer estoqueMinimoProposto) { this.estoqueMinimoProposto = estoqueMinimoProposto; }
    public Long getCategoriaIdProposta() { return categoriaIdProposta; }
    public void setCategoriaIdProposta(Long categoriaIdProposta) { this.categoriaIdProposta = categoriaIdProposta; }
    public LocalDate getDataValidadeProposta() { return dataValidadeProposta; }
    public void setDataValidadeProposta(LocalDate dataValidadeProposta) { this.dataValidadeProposta = dataValidadeProposta; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getAdministradorId() { return administradorId; }
    public void setAdministradorId(Long administradorId) { this.administradorId = administradorId; }
    public String getResposta() { return resposta; }
    public void setResposta(String resposta) { this.resposta = resposta; }
    public LocalDateTime getDataHora() { return dataHora; }
    public void setDataHora(LocalDateTime dataHora) { this.dataHora = dataHora; }
    public LocalDateTime getDataRevisao() { return dataRevisao; }
    public void setDataRevisao(LocalDateTime dataRevisao) { this.dataRevisao = dataRevisao; }
}
