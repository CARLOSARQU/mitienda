package com.mitienda.catalog.repo;

import java.util.List;
import java.util.Optional;

import com.mitienda.catalog.domain.CatalogProduct;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CatalogProductRepository extends JpaRepository<CatalogProduct, Long> {

	Optional<CatalogProduct> findByBarcode(String barcode);

	boolean existsByBarcode(String barcode);

	boolean existsByBarcodeAndIdNot(String barcode, Long id);

	List<CatalogProduct> findAllByOrderByNameAsc(Pageable pageable);

	List<CatalogProduct> findByNameContainingIgnoreCaseOrBarcodeStartingWithOrderByNameAsc(String name, String barcode,
			Pageable pageable);

}
