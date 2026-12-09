package com.senac.estoque.repository;

import com.senac.estoque.model.Produto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProdutoRepository extends JpaRepository<Produto, Long> {
	@Modifying
	@Query("update Produto p set p.categoriaId = null where p.categoriaId = :categoriaId and p.empresaId = :empresaId")
	int desassociarCategoria(@Param("categoriaId") Long categoriaId, @Param("empresaId") Long empresaId);

	@Query("select count(p) from Produto p where p.custoCompraUnitario is null or p.precoVendaUnitario is null or p.custoCompraUnitario < 0 or p.precoVendaUnitario < 0")
	long countComDadosFinanceirosIncompletos();
}
