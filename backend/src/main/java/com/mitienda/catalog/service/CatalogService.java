package com.mitienda.catalog.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.mitienda.catalog.domain.Category;
import com.mitienda.catalog.domain.Product;
import com.mitienda.catalog.domain.ProductUnit;
import com.mitienda.catalog.repo.CategoryRepository;
import com.mitienda.catalog.repo.ProductRepository;
import com.mitienda.shop.domain.Shop;
import com.mitienda.shop.service.ShopService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Product catalog operations scoped to the memberships of the current user.
 */
@Service
@Transactional
public class CatalogService {

	private final ShopService shopService;

	private final ProductRepository productRepository;

	private final CategoryRepository categoryRepository;

	public CatalogService(ShopService shopService, ProductRepository productRepository,
			CategoryRepository categoryRepository) {
		this.shopService = shopService;
		this.productRepository = productRepository;
		this.categoryRepository = categoryRepository;
	}

	/**
	 * Lists the products of a shop for any member of that shop.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @return the shop products ordered by name
	 */
	@Transactional(readOnly = true)
	public List<Product> listProducts(long userId, long shopId) {
		shopService.membershipForMember(userId, shopId);
		return productRepository.findByShop_IdOrderByNameAsc(shopId);
	}

	/**
	 * Creates a product in a shop; only the owner may do it.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param request the product data
	 * @return the saved product
	 * @throws IllegalArgumentException if the category does not exist or the
	 * barcode is invalid or already used in the shop
	 */
	public Product createProduct(long userId, long shopId, ProductRequest request) {
		shopService.requireOwner(userId, shopId);
		Shop shop = shopService.shopForMember(userId, shopId);
		String barcode = BarcodeNormalizer.normalizeOptional(request.barcode());
		if (barcode != null && productRepository.existsByShop_IdAndBarcode(shopId, barcode)) {
			throw new IllegalArgumentException("A product with this barcode already exists in this shop");
		}
		Category category = resolveCategory(request.categoryId());
		ProductUnit unit = request.unit() == null ? ProductUnit.UNIT : request.unit();
		Product product = new Product(shop, request.name(), category, unit, request.salePrice(),
				request.costPrice());
		product.setBarcode(barcode);
		product.setActive(request.active() == null || request.active());
		Instant now = Instant.now();
		product.setCreatedAt(now);
		product.setUpdatedAt(now);
		return productRepository.save(product);
	}

	/**
	 * Updates a product in a shop; only the owner may do it.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param productId the product to update
	 * @param request the new product data
	 * @return the saved product
	 * @throws ResponseStatusException with 404 if the product does not exist in
	 * the shop
	 * @throws IllegalArgumentException if the category does not exist or the
	 * barcode is invalid or already used in the shop
	 */
	public Product updateProduct(long userId, long shopId, long productId, ProductRequest request) {
		shopService.requireOwner(userId, shopId);
		Product product = productRepository.findByIdAndShop_Id(productId, shopId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
		String barcode = BarcodeNormalizer.normalizeOptional(request.barcode());
		if (barcode != null && productRepository.existsByShop_IdAndBarcodeAndIdNot(shopId, barcode, productId)) {
			throw new IllegalArgumentException("A product with this barcode already exists in this shop");
		}
		Category category = resolveCategory(request.categoryId());
		product.setName(request.name());
		product.setCategory(category);
		product.setBarcode(barcode);
		if (request.unit() != null) {
			product.setUnit(request.unit());
		}
		product.setSalePrice(request.salePrice());
		product.setCostPrice(request.costPrice());
		if (request.active() != null) {
			product.setActive(request.active());
		}
		product.setUpdatedAt(Instant.now());
		return productRepository.save(product);
	}

	private Category resolveCategory(Long categoryId) {
		if (categoryId == null) {
			return null;
		}
		return categoryRepository.findById(categoryId)
				.orElseThrow(() -> new IllegalArgumentException("Category not found"));
	}

	public record ProductRequest(String name, Long categoryId, String barcode, ProductUnit unit,
			BigDecimal salePrice, BigDecimal costPrice, Boolean active) {
	}

}
