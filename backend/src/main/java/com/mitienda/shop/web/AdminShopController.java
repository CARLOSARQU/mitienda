package com.mitienda.shop.web;

import java.util.List;

import com.mitienda.shop.service.AdminShopService;
import com.mitienda.shop.service.AdminShopService.CreateShopRequest;
import com.mitienda.shop.service.AdminShopService.CreateShopRequest.OwnerRequest;
import com.mitienda.shop.service.AdminShopView;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/shops")
public class AdminShopController {

	private final AdminShopService adminShopService;

	public AdminShopController(AdminShopService adminShopService) {
		this.adminShopService = adminShopService;
	}

	@GetMapping
	public List<AdminShopResponse> list() {
		return adminShopService.listShops().stream().map(AdminShopController::toResponse).toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public AdminShopResponse create(@RequestBody CreateShopBody body) {
		return toResponse(adminShopService.createShop(toRequest(body)));
	}

	private static CreateShopRequest toRequest(CreateShopBody body) {
		OwnerBody owner = body.owner();
		OwnerRequest ownerRequest = owner == null ? null
				: new OwnerRequest(owner.phone(), owner.fullName(), owner.email(), owner.password());
		return new CreateShopRequest(body.name(), body.usesCashDrawer(), ownerRequest);
	}

	private static AdminShopResponse toResponse(AdminShopView shop) {
		List<AdminShopOwnerResponse> owners = shop.owners().stream()
				.map(owner -> new AdminShopOwnerResponse(owner.id(), owner.phone(), owner.fullName(), owner.email()))
				.toList();
		return new AdminShopResponse(shop.id(), shop.name(), shop.usesCashDrawer(), shop.active(), owners);
	}

	public record CreateShopBody(String name, Boolean usesCashDrawer, OwnerBody owner) {
	}

	public record OwnerBody(String phone, String fullName, String email, String password) {
	}

	public record AdminShopResponse(long id, String name, boolean usesCashDrawer, boolean active,
			List<AdminShopOwnerResponse> owners) {
	}

	public record AdminShopOwnerResponse(long id, String phone, String fullName, String email) {
	}

}
