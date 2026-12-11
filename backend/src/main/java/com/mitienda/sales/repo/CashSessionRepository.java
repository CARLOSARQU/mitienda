package com.mitienda.sales.repo;

import java.util.Optional;

import com.mitienda.sales.domain.CashSession;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CashSessionRepository extends JpaRepository<CashSession, Long> {

	Optional<CashSession> findFirstByShop_IdAndClosedAtIsNull(Long shopId);

}
