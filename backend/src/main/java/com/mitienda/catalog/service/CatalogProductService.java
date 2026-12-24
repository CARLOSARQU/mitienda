package com.mitienda.catalog.service;

import java.time.Instant;
import java.util.List;

import com.mitienda.catalog.domain.CatalogProduct;
import com.mitienda.catalog.repo.CatalogProductRepository;
import com.mitienda.shared.web.NotFoundException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Global master catalog operations and barcode lookup.
 */
@Service
@Transactional
public class CatalogProductService {

	private static final int MAX_RESULTS = 100;

	private final CatalogProductRepository catalogProductRepository;

	public CatalogProductService(CatalogProductRepository catalogProductRepository) {
		this.catalogProductRepository = catalogProductRepository;
	}

	/**
	 * Finds a master catalog product by barcode for any authenticated user.
	 * @param rawBarcode the requested barcode
	 * @return the matching master catalog product
	 * @throws NotFoundException if the barcode is not in the master catalog
	 */
	@Transactional(readOnly = true)
	public CatalogProduct findByBarcode(String rawBarcode) {
		String barcode = BarcodeNormalizer.normalizeRequired(rawBarcode);
		return catalogProductRepository.findByBarcode(barcode)
				.orElseThrow(() -> new NotFoundException("Barcode not found in master catalog"));
	}

	/**
	 * Lists master catalog products ordered by name, filtered by an optional
	 * barcode prefix or name substring.
	 * @param query optional barcode prefix or name substring, matched
	 * case-insensitively
	 * @return up to 100 matching master catalog products ordered by name
	 */
	@Transactional(readOnly = true)
	public List<CatalogProduct> listCatalogProducts(String query) {
		Pageable limit = PageRequest.of(0, MAX_RESULTS);
		if (query == null || query.isBlank()) {
			return catalogProductRepository.findAllByOrderByNameAsc(limit);
		}
		String term = query.trim();
		return catalogProductRepository
				.findByNameContainingIgnoreCaseOrBarcodeStartingWithOrderByNameAsc(term, term, limit);
	}

	/**
	 * Creates a master catalog product.
	 * @param request the catalog product data
	 * @return the saved catalog product
	 * @throws IllegalArgumentException if the barcode or name is invalid or the
	 * barcode already exists
	 */
	public CatalogProduct createCatalogProduct(CatalogProductRequest request) {
		String barcode = BarcodeNormalizer.normalizeRequired(request.barcode());
		String name = normalizeName(request.name());
		if (catalogProductRepository.existsByBarcode(barcode)) {
			throw new IllegalArgumentException("A catalog product with this barcode already exists");
		}
		Instant now = Instant.now();
		CatalogProduct product = new CatalogProduct(barcode, name, normalizeCategory(request.category()));
		product.setCreatedAt(now);
		product.setUpdatedAt(now);
		return catalogProductRepository.save(product);
	}

	/**
	 * Updates a master catalog product.
	 * @param id the catalog product id
	 * @param request the new catalog product data
	 * @return the saved catalog product
	 * @throws NotFoundException if the catalog product does not exist
	 * @throws IllegalArgumentException if the barcode or name is invalid or the
	 * barcode already exists on another row
	 */
	public CatalogProduct updateCatalogProduct(long id, CatalogProductRequest request) {
		CatalogProduct product = catalogProductRepository.findById(id)
				.orElseThrow(() -> new NotFoundException("Catalog product not found"));
		String barcode = BarcodeNormalizer.normalizeRequired(request.barcode());
		String name = normalizeName(request.name());
		if (catalogProductRepository.existsByBarcodeAndIdNot(barcode, id)) {
			throw new IllegalArgumentException("A catalog product with this barcode already exists");
		}
		product.setBarcode(barcode);
		product.setName(name);
		product.setCategory(normalizeCategory(request.category()));
		product.setUpdatedAt(Instant.now());
		return catalogProductRepository.save(product);
	}

	private static String normalizeName(String raw) {
		String name = raw == null ? "" : raw.trim();
		if (name.isEmpty()) {
			throw new IllegalArgumentException("Catalog product name is required");
		}
		return name;
	}

	private static String normalizeCategory(String raw) {
		if (raw == null) {
			return null;
		}
		String category = raw.trim();
		return category.isEmpty() ? null : category;
	}

	public record CatalogProductRequest(String barcode, String name, String category) {
	}

}
