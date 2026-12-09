package com.senac.estoque.controller;

import com.senac.estoque.dto.ResultadoFinanceiroDto;
import com.senac.estoque.service.ResultadoFinanceiroService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/relatorios/financeiro")
@CrossOrigin(origins = "*")
@PreAuthorize("hasRole('ADMIN')")
public class ResultadoFinanceiroController {

    private final ResultadoFinanceiroService resultadoFinanceiroService;

    public ResultadoFinanceiroController(ResultadoFinanceiroService resultadoFinanceiroService) {
        this.resultadoFinanceiroService = resultadoFinanceiroService;
    }

    @GetMapping
    public ResponseEntity<?> consultar(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim
    ) {
        try {
            ResultadoFinanceiroDto resultado = resultadoFinanceiroService.calcular(inicio, fim);
            return ResponseEntity.ok(resultado);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }
}