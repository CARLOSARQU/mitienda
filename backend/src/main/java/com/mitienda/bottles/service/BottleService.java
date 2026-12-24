package com.mitienda.bottles.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.mitienda.auth.repo.AppUserRepository;
import com.mitienda.bottles.domain.BottleMovement;
import com.mitienda.bottles.domain.BottleMovementType;
import com.mitienda.bottles.repo.BottleMovementRepository;
import com.mitienda.credit.domain.Customer;
import com.mitienda.credit.repo.CustomerRepository;
import com.mitienda.shop.domain.Shop;
import com.mitienda.shop.service.ShopService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Bottle deposit ledger scoped to the memberships of the current user.
 */
@Service
@Transactional
public class BottleService {

	private final ShopService shopService;

	private final CustomerRepository customerRepository;

	private final BottleMovementRepository bottleMovementRepository;

	private final AppUserRepository appUserRepository;

	public BottleService(ShopService shopService, CustomerRepository customerRepository,
			BottleMovementRepository bottleMovementRepository, AppUserRepository appUserRepository) {
		this.shopService = shopService;
		this.customerRepository = customerRepository;
		this.bottleMovementRepository = bottleMovementRepository;
		this.appUserRepository = appUserRepository;
	}

	/**
	 * Registers a bottle loan or return for a customer, signing the stored values.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param customerId the customer taking or returning bottles
	 * @param type whether bottles leave the shop or come back
	 * @param bottleQty the positive number of bottles moved
	 * @param depositAmount the positive deposit moved, or null for zero
	 * @param note an optional note
	 * @return the saved movement with signed quantity and deposit
	 * @throws IllegalArgumentException if the type is missing, the quantity is not
	 * positive or the deposit is negative
	 * @throws ResponseStatusException with 404 if the customer does not exist in
	 * the shop
	 */
	public BottleMovement registerMovement(long userId, long shopId, long customerId, BottleMovementType type,
			Integer bottleQty, BigDecimal depositAmount, String note) {
		Shop shop = shopService.membershipForMember(userId, shopId).getShop();
		if (type == null) {
			throw new IllegalArgumentException("Movement type is required");
		}
		if (bottleQty == null || bottleQty < 1) {
			throw new IllegalArgumentException("Bottle quantity must be at least 1");
		}
		BigDecimal deposit = (depositAmount == null) ? BigDecimal.ZERO : depositAmount;
		if (deposit.signum() < 0) {
			throw new IllegalArgumentException("Deposit amount cannot be negative");
		}
		Customer customer = findCustomer(shopId, customerId);
		int signedQty = (type == BottleMovementType.OUT) ? bottleQty : -bottleQty;
		BigDecimal signedDeposit = (type == BottleMovementType.OUT) ? deposit : deposit.negate();
		BottleMovement movement = new BottleMovement(shop, customer, type, signedQty, signedDeposit, note,
				appUserRepository.getReferenceById(userId), Instant.now());
		return bottleMovementRepository.save(movement);
	}

	/**
	 * Computes the bottles and deposit held by a customer.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param customerId the customer to compute the balance for
	 * @return the summed bottle quantity and deposit amount
	 * @throws ResponseStatusException with 404 if the customer does not exist in
	 * the shop
	 */
	@Transactional(readOnly = true)
	public BottleBalance balances(long userId, long shopId, long customerId) {
		shopService.membershipForMember(userId, shopId);
		findCustomer(shopId, customerId);
		Long bottlesHeld = bottleMovementRepository.bottlesHeldForCustomer(customerId);
		BigDecimal depositHeld = bottleMovementRepository.depositHeldForCustomer(customerId);
		return new BottleBalance(customerId, (bottlesHeld == null) ? 0L : bottlesHeld,
				(depositHeld == null) ? BigDecimal.ZERO : depositHeld);
	}

	/**
	 * Lists the bottle movements of a customer, newest first.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param customerId the customer whose movements are listed
	 * @return the customer bottle movements
	 * @throws ResponseStatusException with 404 if the customer does not exist in
	 * the shop
	 */
	@Transactional(readOnly = true)
	public List<BottleMovement> movements(long userId, long shopId, long customerId) {
		shopService.membershipForMember(userId, shopId);
		findCustomer(shopId, customerId);
		return bottleMovementRepository.findByCustomer_IdOrderByCreatedAtDesc(customerId);
	}

	private Customer findCustomer(long shopId, long customerId) {
		return customerRepository.findByIdAndShop_Id(customerId, shopId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found"));
	}

	public record BottleBalance(long customerId, long bottlesHeld, BigDecimal depositHeld) {
	}

}
