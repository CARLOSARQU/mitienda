package com.mitienda.catalog.web;

import java.math.BigDecimal;
import java.time.Instant;

import com.mitienda.catalog.domain.MovementType;
import com.mitienda.catalog.domain.StockMovement;
import com.mitienda.catalog.service.StockService;
import jakarta.validation.Valid;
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
@RequestMapping("/api/v1/shops/{shopId}/products/{productId}")
public class StockController {

	private final StockService stockService;

	public StockController(StockService stockService) {
		this.stockService = stockService;
	}

	@PostMapping("/stock-movements")
	@ResponseStatus(HttpStatus.CREATED)
	public MovementResponse registerMovement(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@PathVariable long productId, @Valid @RequestBody MovementBody body) {
		long userId = Long.parseLong(jwt.getSubject());
		StockMovement movement = stockService.registerMovement(userId, shopId, productId, body.movementType(),
				body.quantity(), body.note());
		return new MovementResponse(movement.getId(), movement.getMovementType().name(), movement.getQuantity(),
				movement.getNote(), movement.getCreatedAt());
	}

	@GetMapping("/stock")
	public BalanceResponse stock(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@PathVariable long productId) {
		long userId = Long.parseLong(jwt.getSubject());
		return new BalanceResponse(productId, stockService.balance(userId, shopId, productId));
	}

	public record MovementResponse(long id, String movementType, BigDecimal quantity, String note,
			Instant createdAt) {
	}

	public record MovementBody(@NotNull MovementType movementType, @NotNull BigDecimal quantity, String note) {
	}

	public record BalanceResponse(long productId, BigDecimal balance) {
	}

}
