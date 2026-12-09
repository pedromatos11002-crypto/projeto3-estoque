package com.senac.estoque.model;

import jakarta.persistence.*;
import org.hibernate.annotations.TenantId;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "movimentacoes")
public class Movimentacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    private Long produtoId;

    private Long usuarioId;

    @Enumerated(EnumType.STRING)
    private TipoMovimentacao tipo;

    @Enumerated(EnumType.STRING)
    private MotivoMovimentacao motivo;

    private Integer quantidade;

    private LocalDateTime data;

    private String observacao;

    private String nomeProdutoSnapshot;

    @Column(precision = 19, scale = 2)
    private BigDecimal custoCompraUnitarioSnapshot;

    @Column(precision = 19, scale = 2)
    private BigDecimal precoVendaUnitarioSnapshot;

    public Movimentacao() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getProdutoId() { return produtoId; }
    public void setProdutoId(Long produtoId) { this.produtoId = produtoId; }
    public Long getUsuarioId() { return usuarioId; }
    public void setUsuarioId(Long usuarioId) { this.usuarioId = usuarioId; }
    public TipoMovimentacao getTipo() { return tipo; }
    public void setTipo(TipoMovimentacao tipo) { this.tipo = tipo; }
    public MotivoMovimentacao getMotivo() { return motivo; }
    public void setMotivo(MotivoMovimentacao motivo) { this.motivo = motivo; }
    public Integer getQuantidade() { return quantidade; }
    public void setQuantidade(Integer quantidade) { this.quantidade = quantidade; }
    public LocalDateTime getData() { return data; }
    public void setData(LocalDateTime data) { this.data = data; }
    public String getObservacao() { return observacao; }
    public void setObservacao(String observacao) { this.observacao = observacao; }
    public String getNomeProdutoSnapshot() { return nomeProdutoSnapshot; }
    public void setNomeProdutoSnapshot(String nomeProdutoSnapshot) { this.nomeProdutoSnapshot = nomeProdutoSnapshot; }
    public BigDecimal getCustoCompraUnitarioSnapshot() { return custoCompraUnitarioSnapshot; }
    public void setCustoCompraUnitarioSnapshot(BigDecimal custoCompraUnitarioSnapshot) { this.custoCompraUnitarioSnapshot = custoCompraUnitarioSnapshot; }
    public BigDecimal getPrecoVendaUnitarioSnapshot() { return precoVendaUnitarioSnapshot; }
    public void setPrecoVendaUnitarioSnapshot(BigDecimal precoVendaUnitarioSnapshot) { this.precoVendaUnitarioSnapshot = precoVendaUnitarioSnapshot; }
}
