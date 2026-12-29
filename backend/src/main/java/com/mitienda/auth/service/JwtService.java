package com.mitienda.auth.service;

import java.time.Duration;
import java.time.Instant;

import com.mitienda.auth.domain.AppUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/**
 * Issues signed access tokens for authenticated users.
 */
@Service
public class 1JwtService {

	private final JwtEncoder jwtEncoder;

	private final String issuer;

	private final Duration accessTokenTtl;

	public JwtService(JwtEncoder jwtEncoder, @Value("${app.jwt.issuer}") String issuer,
			@Value("${app.jwt.access-token-ttl:PT1H}") Duration accessTokenTtl) {
		this.jwtEncoder = jwtEncoder;
		this.issuer = issuer;
		this.accessTokenTtl = accessTokenTtl;
	}

	/**
	 * Issues an HS256 access token for the given user.
	 * @param user the authenticated user
	 * @return the signed token and its lifetime in seconds
	 */
	public IssuedToken issue(AppUser user) {
		Instant issuedAt = Instant.now();
		Instant expiresAt = issuedAt.plus(accessTokenTtl);
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(issuer)
				.subject(String.valueOf(user.getId()))
				.issuedAt(issuedAt)
				.expiresAt(expiresAt)
				.claim("phone", user.getPhone())
				.claim("superadmin", user.isSuperadmin())
				.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
		return new IssuedToken(token, accessTokenTtl.toSeconds());
	}

	public record IssuedToken(String token, long expiresIn) {
	}

}
