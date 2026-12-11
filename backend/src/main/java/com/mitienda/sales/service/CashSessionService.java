package com.mitienda.sales.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import com.mitienda.auth.repo.AppUserRepository;
import com.mitienda.sales.domain.CashSession;
import com.mitienda.sales.domain.PaymentMethod;
import com.mitienda.sales.repo.CashSessionRepository;
import com.mitienda.sales.repo.SaleRepository;
import com.mitienda.shop.domain.Shop;
import com.mitienda.shop.service.ShopService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Cash drawer sessions scoped to the memberships of the current user.
 */
@Service
@Transactional
public class CashSessionService {

	private final ShopService shopService;

	private final CashSessionRepository cashSessionRepository;

	private final SaleRepository saleRepository;

	private final AppUserRepository appUserRepository;

	public CashSessionService(ShopService shopService, CashSessionRepository cashSessionRepository,
			SaleRepository saleRepository, AppUserRepository appUserRepository) {
		this.shopService = shopService;
		this.cashSessionRepository = cashSessionRepository;
		this.saleRepository = saleRepository;
		this.appUserRepository = appUserRepository;
	}

	/**
	 * Opens a cash session for a shop that uses a cash drawer.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param openingAmount the cash present when the session starts
	 * @return the saved session
	 * @throws IllegalArgumentException if the shop does not use a cash drawer
	 * @throws ResponseStatusException with 409 if a session is already open
	 */
	public CashSession open(long userId, long shopId, BigDecimal openingAmount) {
		Shop shop = shopService.membershipForMember(userId, shopId).getShop();
		if (!shop.isUsesCashDrawer()) {
			throw new IllegalArgumentException("This shop does not use a cash drawer");
		}
		if (cashSessionRepository.findFirstByShop_IdAndClosedAtIsNull(shopId).isPresent()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "A cash session is already open");
		}
		CashSession session = new CashSession(shop, appUserRepository.getReferenceById(userId), openingAmount);
		return cashSessionRepository.save(session);
	}

	/**
	 * Returns the open session of a shop, if any.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @return the open session or empty when the drawer is closed
	 */
	@Transactional(readOnly = true)
	public Optional<CashSession> current(long userId, long shopId) {
		shopService.membershipForMember(userId, shopId);
		return cashSessionRepository.findFirstByShop_IdAndClosedAtIsNull(shopId);
	}

	/**
	 * Closes a cash session, counting the physical cash against the expected
	 * drawer total (opening amount plus cash sales).
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param sessionId the session to close
	 * @param countedAmount the physical cash counted
	 * @return the closed session
	 * @throws ResponseStatusException with 404 if the session does not exist in the
	 * shop, or 409 if it is already closed
	 */
	public CashSession close(long userId, long shopId, long sessionId, BigDecimal countedAmount) {
		shopService.membershipForMember(userId, shopId);
		CashSession session = cashSessionRepository.findById(sessionId)
				.filter(candidate -> candidate.getShop().getId() == shopId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cash session not found"));
		if (session.getClosedAt() != null) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Cash session is already closed");
		}
		BigDecimal expected = session.getOpeningAmount()
				.add(saleRepository.sumTotalBySessionAndMethod(sessionId, PaymentMethod.CASH));
		BigDecimal difference = countedAmount.subtract(expected);
		session.close(appUserRepository.getReferenceById(userId), Instant.now(), countedAmount, expected, difference);
		return cashSessionRepository.save(session);
	}

}
