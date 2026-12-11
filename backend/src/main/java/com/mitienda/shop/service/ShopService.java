package com.mitienda.shop.service;

import java.util.List;

import com.mitienda.shop.domain.Role;
import com.mitienda.shop.domain.Shop;
import com.mitienda.shop.domain.ShopMembership;
import com.mitienda.shop.repo.ShopMembershipRepository;
import com.mitienda.shop.repo.ShopRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Shop queries scoped to the memberships of the current user.
 */
@Service
@Transactional(readOnly = true)
public class ShopService {

	private final ShopRepository shopRepository;

	private final ShopMembershipRepository shopMembershipRepository;

	public ShopService(ShopRepository shopRepository, ShopMembershipRepository shopMembershipRepository) {
		this.shopRepository = shopRepository;
		this.shopMembershipRepository = shopMembershipRepository;
	}

	/**
	 * Lists the shops the user belongs to.
	 * @param userId the current user id
	 * @return one view per membership, including the role held in that shop
	 */
	public List<MembershipView> myShops(long userId) {
		return shopMembershipRepository.findByUser_Id(userId).stream()
				.map(membership -> new MembershipView(membership.getShop().getId(),
						membership.getShop().getName(), membership.getRole().name()))
				.toList();
	}

	/**
	 * Loads a shop only when the user is a member of it.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @return the shop
	 * @throws AccessDeniedException if the user is not a member of the shop
	 * @throws ResponseStatusException with 404 if the shop no longer exists
	 */
	public Shop shopForMember(long userId, long shopId) {
		membershipForMember(userId, shopId);
		return shopRepository.findById(shopId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop not found"));
	}

	/**
	 * Loads the membership linking the user to the shop.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @return the membership held by the user in the shop
	 * @throws AccessDeniedException if the user is not a member of the shop
	 */
	public ShopMembership membershipForMember(long userId, long shopId) {
		return shopMembershipRepository.findByShop_IdAndUser_Id(shopId, userId)
				.orElseThrow(() -> new AccessDeniedException("Not a member of this shop"));
	}

	/**
	 * Loads the membership and requires the OWNER role.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @return the membership held by the owner in the shop
	 * @throws AccessDeniedException if the user is not a member of the shop or is
	 * not its owner
	 */
	public ShopMembership requireOwner(long userId, long shopId) {
		ShopMembership membership = membershipForMember(userId, shopId);
		if (membership.getRole() != Role.OWNER) {
			throw new AccessDeniedException("Owner role required");
		}
		return membership;
	}

}
