package com.mitienda.credit.repo;

import java.util.List;
import java.util.Optional;

import com.mitienda.credit.domain.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

	List<Customer> findByShop_IdOrderByNameAsc(Long shopId);

	Optional<Customer> findByIdAndShop_Id(Long id, Long shopId);

}
