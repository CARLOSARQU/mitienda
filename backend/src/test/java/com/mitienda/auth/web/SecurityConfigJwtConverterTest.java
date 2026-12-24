package com.mitienda.auth.web;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityConfigJwtConverterTest {

	private final JwtAuthenticationConverter converter = new SecurityConfig().jwtAuthenticationConverter();

	@Test
	void superadminTrueGrantsRole() {
		assertTrue(authorities(jwtWithSuperadminClaim(true)).contains("ROLE_SUPERADMIN"));
	}

	@Test
	void superadminFalseOrMissingDoesNotGrantRole() {
		assertFalse(authorities(jwtWithSuperadminClaim(false)).contains("ROLE_SUPERADMIN"));
		assertFalse(authorities(jwtWithoutSuperadminClaim()).contains("ROLE_SUPERADMIN"));
	}

	@Test
	void nonBooleanSuperadminClaimDoesNotGrantRole() {
		assertFalse(authorities(jwtWithSuperadminClaim("true")).contains("ROLE_SUPERADMIN"));
		assertFalse(authorities(jwtWithSuperadminClaim(1)).contains("ROLE_SUPERADMIN"));
	}

	@Test
	void defaultScopeAuthoritiesArePreserved() {
		Jwt jwt = Jwt.withTokenValue("token").header("alg", "HS256").subject("42")
				.claim("scope", "read write").claim("superadmin", true).build();
		Set<String> authorities = authorities(jwt);
		assertTrue(authorities.contains("SCOPE_read"));
		assertTrue(authorities.contains("SCOPE_write"));
		assertTrue(authorities.contains("ROLE_SUPERADMIN"));
	}

	private Set<String> authorities(Jwt jwt) {
		AbstractAuthenticationToken authentication = converter.convert(jwt);
		return authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority)
				.collect(Collectors.toSet());
	}

	private Jwt jwtWithSuperadminClaim(Object value) {
		return Jwt.withTokenValue("token").header("alg", "HS256").subject("42").claim("superadmin", value).build();
	}

	private Jwt jwtWithoutSuperadminClaim() {
		return Jwt.withTokenValue("token").header("alg", "HS256").subject("42").build();
	}

}
