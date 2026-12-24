package com.mitienda.catalog.web;

import java.util.List;

import com.mitienda.catalog.domain.CatalogProduct;
import com.mitienda.catalog.service.CatalogProductService;
import com.mitienda.catalog.service.CatalogProductService.CatalogProductRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/catalog-products")
public class AdminCatalogController {

	private final CatalogProductService catalogProductService;

	public AdminCatalogController(CatalogProductService catalogProductService) {
		this.catalogProductService = catalogProductService;
	}

	@GetMapping
	public List<CatalogProductResponse> list(@RequestParam(required = false) String query) {
		return catalogProductService.listCatalogProducts(query).stream()
				.map(AdminCatalogController::toResponse)
				.toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public CatalogProductResponse create(@Valid @RequestBody CatalogProductBody body) {
		return toResponse(catalogProductService.createCatalogProduct(toRequest(body)));
	}

	@PutMapping("/{id}")
	public CatalogProductResponse update(@PathVariable long id, @Valid @RequestBody CatalogProductBody body) {
		return toResponse(catalogProductService.updateCatalogProduct(id, toRequest(body)));
	}

	private static CatalogProductRequest toRequest(CatalogProductBody body) {
		return new CatalogProductRequest(body.barcode(), body.name(), body.category());
	}

	private static CatalogProductResponse toResponse(CatalogProduct product) {
		return new CatalogProductResponse(product.getId(), product.getBarcode(), product.getName(),
				product.getCategory());
	}

	public record CatalogProductBody(String barcode, @NotBlank String name, String category) {
	}

	public record CatalogProductResponse(long id, String barcode, String name, String category) {
	}

}
