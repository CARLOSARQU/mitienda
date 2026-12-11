package com.mitienda.sales.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;

import com.mitienda.auth.domain.AppUser;
import com.mitienda.auth.repo.AppUserRepository;
import com.mitienda.catalog.domain.MovementType;
import com.mitienda.catalog.domain.Product;
import com.mitienda.catalog.domain.StockMovement;
import com.mitienda.catalog.repo.ProductRepository;
import com.mitienda.catalog.repo.StockMovementRepository;
import com.mitienda.sales.domain.CashSession;
import com.mitienda.sales.domain.PaymentMethod;
import com.mitienda.sales.domain.PaymentType;
import com.mitienda.sales.domain.Sale;
import com.mitienda.sales.domain.SaleItem;
import com.mitienda.sales.repo.CashSessionRepository;
import com.mitienda.sales.repo.SaleRepository;
import com.mitienda.shop.domain.Shop;
import com.mitienda.shop.service.ShopService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Sales and their stock movements scoped to the memberships of the current user.
 */
@Service
@Transactional
public class SaleService {

	private final ShopService shopService;

	private final ProductRepository productRepository;

	private final SaleRepository saleRepository;

	private final CashSessionRepository cashSessionRepository;

	private final StockMovementRepository stockMovementRepository;

	private final AppUserRepository appUserRepository;

	public SaleService(ShopService shopService, ProductRepository productRepository, SaleRepository saleRepository,
			CashSessionRepository cashSessionRepository, StockMovementRepository stockMovementRepository,
			AppUserRepository appUserRepository) {
		this.shopService = shopService;
		this.productRepository = productRepository;
		this.saleRepository = saleRepository;
		this.cashSessionRepository = cashSessionRepository;
		this.stockMovementRepository = stockMovementRepository;
		this.appUserRepository = appUserRepository;
	}

	/**
	 * Registers a cash sale and its stock movements.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param paymentMethod the payment method used
	 * @param items the products and quantities sold
	 * @param note an optional note
	 * @return the saved sale
	 * @throws IllegalArgumentException if the sale has no items, a quantity is not
	 * positive or a product is inactive
	 * @throws ResponseStatusException with 409 if the shop uses a cash drawer and
	 * has no open session, or 404 if a product does not exist in the shop
	 */
	public Sale create(long userId, long shopId, PaymentMethod paymentMethod, List<ItemRequest> items, String note) {
		Shop shop = shopService.membershipForMember(userId, shopId).getShop();
		if (items == null || items.isEmpty()) {
			throw new IllegalArgumentException("Sale requires at least one item");
		}
		CashSession cashSession = null;
		if (shop.isUsesCashDrawer()) {
			cashSession = cashSessionRepository.findFirstByShop_IdAndClosedAtIsNull(shopId)
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "No open cash session"));
		}
		AppUser soldBy = appUserRepository.getReferenceById(userId);
		Sale sale = new Sale(shop, soldBy, cashSession, PaymentType.CASH, paymentMethod, note, Instant.now());
		BigDecimal total = BigDecimal.ZERO;
		for (ItemRequest request : items) {
			BigDecimal quantity = request.quantity();
			if (quantity == null || quantity.signum() <= 0) {
				throw new IllegalArgumentException("Quantity must be positive");
			}
			Product product = productRepository.findByIdAndShop_Id(request.productId(), shopId)
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
			if (!product.isActive()) {
				throw new IllegalArgumentException("Product is not active");
			}
			BigDecimal unitPrice = product.getSalePrice();
			BigDecimal subtotal = unitPrice.multiply(quantity).setScale(2, RoundingMode.HALF_UP);
			sale.addItem(new SaleItem(shop, product, product.getName(), unitPrice, quantity, subtotal));
			total = total.add(subtotal);
		}
		sale.setTotal(total.setScale(2, RoundingMode.HALF_UP));
		Sale saved = saleRepository.saveAndFlush(sale);
		for (SaleItem item : saved.getItems()) {
			StockMovement movement = new StockMovement(shop, item.getProduct(), item.getQuantity().negate(),
					MovementType.SALE, saved.getId(), "Sale " + saved.getId(), soldBy, Instant.now());
			stockMovementRepository.save(movement);
		}
		return saved;
	}

	public record ItemRequest(Long productId, BigDecimal quantity) {
	}

}
