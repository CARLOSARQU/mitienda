package com.mitienda.shop.service;

import java.util.List;
import java.util.regex.Pattern;

import com.mitienda.auth.domain.AppUser;
import com.mitienda.auth.repo.AppUserRepository;
import com.mitienda.shared.PhoneNormalizer;
import com.mitienda.shared.web.NotFoundException;
import com.mitienda.shop.domain.Role;
import com.mitienda.shop.domain.Shop;
import com.mitienda.shop.domain.ShopMembership;
import com.mitienda.shop.repo.ShopMembershipRepository;
import com.mitienda.shop.repo.ShopRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Shop owner operations for seller accounts.
 */
@Service
@Transactional
public class SellerService {

	private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

	private static final int MINIMUM_PASSWORD_LENGTH = 8;

	private final ShopService shopService;

	private final ShopRepository shopRepository;

	private final AppUserRepository appUserRepository;

	private final ShopMembershipRepository shopMembershipRepository;

	private final PasswordEncoder passwordEncoder;

	public SellerService(ShopService shopService, ShopRepository shopRepository,
			AppUserRepository appUserRepository, ShopMembershipRepository shopMembershipRepository,
			PasswordEncoder passwordEncoder) {
		this.shopService = shopService;
		this.shopRepository = shopRepository;
		this.appUserRepository = appUserRepository;
		this.shopMembershipRepository = shopMembershipRepository;
		this.passwordEncoder = passwordEncoder;
	}

	/**
	 * Lists the SELLER accounts of a shop; only its owner may do it.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @return the seller accounts ordered by user id
	 */
	@Transactional(readOnly = true)
	public List<SellerView> listSellers(long userId, long shopId) {
		shopService.requireOwner(userId, shopId);
		return shopMembershipRepository.findByShop_IdAndRoleOrderByUser_IdAsc(shopId, Role.SELLER).stream()
				.map(ShopMembership::getUser)
				.map(SellerService::toView)
				.toList();
	}

	/**
	 * Creates a SELLER account in a shop; only its owner may do it.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param request the seller account data
	 * @return the created seller
	 * @throws IllegalArgumentException if any field is invalid or the phone or
	 * email is already registered
	 */
	public SellerView createSeller(long userId, long shopId, CreateSellerRequest request) {
		shopService.requireOwner(userId, shopId);
		Shop shop = shopRepository.findById(shopId)
				.orElseThrow(() -> new NotFoundException("Shop not found"));
		if (request == null) {
			throw new IllegalArgumentException("Seller is required");
		}
		String phone = PhoneNormalizer.normalize(request.phone());
		String fullName = normalizeSellerFullName(request.fullName());
		String email = normalizeEmail(request.email());
		String rawPassword = requirePassword(request.password());
		if (appUserRepository.existsByPhone(phone)) {
			throw new IllegalArgumentException("A user with this phone already exists");
		}
		if (email != null && appUserRepository.existsByEmail(email)) {
			throw new IllegalArgumentException("A user with this email already exists");
		}
		AppUser user = appUserRepository
				.save(new AppUser(phone, email, fullName, passwordEncoder.encode(rawPassword)));
		shopMembershipRepository.save(new ShopMembership(shop, user, Role.SELLER));
		return toView(user);
	}

	/**
	 * Replaces the password of a SELLER account in a shop; only its owner may do
	 * it.
	 * @param userId the current user id
	 * @param shopId the requested shop id
	 * @param sellerId the seller user id
	 * @param rawPassword the new plain-text password
	 * @throws IllegalArgumentException if the password is too short
	 * @throws NotFoundException if the user is not a SELLER of the shop
	 */
	public void resetSellerPassword(long userId, long shopId, long sellerId, String rawPassword) {
		shopService.requireOwner(userId, shopId);
		String password = requirePassword(rawPassword);
		ShopMembership membership = shopMembershipRepository.findByShop_IdAndUser_Id(shopId, sellerId)
				.filter(found -> found.getRole() == Role.SELLER)
				.orElseThrow(() -> new NotFoundException("Seller not found"));
		AppUser user = membership.getUser();
		user.updatePassword(passwordEncoder.encode(password));
		appUserRepository.save(user);
	}

	private static SellerView toView(AppUser user) {
		return new SellerView(user.getId(), user.getPhone(), user.getFullName(), user.getEmail(), user.isActive());
	}

	private static String normalizeSellerFullName(String raw) {
		String fullName = raw == null ? "" : raw.trim();
		if (fullName.isEmpty()) {
			throw new IllegalArgumentException("Seller full name is required");
		}
		return fullName;
	}

	private static String normalizeEmail(String raw) {
		if (raw == null) {
			return null;
		}
		String email = raw.trim();
		if (email.isEmpty()) {
			return null;
		}
		if (!EMAIL_PATTERN.matcher(email).matches()) {
			throw new IllegalArgumentException("Invalid email address");
		}
		return email;
	}

	private static String requirePassword(String raw) {
		if (raw == null || raw.length() < MINIMUM_PASSWORD_LENGTH) {
			throw new IllegalArgumentException("Password must be at least 8 characters");
		}
		return raw;
	}

	public record CreateSellerRequest(String phone, String fullName, String email, String password) {
	}

}
