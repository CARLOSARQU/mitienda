package com.mitienda.credit.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.mitienda.credit.domain.CreditMovement;
import com.mitienda.credit.service.CreditService;
import com.mitienda.sales.domain.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/shops/{shopId}/customers/{customerId}")
public class CreditController {

	private final CreditService creditService;

	public CreditController(CreditService creditService) {
		this.creditService = creditService;
	}

	@GetMapping("/debt")
	public DebtResponse debt(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@PathVariable long customerId) {
		long userId = Long.parseLong(jwt.getSubject());
		return new DebtResponse(customerId, creditService.debt(userId, shopId, customerId));
	}

	@GetMapping("/movements")
	public List<MovementResponse> movements(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@PathVariable long customerId) {
		long userId = Long.parseLong(jwt.getSubject());
		return creditService.movements(userId, shopId, customerId).stream()
				.map(CreditController::toResponse)
				.toList();
	}

	@PostMapping("/payments")
	@ResponseStatus(HttpStatus.CREATED)
	public MovementResponse registerPayment(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@PathVariable long customerId, @Valid @RequestBody PaymentBody body) {
		long userId = Long.parseLong(jwt.getSubject());
		CreditMovement movement = creditService.registerPayment(userId, shopId, customerId, body.amount(),
				body.paymentMethod(), body.note());
		return toResponse(movement);
	}

	private static MovementResponse toResponse(CreditMovement movement) {
		String paymentMethod = (movement.getPaymentMethod() == null) ? null
				: movement.getPaymentMethod().name();
		return new MovementResponse(movement.getId(), movement.getMovementType().name(), movement.getAmount(),
				paymentMethod, movement.getSaleId(), movement.getNote(), movement.getCreatedAt());
	}

	public record DebtResponse(long customerId, BigDecimal balance) {
	}

	public record MovementResponse(long id, String movementType, BigDecimal amount, String paymentMethod,
			Long saleId, String note, Instant createdAt) {
	}

	public record PaymentBody(@NotNull @DecimalMin("0.01") BigDecimal amount, @NotNull PaymentMethod paymentMethod,
			String note) {
	}

}
