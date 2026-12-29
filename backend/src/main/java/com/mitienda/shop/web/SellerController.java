package com.mitienda.shop.web;

import java.util.List;

import com.mitienda.shop.service.SellerService;
import com.mitienda.shop.service.SellerService.CreateSellerRequest;
import com.mitienda.shop.service.SellerView;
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
@RequestMapping("/api/v1/shops/{shopId}/sellers")
public class SellerController {

	private final SellerService sellerService;

	public SellerController(SellerService sellerService) {
		this.sellerService = sellerService;
	}

	@GetMapping
	public List<SellerResponse> list(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId) {
		long userId = Long.parseLong(jwt.getSubject());
		return sellerService.listSellers(userId, shopId).stream().map(SellerController::toResponse).toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public SellerResponse create(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@RequestBody SellerBody body) {
		long userId = Long.parseLong(jwt.getSubject());
		CreateSellerRequest request = body == null ? null
				: new CreateSellerRequest(body.phone(), body.fullName(), body.email(), body.password());
		return toResponse(sellerService.createSeller(userId, shopId, request));
	}

	@PostMapping("/{userId}/reset-password")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void resetPassword(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@PathVariable long userId, @RequestBody ResetPasswordBody body) {
		long callerId = Long.parseLong(jwt.getSubject());
		sellerService.resetSellerPassword(callerId, shopId, userId, body == null ? null : body.password());
	}

	private static SellerResponse toResponse(SellerView seller) {
		return new SellerResponse(seller.id(), seller.phone(), seller.fullName(), seller.email(), seller.active());
	}

	public record SellerBody(String phone, String fullName, String email, String password) {
	}

	public record ResetPasswordBody(String password) {
	}

	public record SellerResponse(long id, String phone, String fullName, String email, boolean active) {
	}

}
