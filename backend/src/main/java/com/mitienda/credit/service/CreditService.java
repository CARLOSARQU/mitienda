package com.mitienda.credit.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.mitienda.auth.repo.AppUserRepository;
import com.mitienda.credit.domain.CreditMovement;
import com.mitienda.credit.domain.CreditMovementType;
import com.mitienda.credit.domain.Customer;
import com.mitienda.credit.repo.CreditMovementRepository;
import com.mitienda.credit.repo.CustomerRepository;
import com.mitienda.sales.domain.PaymentMethod;
import com.mitienda.shop.domain.Shop;
import com.mitienda.shop.service.ShopService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Customer credit ledger scoped to the memberships of the current user.
 */
@Service
@Transactional
public class CreditService {

	private final ShopService shopService;

	private final CustomerRepository customerRepository;

	private final CreditMovementRepository creditMovementRepository;

	private final AppUserRepository appUserRepository;

	public CreditService(ShopService shopService, CustomerRepository customerRepository,
			CreditMovementRepository creditMovementRepository, AppUserRepository appUserRepository) {
		this.shopService = shopService;
		this.customerRepository = customerRepository;
		this.creditMovementRepository = creditMovementRepository;
		this.appUserRepository = appUserRepository;
	}

	/**
	 * Computes the current debt of a customer.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param customerId the customer to compute the balance for
	 * @return the signed sum of the customer credit movements
	 * @throws ResponseStatusException with 404 if the customer does not exist in
	 * the shop
	 */
	@Transactional(readOnly = true)
	public BigDecimal debt(long userId, long shopId, long customerId) {
		shopService.membershipForMember(userId, shopId);
		findCustomer(shopId, customerId);
		return creditMovementRepository.balanceForCustomer(customerId);
	}

	/**
	 * Lists the credit movements of a customer, newest first.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param customerId the customer whose movements are listed
	 * @return the customer credit movements
	 * @throws ResponseStatusException with 404 if the customer does not exist in
	 * the shop
	 */
	@Transactional(readOnly = true)
	public List<CreditMovement> movements(long userId, long shopId, long customerId) {
		shopService.membershipForMember(userId, shopId);
		findCustomer(shopId, customerId);
		return creditMovementRepository.findByCustomer_IdOrderByCreatedAtDesc(customerId);
	}

	/**
	 * Registers a payment against the debt of a customer.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param customerId the customer paying
	 * @param amount the positive amount paid
	 * @param paymentMethod the method used for the payment
	 * @param note an optional note
	 * @return the saved negative PAYMENT movement
	 * @throws IllegalArgumentException if the amount is not positive or the payment
	 * method is missing
	 * @throws ResponseStatusException with 404 if the customer does not exist in
	 * the shop
	 */
	public CreditMovement registerPayment(long userId, long shopId, long customerId, BigDecimal amount,
			PaymentMethod paymentMethod, String note) {
		Shop shop = shopService.membershipForMember(userId, shopId).getShop();
		if (amount == null || amount.signum() <= 0) {
			throw new IllegalArgumentException("Payment amount must be positive");
		}
		if (paymentMethod == null) {
			throw new IllegalArgumentException("Payment method is required");
		}
		Customer customer = findCustomer(shopId, customerId);
		CreditMovement movement = new CreditMovement(shop, customer, CreditMovementType.PAYMENT, amount.negate(),
				paymentMethod, null, note, appUserRepository.getReferenceById(userId), Instant.now());
		return creditMovementRepository.save(movement);
	}

	/**
	 * Records the charge of a credit sale; used by the sales flow.
	 * @param userId the current user id
	 * @param shop the shop that made the sale
	 * @param customer the customer charged
	 * @param amount the positive sale total
	 * @param saleId the sale that produced the charge
	 * @param note an optional note
	 * @return the saved positive CHARGE movement
	 * @throws IllegalArgumentException if the amount is not positive
	 */
	public CreditMovement recordCharge(long userId, Shop shop, Customer customer, BigDecimal amount, Long saleId,
			String note) {
		if (amount == null || amount.signum() <= 0) {
			throw new IllegalArgumentException("Charge amount must be positive");
		}
		CreditMovement movement = new CreditMovement(shop, customer, CreditMovementType.CHARGE, amount, null, saleId,
				note, appUserRepository.getReferenceById(userId), Instant.now());
		return creditMovementRepository.save(movement);
	}

	private Customer findCustomer(long shopId, long customerId) {
		return customerRepository.findByIdAndShop_Id(customerId, shopId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found"));
	}

}
