package com.mitienda.sales.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.mitienda.auth.domain.AppUser;
import com.mitienda.auth.repo.AppUserRepository;
import com.mitienda.catalog.domain.MovementType;
import com.mitienda.catalog.domain.Product;
import com.mitienda.catalog.domain.StockMovement;
import com.mitienda.catalog.repo.ProductRepository;
import com.mitienda.catalog.repo.StockMovementRepository;
import com.mitienda.credit.domain.Customer;
import com.mitienda.credit.repo.CustomerRepository;
import com.mitienda.credit.service.CreditService;
import com.mitienda.sales.domain.CashSession;
import com.mitienda.sales.domain.PaymentMethod;
import com.mitienda.sales.domain.PaymentType;
import com.mitienda.sales.domain.Sale;
import com.mitienda.sales.domain.SaleItem;
import com.mitienda.sales.repo.CashSessionRepository;
import com.mitienda.sales.repo.SaleItemRepository;
import com.mitienda.sales.repo.SaleRepository;
import com.mitienda.shop.domain.Shop;
import com.mitienda.shop.service.ShopService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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

	private static final int DEFAULT_HISTORY_LIMIT = 50;

	private static final int FILTERED_HISTORY_LIMIT = 200;

	private static final Sort HISTORY_ORDER = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

	private final ShopService shopService;

	private final ProductRepository productRepository;

	private final SaleRepository saleRepository;

	private final SaleItemRepository saleItemRepository;

	private final CashSessionRepository cashSessionRepository;

	private final StockMovementRepository stockMovementRepository;

	private final CustomerRepository customerRepository;

	private final CreditService creditService;

	private final AppUserRepository appUserRepository;

	public SaleService(ShopService shopService, ProductRepository productRepository, SaleRepository saleRepository,
			SaleItemRepository saleItemRepository, CashSessionRepository cashSessionRepository,
			StockMovementRepository stockMovementRepository, CustomerRepository customerRepository,
			CreditService creditService, AppUserRepository appUserRepository) {
		this.shopService = shopService;
		this.productRepository = productRepository;
		this.saleRepository = saleRepository;
		this.saleItemRepository = saleItemRepository;
		this.cashSessionRepository = cashSessionRepository;
		this.stockMovementRepository = stockMovementRepository;
		this.customerRepository = customerRepository;
		this.creditService = creditService;
		this.appUserRepository = appUserRepository;
	}

	/**
	 * Registers a cash or credit sale, its stock movements and, for credit sales,
	 * the customer charge.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param paymentType the sale kind; defaults to CASH when null
	 * @param paymentMethod the payment method used for a cash sale
	 * @param customerId the charged customer for a credit sale
	 * @param items the products and quantities sold
	 * @param note an optional note
	 * @return the saved sale
	 * @throws IllegalArgumentException if the sale has no items, a quantity is not
	 * positive, a product is inactive or the payment fields do not match the sale
	 * kind
	 * @throws ResponseStatusException with 409 if the shop uses a cash drawer and
	 * has no open session, or 404 if a product or the customer does not exist in
	 * the shop
	 */
	public Sale create(long userId, long shopId, PaymentType paymentType, PaymentMethod paymentMethod,
			Long customerId, List<ItemRequest> items, String note) {
		Shop shop = shopService.membershipForMember(userId, shopId).getShop();
		PaymentType effectivePaymentType = (paymentType == null) ? PaymentType.CASH : paymentType;
		if (items == null || items.isEmpty()) {
			throw new IllegalArgumentException("Sale requires at least one item");
		}
		CashSession cashSession = null;
		Customer customer = null;
		if (effectivePaymentType == PaymentType.CASH) {
			if (paymentMethod == null) {
				throw new IllegalArgumentException("Cash sales require a payment method");
			}
			if (customerId != null) {
				throw new IllegalArgumentException("Cash sales cannot reference a customer");
			}
			if (shop.isUsesCashDrawer()) {
				cashSession = cashSessionRepository.findFirstByShop_IdAndClosedAtIsNull(shopId)
						.orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "No open cash session"));
			}
		}
		else {
			if (paymentMethod != null) {
				throw new IllegalArgumentException("Credit sales must not carry a payment method");
			}
			if (customerId == null) {
				throw new IllegalArgumentException("Credit sales require a customer");
			}
			customer = customerRepository.findByIdAndShop_Id(customerId, shopId)
					.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found"));
			if (!customer.isActive()) {
				throw new IllegalArgumentException("Customer is not active");
			}
		}
		AppUser soldBy = appUserRepository.getReferenceById(userId);
		Sale sale = new Sale(shop, soldBy, cashSession, effectivePaymentType, paymentMethod, note, Instant.now());
		sale.setCustomerId(customerId);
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
		if (effectivePaymentType == PaymentType.CREDIT) {
			creditService.recordCharge(userId, shop, customer, saved.getTotal(), saved.getId(),
					"Credit sale " + saved.getId());
		}
		return saved;
	}

	/**
	 * Lists the sales of a shop newest first, optionally bounded by creation time.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param fromValue optional ISO-8601 lower bound with offset, inclusive
	 * @param toValue optional ISO-8601 upper bound with offset, exclusive
	 * @return the matching sales, capped at 50 without filters or 200 with filters
	 * @throws IllegalArgumentException if a timestamp is malformed or the range
	 * starts at or after its end
	 */
	@Transactional(readOnly = true)
	public List<SaleHistoryView> history(long userId, long shopId, String fromValue, String toValue) {
		shopService.membershipForMember(userId, shopId);
		Instant from = parseTimestamp(fromValue, "from");
		Instant to = parseTimestamp(toValue, "to");
		if (from != null && to != null && !from.isBefore(to)) {
			throw new IllegalArgumentException("The 'from' timestamp must be before 'to'");
		}
		List<Sale> sales = findHistory(shopId, from, to);
		if (sales.isEmpty()) {
			return List.of();
		}
		Map<Long, List<SaleItem>> itemsBySale = saleItemRepository
				.findBySaleIds(sales.stream().map(Sale::getId).toList()).stream()
				.collect(Collectors.groupingBy(item -> item.getSale().getId(), LinkedHashMap::new,
						Collectors.toList()));
		Map<Long, String> customerNames = customerNamesFor(sales);
		return sales.stream()
				.map(sale -> toHistoryView(sale, itemsBySale.getOrDefault(sale.getId(), List.of()), customerNames))
				.toList();
	}

	private List<Sale> findHistory(long shopId, Instant from, Instant to) {
		if (from == null && to == null) {
			return saleRepository.findByShop_Id(shopId, PageRequest.of(0, DEFAULT_HISTORY_LIMIT, HISTORY_ORDER));
		}
		PageRequest page = PageRequest.of(0, FILTERED_HISTORY_LIMIT, HISTORY_ORDER);
		if (from != null && to != null) {
			return saleRepository.findByShop_IdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(shopId, from, to,
					page);
		}
		if (from != null) {
			return saleRepository.findByShop_IdAndCreatedAtGreaterThanEqual(shopId, from, page);
		}
		return saleRepository.findByShop_IdAndCreatedAtLessThan(shopId, to, page);
	}

	private Map<Long, String> customerNamesFor(List<Sale> sales) {
		Set<Long> customerIds = sales.stream()
				.map(Sale::getCustomerId)
				.filter(Objects::nonNull)
				.collect(Collectors.toSet());
		if (customerIds.isEmpty()) {
			return Map.of();
		}
		return customerRepository.findAllById(customerIds).stream()
				.collect(Collectors.toMap(Customer::getId, Customer::getName));
	}

	private static SaleHistoryView toHistoryView(Sale sale, List<SaleItem> items, Map<Long, String> customerNames) {
		String paymentMethod = (sale.getPaymentMethod() == null) ? null : sale.getPaymentMethod().name();
		Long cashSessionId = (sale.getCashSession() == null) ? null : sale.getCashSession().getId();
		Long customerId = sale.getCustomerId();
		String customerName = (customerId == null) ? null : customerNames.get(customerId);
		List<SaleHistoryView.ItemView> itemViews = items.stream()
				.map(item -> new SaleHistoryView.ItemView(item.getProduct().getId(), item.getProductName(),
						item.getUnitPrice(), item.getQuantity(), item.getSubtotal()))
				.toList();
		return new SaleHistoryView(sale.getId(), sale.getTotal(), sale.getPaymentType().name(), paymentMethod,
				cashSessionId, customerId, customerName, sale.getSoldBy().getFullName(), sale.getNote(),
				sale.getCreatedAt(), itemViews);
	}

	private static Instant parseTimestamp(String value, String name) {
		if (value == null) {
			return null;
		}
		try {
			return OffsetDateTime.parse(value).toInstant();
		}
		catch (DateTimeParseException exception) {
			throw new IllegalArgumentException("Invalid '" + name + "' timestamp: expected ISO-8601 with offset");
		}
	}

	public record ItemRequest(Long productId, BigDecimal quantity) {
	}

}
