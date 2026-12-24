package com.mitienda.shop.repo;

import java.util.List;

import com.mitienda.shop.domain.Shop;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShopRepository extends JpaRepository<Shop, Long> {

	List<Shop> findAllByOrderByNameAsc();

}
