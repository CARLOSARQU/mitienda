package com.mitienda.sales.repo;

import java.math.BigDecimal;

import com.mitienda.sales.domain.PaymentMethod;
import com.mitienda.sales.domain.Sale;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SaleRepository extends JpaRepository<Sale, Long> {

	@Query("select coalesce(sum(s.total), 0) from Sale s where s.cashSession.id = :sessionId and s.paymentMethod = :method")
	BigDecimal sumTotalBySessionAndMethod(@Param("sessionId") Long sessionId, @Param("method") PaymentMethod method);

}
