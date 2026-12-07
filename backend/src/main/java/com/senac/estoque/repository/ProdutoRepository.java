package com.senac.estoque.repository;

import com.senac.estoque.model.Produto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProdutoRepository extends JpaRepository<Produto, Long> {
	@Query("select count(p) from Produto p where p.custoCompraUnitario is null or p.precoVendaUnitario is null or p.custoCompraUnitario < 0 or p.precoVendaUnitario < 0")
	long countComDadosFinanceirosIncompletos();
}
