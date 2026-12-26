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
 * Superadmin operations for shops and their owner accounts.
 */
@Service
@Transactional
public class AdminShopService {

	private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

	private static final int MINIMUM_PASSWORD_LENGTH = 8;

	private final ShopRepository shopRepository;

	private final AppUserRepository appUserRepository;

	private final ShopMembershipRepository shopMembershipRepository;

	private final PasswordEncoder passwordEncoder;

	public AdminShopService(ShopRepository shopRepository, AppUserRepository appUserRepository,
			ShopMembershipRepository shopMembershipRepository, PasswordEncoder passwordEncoder) {
		this.shopRepository = shopRepository;
		this.appUserRepository = appUserRepository;
		this.shopMembershipRepository = shopMembershipRepository;
		this.passwordEncoder = passwordEncoder;
	}

	/**
	 * Lists all shops ordered by name, each with its OWNER accounts ordered by
	 * user id.
	 * @return one view per shop
	 */
	@Transactional(readOnly = true)
	public List<AdminShopView> listShops() {
		return shopRepository.findAllByOrderByNameAsc().stream()
				.map(shop -> new AdminShopView(shop.getId(), shop.getName(), shop.getAddress(), shop.getPhone(),
						shop.isUsesCashDrawer(), shop.isActive(), ownersFor(shop.getId())))
				.toList();
	}

	/**
	 * Creates a shop together with its OWNER account.
	 * @param request the shop and owner data
	 * @return the created shop with its owner
	 * @throws IllegalArgumentException if any field is invalid or the phone or
	 * email is already registered
	 */
	public AdminShopView createShop(CreateShopRequest request) {
		String name = normalizeShopName(request.name());
		ValidatedOwner owner = validateOwner(request.owner());
		Shop shop = shopRepository.save(new Shop(name, Boolean.TRUE.equals(request.usesCashDrawer())));
		AppUser user = createOwnerUser(owner);
		shopMembershipRepository.save(new ShopMembership(shop, user, Role.OWNER));

		return new AdminShopView(shop.getId(), shop.getName(), shop.getAddress(), shop.getPhone(),
				shop.isUsesCashDrawer(), shop.isActive(), List.of(toOwnerView(user)));
	}

	/**
	 * Updates the configuration of an existing shop.
	 * @param shopId the shop id
	 * @param request the new shop configuration
	 * @return the updated shop with its owners ordered by user id
	 * @throws NotFoundException if the shop does not exist
	 * @throws IllegalArgumentException if the name or phone is invalid
	 */
	public AdminShopView updateShop(long shopId, UpdateShopRequest request) {
		String name = normalizeShopName(request.name());
		String address = normalizeOptionalText(request.address());
		String phone = normalizeOptionalPhone(request.phone());
		Shop shop = shopRepository.findById(shopId)
				.orElseThrow(() -> new NotFoundException("Shop not found"));
		shop.update(name, address, phone, request.usesCashDrawer());
		shopRepository.save(shop);
		return new AdminShopView(shop.getId(), shop.getName(), shop.getAddress(), shop.getPhone(),
				shop.isUsesCashDrawer(), shop.isActive(), ownersFor(shop.getId()));
	}

	/**
	 * Adds another OWNER account to an existing shop.
	 * @param shopId the shop id
	 * @param owner the owner account data
	 * @return the created owner account
	 * @throws NotFoundException if the shop does not exist
	 * @throws IllegalArgumentException if any field is invalid or the phone or
	 * email is already registered
	 */
	public AdminShopView.OwnerView addOwner(long shopId, OwnerRequest owner) {
		Shop shop = shopRepository.findById(shopId)
				.orElseThrow(() -> new NotFoundException("Shop not found"));
		ValidatedOwner validatedOwner = validateOwner(owner);
		AppUser user = createOwnerUser(validatedOwner);
		shopMembershipRepository.save(new ShopMembership(shop, user, Role.OWNER));
		return toOwnerView(user);
	}

	/**
	 * Replaces the password of an OWNER account in a shop.
	 * @param shopId the shop id
	 * @param userId the owner user id
	 * @param rawPassword the new plain-text password
	 * @throws IllegalArgumentException if the password is too short
	 * @throws NotFoundException if the user is not an OWNER of the shop
	 */
	public void resetOwnerPassword(long shopId, long userId, String rawPassword) {
		String password = requirePassword(rawPassword);
		ShopMembership membership = shopMembershipRepository.findByShop_IdAndUser_Id(shopId, userId)
				.filter(found -> found.getRole() == Role.OWNER)
				.orElseThrow(() -> new NotFoundException("Owner not found"));
		AppUser user = membership.getUser();
		user.updatePassword(passwordEncoder.encode(password));
		appUserRepository.save(user);
	}

	private ValidatedOwner validateOwner(OwnerRequest owner) {
		if (owner == null) {
			throw new IllegalArgumentException("Owner is required");
		}
		String phone = PhoneNormalizer.normalize(owner.phone());
		String fullName = normalizeOwnerFullName(owner.fullName());
		String email = normalizeEmail(owner.email());
		String rawPassword = requirePassword(owner.password());
		if (appUserRepository.existsByPhone(phone)) {
			throw new IllegalArgumentException("A user with this phone already exists");
		}
		if (email != null && appUserRepository.existsByEmail(email)) {
			throw new IllegalArgumentException("A user with this email already exists");
		}
		return new ValidatedOwner(phone, fullName, email, rawPassword);
	}

	private AppUser createOwnerUser(ValidatedOwner owner) {
		return appUserRepository.save(new AppUser(owner.phone(), owner.email(), owner.fullName(),
				passwordEncoder.encode(owner.rawPassword())));
	}

	private List<AdminShopView.OwnerView> ownersFor(Long shopId) {
		return shopMembershipRepository.findByShop_IdAndRoleOrderByUser_IdAsc(shopId, Role.OWNER).stream()
				.map(ShopMembership::getUser)
				.map(AdminShopService::toOwnerView)
				.toList();
	}

	private static AdminShopView.OwnerView toOwnerView(AppUser user) {
		return new AdminShopView.OwnerView(user.getId(), user.getPhone(), user.getFullName(), user.getEmail());
	}

	private static String normalizeShopName(String raw) {
		String name = raw == null ? "" : raw.trim();
		if (name.isEmpty()) {
			throw new IllegalArgumentException("Shop name is required");
		}
		return name;
	}

	private static String normalizeOptionalText(String raw) {
		if (raw == null) {
			return null;
		}
		String text = raw.trim();
		return text.isEmpty() ? null : text;
	}

	private static String normalizeOptionalPhone(String raw) {
		String phone = normalizeOptionalText(raw);
		return phone == null ? null : PhoneNormalizer.normalize(phone);
	}

	private static String normalizeOwnerFullName(String raw) {
		String fullName = raw == null ? "" : raw.trim();
		if (fullName.isEmpty()) {
			throw new IllegalArgumentException("Owner full name is required");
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

	private record ValidatedOwner(String phone, String fullName, String email, String rawPassword) {
	}

	public record CreateShopRequest(String name, Boolean usesCashDrawer, OwnerRequest owner) {
	}

	public record UpdateShopRequest(String name, String address, String phone, Boolean usesCashDrawer) {
	}

	public record OwnerRequest(String phone, String fullName, String email, String password) {
	}

}
