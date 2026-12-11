package com.mitienda.auth.service;

import com.mitienda.auth.domain.AppUser;
import com.mitienda.auth.repo.AppUserRepository;
import com.mitienda.shared.PhoneNormalizer;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Authenticates users by phone number and password.
 */
@Service
@Transactional(readOnly = true)
public class AuthService {

	private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid phone or password";

	private static final String DUMMY_PASSWORD_HASH = new BCryptPasswordEncoder().encode("dummy-timing-password");

	private final AppUserRepository appUserRepository;

	private final PasswordEncoder passwordEncoder;

	public AuthService(AppUserRepository appUserRepository, PasswordEncoder passwordEncoder) {
		this.appUserRepository = appUserRepository;
		this.passwordEncoder = passwordEncoder;
	}

	/**
	 * Authenticates a user. Every failure is reported with the same message to
	 * avoid leaking which part of the credentials was wrong. A password match is
	 * always performed, even for unknown or inactive users, so response timing
	 * does not reveal whether a phone number is registered.
	 * @param rawPhone the phone number as typed by the user
	 * @param rawPassword the plain-text password
	 * @return the authenticated, active user
	 * @throws BadCredentialsException if the phone is unknown, the user is
	 * inactive or the password does not match
	 * @throws IllegalArgumentException if the phone number is malformed
	 */
	public AppUser login(String rawPhone, String rawPassword) {
		String phone = PhoneNormalizer.normalize(rawPhone);
		AppUser user = appUserRepository.findByPhone(phone).orElse(null);
		boolean passwordMatches = passwordEncoder.matches(rawPassword == null ? "" : rawPassword,
				user != null ? user.getPasswordHash() : DUMMY_PASSWORD_HASH);
		if (user == null || !passwordMatches || !user.isActive()) {
			throw new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
		}
		return user;
	}

}
