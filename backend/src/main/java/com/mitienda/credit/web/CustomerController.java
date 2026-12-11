package com.mitienda.credit.web;

import java.util.List;

import com.mitienda.credit.domain.Customer;
import com.mitienda.credit.service.CustomerService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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
@RequestMapping("/api/v1/shops/{shopId}/customers")
public class CustomerController {

	private final CustomerService customerService;

	public CustomerController(CustomerService customerService) {
		this.customerService = customerService;
	}

	@GetMapping
	public List<CustomerResponse> list(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId) {
		long userId = Long.parseLong(jwt.getSubject());
		return customerService.list(userId, shopId).stream()
				.map(CustomerController::toResponse)
				.toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public CustomerResponse create(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@Valid @RequestBody CustomerBody body) {
		long userId = Long.parseLong(jwt.getSubject());
		Customer customer = customerService.create(userId, shopId, body.name(), body.phone());
		return toResponse(customer);
	}

	@PutMapping("/{customerId}")
	public CustomerResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@PathVariable long customerId, @Valid @RequestBody CustomerBody body) {
		long userId = Long.parseLong(jwt.getSubject());
		Customer customer = customerService.update(userId, shopId, customerId, body.name(), body.phone(),
				body.active());
		return toResponse(customer);
	}

	private static CustomerResponse toResponse(Customer customer) {
		return new CustomerResponse(customer.getId(), customer.getName(), customer.getPhone(), customer.isActive());
	}

	public record CustomerResponse(long id, String name, String phone, boolean active) {
	}

	public record CustomerBody(@NotBlank String name, String phone, Boolean active) {
	}

}
