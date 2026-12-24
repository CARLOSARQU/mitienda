package com.mitienda.catalog.web;

import java.math.BigDecimal;
import java.util.List;

import com.mitienda.catalog.domain.Category;
import com.mitienda.catalog.domain.Product;
import com.mitienda.catalog.domain.ProductUnit;
import com.mitienda.catalog.service.CatalogService;
import com.mitienda.catalog.service.CatalogService.ProductRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/shops/{shopId}/products")
public class CatalogController {

	private final CatalogService catalogService;

	public CatalogController(CatalogService catalogService) {
		this.catalogService = catalogService;
	}

	@GetMapping
	public List<ProductResponse> listProducts(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId) {
		long userId = Long.parseLong(jwt.getSubject());
		return catalogService.listProducts(userId, shopId).stream()
				.map(CatalogController::toResponse)
				.toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ProductResponse createProduct(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@Valid @RequestBody ProductBody body) {
		long userId = Long.parseLong(jwt.getSubject());
		Product product = catalogService.createProduct(userId, shopId, toRequest(body));
		return toResponse(product);
	}

	@PutMapping("/{productId}")
	public ProductResponse updateProduct(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@PathVariable long productId, @Valid @RequestBody ProductBody body) {
		long userId = Long.parseLong(jwt.getSubject());
		Product product = catalogService.updateProduct(userId, shopId, productId, toRequest(body));
		return toResponse(product);
	}

	private static ProductRequest toRequest(ProductBody body) {
		return new ProductRequest(body.name(), body.categoryId(), body.barcode(), body.unit(), body.salePrice(),
				body.costPrice(), body.active());
	}

	private static ProductResponse toResponse(Product product) {
		Category category = product.getCategory();
		CategoryResponse categoryResponse = category == null ? null
				: new CategoryResponse(category.getId(), category.getName());
		return new ProductResponse(product.getId(), product.getName(), categoryResponse, product.getBarcode(),
				product.getUnit(), product.getSalePrice(), product.getCostPrice(), product.isActive());
	}

	public record ProductResponse(long id, String name, CategoryResponse category, String barcode, ProductUnit unit,
			BigDecimal salePrice, BigDecimal costPrice, boolean active) {
	}

	public record CategoryResponse(long id, String name) {
	}

	public record ProductBody(@NotBlank String name, Long categoryId, String barcode, ProductUnit unit,
			@NotNull @DecimalMin("0.00") BigDecimal salePrice, @DecimalMin("0.00") BigDecimal costPrice,
			Boolean active) {
	}

}
