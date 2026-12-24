package com.mitienda.catalog.repo;

import java.util.List;
import java.util.Optional;

import com.mitienda.catalog.domain.Product;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, Long> {

	List<Product> findByShop_IdOrderByNameAsc(Long shopId);

	Optional<Product> findByIdAndShop_Id(Long id, Long shopId);

	boolean existsByShop_IdAndBarcode(Long shopId, String barcode);

	boolean existsByShop_IdAndBarcodeAndIdNot(Long shopId, String barcode, Long id);

}
