package com.senac.estoque.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "empresas")
public class Empresa {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(nullable = false, updatable = false)
    private LocalDateTime criadaEm = LocalDateTime.now();

    protected Empresa() {}
    public Empresa(String nome) { this.nome = nome; }
    public Long getId() { return id; }
    public String getNome() { return nome; }
    public LocalDateTime getCriadaEm() { return criadaEm; }
}
