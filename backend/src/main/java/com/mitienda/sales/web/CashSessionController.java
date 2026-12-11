package com.mitienda.sales.web;

import java.math.BigDecimal;
import java.time.Instant;

import com.mitienda.sales.domain.CashSession;
import com.mitienda.sales.service.CashSessionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/api/v1/shops/{shopId}/cash-sessions")
public class CashSessionController {

	private final CashSessionService cashSessionService;

	public CashSessionController(CashSessionService cashSessionService) {
		this.cashSessionService = cashSessionService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public SessionResponse openSession(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@Valid @RequestBody OpenBody body) {
		long userId = Long.parseLong(jwt.getSubject());
		return toResponse(cashSessionService.open(userId, shopId, body.openingAmount()));
	}

	@GetMapping("/current")
	public ResponseEntity<SessionResponse> currentSession(@AuthenticationPrincipal Jwt jwt,
			@PathVariable long shopId) {
		long userId = Long.parseLong(jwt.getSubject());
		return cashSessionService.current(userId, shopId)
				.map(session -> ResponseEntity.ok(toResponse(session)))
				.orElseGet(() -> ResponseEntity.noContent().build());
	}

	@PostMapping("/{sessionId}/close")
	public SessionResponse closeSession(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@PathVariable long sessionId, @Valid @RequestBody CloseBody body) {
		long userId = Long.parseLong(jwt.getSubject());
		return toResponse(cashSessionService.close(userId, shopId, sessionId, body.countedAmount()));
	}

	private static SessionResponse toResponse(CashSession session) {
		return new SessionResponse(session.getId(), session.getOpeningAmount(), session.getOpenedAt(),
				session.getExpectedAmount(), session.getCountedAmount(), session.getDifference(),
				session.getClosedAt());
	}

	public record SessionResponse(long id, BigDecimal openingAmount, Instant openedAt, BigDecimal expectedAmount,
			BigDecimal countedAmount, BigDecimal difference, Instant closedAt) {
	}

	public record OpenBody(@NotNull @DecimalMin("0.00") BigDecimal openingAmount) {
	}

	public record CloseBody(@NotNull @DecimalMin("0.00") BigDecimal countedAmount) {
	}

}
