package com.mitienda.shop.web;

import java.util.List;

import com.mitienda.shop.service.AdminShopService;
import com.mitienda.shop.service.AdminShopService.CreateShopRequest;
import com.mitienda.shop.service.AdminShopService.OwnerRequest;
import com.mitienda.shop.service.AdminShopService.UpdateShopRequest;
import com.mitienda.shop.service.AdminShopView;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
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

	@PutMapping("/{shopId}")
	public AdminShopResponse update(@PathVariable long shopId, @RequestBody UpdateShopBody body) {
		return toResponse(adminShopService.updateShop(shopId,
				new UpdateShopRequest(body.name(), body.address(), body.phone(), body.usesCashDrawer())));
	}

	@PostMapping("/{shopId}/owners")
	@ResponseStatus(HttpStatus.CREATED)
	public AdminShopOwnerResponse addOwner(@PathVariable long shopId, @RequestBody OwnerBody body) {
		return toOwnerResponse(adminShopService.addOwner(shopId, toOwnerRequest(body)));
	}

	@PostMapping("/{shopId}/owners/{userId}/reset-password")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void resetOwnerPassword(@PathVariable long shopId, @PathVariable long userId,
			@RequestBody ResetPasswordBody body) {
		adminShopService.resetOwnerPassword(shopId, userId, body.password());
	}

	private static CreateShopRequest toRequest(CreateShopBody body) {
		return new CreateShopRequest(body.name(), body.usesCashDrawer(), toOwnerRequest(body.owner()));
	}

	private static OwnerRequest toOwnerRequest(OwnerBody owner) {
		return owner == null ? null
				: new OwnerRequest(owner.phone(), owner.fullName(), owner.email(), owner.password());
	}

	private static AdminShopResponse toResponse(AdminShopView shop) {
		List<AdminShopOwnerResponse> owners = shop.owners().stream().map(AdminShopController::toOwnerResponse)
				.toList();
		return new AdminShopResponse(shop.id(), shop.name(), shop.address(), shop.phone(), shop.usesCashDrawer(),
				shop.active(), owners);
	}

	private static AdminShopOwnerResponse toOwnerResponse(AdminShopView.OwnerView owner) {
		return new AdminShopOwnerResponse(owner.id(), owner.phone(), owner.fullName(), owner.email());
	}

	public record CreateShopBody(String name, Boolean usesCashDrawer, OwnerBody owner) {
	}

	public record UpdateShopBody(String name, String address, String phone, Boolean usesCashDrawer) {
	}

	public record OwnerBody(String phone, String fullName, String email, String password) {
	}

	public record ResetPasswordBody(String password) {
	}

	public record AdminShopResponse(long id, String name, String address, String phone, boolean usesCashDrawer,
			boolean active, List<AdminShopOwnerResponse> owners) {
	}

	public record AdminShopOwnerResponse(long id, String phone, String fullName, String email) {
	}

}
