package com.senac.estoque.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import org.hibernate.annotations.TenantId;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "produtos")
public class Produto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @TenantId
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @NotBlank
    private String nome;

    private String descricao;

    private Double precoUnitario;

    @Column(precision = 19, scale = 2)
    private BigDecimal custoCompraUnitario;

    @Column(precision = 19, scale = 2)
    private BigDecimal precoVendaUnitario;

    private Integer quantidadeEstoque;

    private Integer estoqueMinimo;

    private Long categoriaId;

    @Column(name = "data_validade")
    private LocalDate dataValidade;

    public Produto() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNome() { return nome; }
    public void setNome(String nome) { this.nome = nome; }
    public String getDescricao() { return descricao; }
    public void setDescricao(String descricao) { this.descricao = descricao; }
    public Double getPrecoUnitario() { return precoUnitario; }
    public void setPrecoUnitario(Double precoUnitario) { this.precoUnitario = precoUnitario; }
    public BigDecimal getCustoCompraUnitario() { return custoCompraUnitario; }
    public void setCustoCompraUnitario(BigDecimal custoCompraUnitario) { this.custoCompraUnitario = custoCompraUnitario; }
    public BigDecimal getPrecoVendaUnitario() { return precoVendaUnitario; }
    public void setPrecoVendaUnitario(BigDecimal precoVendaUnitario) { this.precoVendaUnitario = precoVendaUnitario; }
    @Transient
    public BigDecimal getLucroBrutoUnitario() {
        if (custoCompraUnitario == null || precoVendaUnitario == null) return null;
        if (custoCompraUnitario.signum() < 0 || precoVendaUnitario.signum() < 0) return null;
        return precoVendaUnitario.subtract(custoCompraUnitario);
    }
    public Integer getQuantidadeEstoque() { return quantidadeEstoque; }
    public void setQuantidadeEstoque(Integer quantidadeEstoque) { this.quantidadeEstoque = quantidadeEstoque; }
    public Integer getEstoqueMinimo() { return estoqueMinimo; }
    public void setEstoqueMinimo(Integer estoqueMinimo) { this.estoqueMinimo = estoqueMinimo; }
    public Long getCategoriaId() { return categoriaId; }
    public void setCategoriaId(Long categoriaId) { this.categoriaId = categoriaId; }
    public LocalDate getDataValidade() { return dataValidade; }
    public void setDataValidade(LocalDate dataValidade) { this.dataValidade = dataValidade; }
}
