package com.mitienda.bottles.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.mitienda.bottles.domain.BottleMovement;
import com.mitienda.bottles.domain.BottleMovementType;
import com.mitienda.bottles.service.BottleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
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
public class BottleController {

	private final BottleService bottleService;

	public BottleController(BottleService bottleService) {
		this.bottleService = bottleService;
	}

	@GetMapping("/bottles")
	public BalanceResponse balances(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@PathVariable long customerId) {
		long userId = Long.parseLong(jwt.getSubject());
		BottleService.BottleBalance balance = bottleService.balances(userId, shopId, customerId);
		return new BalanceResponse(balance.customerId(), balance.bottlesHeld(), balance.depositHeld());
	}

	@GetMapping("/bottle-movements")
	public List<MovementResponse> movements(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@PathVariable long customerId) {
		long userId = Long.parseLong(jwt.getSubject());
		return bottleService.movements(userId, shopId, customerId).stream()
				.map(BottleController::toResponse)
				.toList();
	}

	@PostMapping("/bottle-movements")
	@ResponseStatus(HttpStatus.CREATED)
	public MovementResponse registerMovement(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@PathVariable long customerId, @Valid @RequestBody MovementBody body) {
		long userId = Long.parseLong(jwt.getSubject());
		BottleMovement movement = bottleService.registerMovement(userId, shopId, customerId, body.movementType(),
				body.bottleQty(), body.depositAmount(), body.note());
		return toResponse(movement);
	}

	private static MovementResponse toResponse(BottleMovement movement) {
		return new MovementResponse(movement.getId(), movement.getMovementType().name(), movement.getBottleQty(),
				movement.getDepositAmount(), movement.getNote(), movement.getCreatedAt());
	}

	public record BalanceResponse(long customerId, long bottlesHeld, BigDecimal depositHeld) {
	}

	public record MovementResponse(long id, String movementType, int bottleQty, BigDecimal depositAmount, String note,
			Instant createdAt) {
	}

	public record MovementBody(@NotNull BottleMovementType movementType, @NotNull @Min(1) Integer bottleQty,
			@DecimalMin("0.00") BigDecimal depositAmount, String note) {
	}

}
