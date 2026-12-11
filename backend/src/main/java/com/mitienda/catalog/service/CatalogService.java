package com.mitienda.catalog.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.mitienda.catalog.domain.Product;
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

	public CatalogService(ShopService shopService, ProductRepository productRepository) {
		this.shopService = shopService;
		this.productRepository = productRepository;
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
	 */
	public Product createProduct(long userId, long shopId, ProductRequest request) {
		shopService.requireOwner(userId, shopId);
		Shop shop = shopService.shopForMember(userId, shopId);
		Product product = new Product(shop, request.name(), request.category(), request.salePrice(),
				request.costPrice());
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
	 */
	public Product updateProduct(long userId, long shopId, long productId, ProductRequest request) {
		shopService.requireOwner(userId, shopId);
		Product product = productRepository.findByIdAndShop_Id(productId, shopId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
		product.setName(request.name());
		product.setCategory(request.category());
		product.setSalePrice(request.salePrice());
		product.setCostPrice(request.costPrice());
		if (request.active() != null) {
			product.setActive(request.active());
		}
		product.setUpdatedAt(Instant.now());
		return productRepository.save(product);
	}

	public record ProductRequest(String name, String category, BigDecimal salePrice, BigDecimal costPrice,
			Boolean active) {
	}

}
