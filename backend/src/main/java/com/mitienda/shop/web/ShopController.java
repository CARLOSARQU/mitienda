package com.mitienda.shop.web;

import java.util.List;

import com.mitienda.shop.domain.Shop;
import com.mitienda.shop.service.MembershipView;
import com.mitienda.shop.service.ShopService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ShopController {

	private final ShopService shopService;

	public ShopController(ShopService shopService) {
		this.shopService = shopService;
	}

	@GetMapping("/me/shops")
	public List<MembershipResponse> myShops(@AuthenticationPrincipal Jwt jwt) {
		long userId = Long.parseLong(jwt.getSubject());
		List<MembershipView> memberships = shopService.myShops(userId);
		return memberships.stream()
				.map(membership -> new MembershipResponse(membership.shopId(), membership.shopName(),
						membership.role()))
				.toList();
	}

	@GetMapping("/shops/{shopId}")
	public ShopResponse shop(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId) {
		long userId = Long.parseLong(jwt.getSubject());
		Shop shop = shopService.shopForMember(userId, shopId);
		return new ShopResponse(shop.getId(), shop.getName(), shop.getAddress(), shop.getPhone(), shop.isActive(),
				shop.isUsesCashDrawer());
	}

	public record MembershipResponse(long shopId, String shopName, String role) {
	}

	public record ShopResponse(long id, String name, String address, String phone, boolean active,
			boolean usesCashDrawer) {
	}

}
