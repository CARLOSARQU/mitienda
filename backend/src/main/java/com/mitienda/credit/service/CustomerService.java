package com.mitienda.credit.service;

import java.time.Instant;
import java.util.List;

import com.mitienda.credit.domain.Customer;
import com.mitienda.credit.repo.CustomerRepository;
import com.mitienda.shared.PhoneNormalizer;
import com.mitienda.shop.domain.Shop;
import com.mitienda.shop.service.ShopService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Customers scoped to the memberships of the current user.
 */
@Service
@Transactional
public class CustomerService {

	private final ShopService shopService;

	private final CustomerRepository customerRepository;

	public CustomerService(ShopService shopService, CustomerRepository customerRepository) {
		this.shopService = shopService;
		this.customerRepository = customerRepository;
	}

	/**
	 * Lists the customers of a shop ordered by name.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @return the customers of the shop
	 */
	@Transactional(readOnly = true)
	public List<Customer> list(long userId, long shopId) {
		shopService.membershipForMember(userId, shopId);
		return customerRepository.findByShop_IdOrderByNameAsc(shopId);
	}

	/**
	 * Creates a customer for the shop.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param name the customer name
	 * @param phone an optional phone number in any accepted Peruvian format
	 * @return the saved customer
	 * @throws IllegalArgumentException if the name is blank or the phone number is
	 * invalid
	 */
	public Customer create(long userId, long shopId, String name, String phone) {
		Shop shop = shopService.membershipForMember(userId, shopId).getShop();
		if (name == null || name.isBlank()) {
			throw new IllegalArgumentException("Customer name is required");
		}
		return customerRepository.save(new Customer(shop, name, normalizePhone(phone)));
	}

	/**
	 * Updates the editable fields of a customer.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param customerId the customer to update
	 * @param name the new name when present
	 * @param phone the new phone when present; blank clears it
	 * @param active the new active flag when present
	 * @return the saved customer
	 * @throws IllegalArgumentException if the name is blank or the phone number is
	 * invalid
	 * @throws ResponseStatusException with 404 if the customer does not exist in
	 * the shop
	 */
	public Customer update(long userId, long shopId, long customerId, String name, String phone, Boolean active) {
		shopService.membershipForMember(userId, shopId);
		Customer customer = customerRepository.findByIdAndShop_Id(customerId, shopId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found"));
		if (name != null) {
			if (name.isBlank()) {
				throw new IllegalArgumentException("Customer name must not be blank");
			}
			customer.setName(name);
		}
		if (phone != null) {
			customer.setPhone(normalizePhone(phone));
		}
		if (active != null) {
			customer.setActive(active);
		}
		customer.setUpdatedAt(Instant.now());
		return customerRepository.save(customer);
	}

	private static String normalizePhone(String phone) {
		return (phone == null || phone.isBlank()) ? null : PhoneNormalizer.normalize(phone);
	}

}
