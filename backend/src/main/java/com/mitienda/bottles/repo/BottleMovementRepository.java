package com.mitienda.bottles.repo;

import java.math.BigDecimal;
import java.util.List;

import com.mitienda.bottles.domain.BottleMovement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BottleMovementRepository extends JpaRepository<BottleMovement, Long> {

	@Query("select coalesce(sum(m.bottleQty), 0) from BottleMovement m where m.customer.id = :customerId")
	Long bottlesHeldForCustomer(@Param("customerId") Long customerId);

	@Query("select coalesce(sum(m.depositAmount), 0) from BottleMovement m where m.customer.id = :customerId")
	BigDecimal depositHeldForCustomer(@Param("customerId") Long customerId);

	List<BottleMovement> findByCustomer_IdOrderByCreatedAtDesc(Long customerId);

}
