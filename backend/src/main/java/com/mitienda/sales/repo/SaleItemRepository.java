package com.mitienda.sales.repo;

import java.util.Collection;
import java.util.List;

import com.mitienda.sales.domain.SaleItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SaleItemRepository extends JpaRepository<SaleItem, Long> {

	@Query("select i from SaleItem i join fetch i.product where i.sale.id in :saleIds order by i.id asc")
	List<SaleItem> findBySaleIds(@Param("saleIds") Collection<Long> saleIds);

}
