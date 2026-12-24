package com.mitienda.catalog.web;

import com.mitienda.catalog.domain.CatalogProduct;
import com.mitienda.catalog.domain.Category;
import com.mitienda.catalog.service.CatalogProductService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/catalog/barcodes")
public class CatalogLookupController {

	private final CatalogProductService catalogProductService;

	public CatalogLookupController(CatalogProductService catalogProductService) {
		this.catalogProductService = catalogProductService;
	}

	@GetMapping("/{barcode}")
	public CatalogProductResponse lookup(@PathVariable String barcode) {
		return toResponse(catalogProductService.findByBarcode(barcode));
	}

	private static CatalogProductResponse toResponse(CatalogProduct product) {
		Category category = product.getCategory();
		CategoryResponse categoryResponse = category == null ? null
				: new CategoryResponse(category.getId(), category.getName());
		return new CatalogProductResponse(product.getId(), product.getBarcode(), product.getName(), categoryResponse);
	}

	public record CatalogProductResponse(long id, String barcode, String name, CategoryResponse category) {
	}

	public record CategoryResponse(long id, String name) {
	}

}
