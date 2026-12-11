package com.mitienda.catalog.repo;

import java.math.BigDecimal;

import com.mitienda.catalog.domain.StockMovement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

	@Query("select coalesce(sum(m.quantity), 0) from StockMovement m where m.product.id = :productId")
	BigDecimal balanceForProduct(@Param("productId") Long productId);

}
