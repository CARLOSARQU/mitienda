package com.mitienda.catalog.service;

import java.math.BigDecimal;
import java.time.Instant;

import com.mitienda.auth.repo.AppUserRepository;
import com.mitienda.catalog.domain.MovementType;
import com.mitienda.catalog.domain.Product;
import com.mitienda.catalog.domain.StockMovement;
import com.mitienda.catalog.repo.ProductRepository;
import com.mitienda.catalog.repo.StockMovementRepository;
import com.mitienda.shop.service.ShopService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Stock ledger operations scoped to the memberships of the current user.
 */
@Service
@Transactional
public class StockService {

	private final ShopService shopService;

	private final ProductRepository productRepository;

	private final StockMovementRepository stockMovementRepository;

	private final AppUserRepository appUserRepository;

	public StockService(ShopService shopService, ProductRepository productRepository,
			StockMovementRepository stockMovementRepository, AppUserRepository appUserRepository) {
		this.shopService = shopService;
		this.productRepository = productRepository;
		this.stockMovementRepository = stockMovementRepository;
		this.appUserRepository = appUserRepository;
	}

	/**
	 * Registers an initial, purchase or adjustment movement; only the owner may do
	 * it. SALE movements belong to the sales flow.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param productId the product to move stock for
	 * @param type the movement type
	 * @param quantity the signed quantity
	 * @param note an optional note
	 * @return the saved movement
	 * @throws IllegalArgumentException if the type is SALE or the quantity is
	 * invalid for the type
	 * @throws ResponseStatusException with 404 if the product does not exist in
	 * the shop
	 */
	public StockMovement registerMovement(long userId, long shopId, long productId, MovementType type,
			BigDecimal quantity, String note) {
		shopService.requireOwner(userId, shopId);
		if (type == MovementType.SALE) {
			throw new IllegalArgumentException("SALE movements are produced by sales");
		}
		validateQuantity(type, quantity);
		Product product = productRepository.findByIdAndShop_Id(productId, shopId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
		StockMovement movement = new StockMovement(product.getShop(), product, quantity, type, null, note,
				appUserRepository.getReferenceById(userId), Instant.now());
		return stockMovementRepository.save(movement);
	}

	/**
	 * Computes the current stock balance of a product for any member of the shop.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param productId the product to compute the balance for
	 * @return the signed sum of the product movements
	 * @throws ResponseStatusException with 404 if the product does not exist in
	 * the shop
	 */
	@Transactional(readOnly = true)
	public BigDecimal balance(long userId, long shopId, long productId) {
		shopService.membershipForMember(userId, shopId);
		productRepository.findByIdAndShop_Id(productId, shopId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
		return stockMovementRepository.balanceForProduct(productId);
	}

	private static void validateQuantity(MovementType type, BigDecimal quantity) {
		if (quantity == null) {
			throw new IllegalArgumentException("Quantity is required");
		}
		if ((type == MovementType.INITIAL || type == MovementType.PURCHASE) && quantity.signum() != 1) {
			throw new IllegalArgumentException("INITIAL and PURCHASE movements require a positive quantity");
		}
		if (type == MovementType.ADJUSTMENT && quantity.signum() == 0) {
			throw new IllegalArgumentException("ADJUSTMENT movements require a non-zero quantity");
		}
	}

}
