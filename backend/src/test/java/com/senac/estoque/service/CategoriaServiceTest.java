package com.senac.estoque.service;

import com.senac.estoque.model.Categoria;
import com.senac.estoque.repository.CategoriaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoriaServiceTest {

    @InjectMocks
    private CategoriaService categoriaService;

    @Mock
    private CategoriaRepository categoriaRepository;

    @BeforeEach
    void setUp() {
        when(categoriaRepository.save(any(Categoria.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void deveSalvarCategoria() {
        Categoria categoria = new Categoria(null, "Nova");

        Categoria categoriaSalva = categoriaService.salvar(categoria);

        assertEquals("Nova", categoriaSalva.getNome());
        verify(categoriaRepository).save(categoria);
    }
}
