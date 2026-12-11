package com.mitienda.credit.repo;

import java.math.BigDecimal;
import java.util.List;

import com.mitienda.credit.domain.CreditMovement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CreditMovementRepository extends JpaRepository<CreditMovement, Long> {

	@Query("select coalesce(sum(m.amount), 0) from CreditMovement m where m.customer.id = :customerId")
	BigDecimal balanceForCustomer(@Param("customerId") Long customerId);

	List<CreditMovement> findByCustomer_IdOrderByCreatedAtDesc(Long customerId);

}
