package com.mitienda.auth.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
public class MeController {

	@GetMapping
	public MeResponse me(@AuthenticationPrincipal Jwt jwt) {
		return new MeResponse(Long.valueOf(jwt.getSubject()), jwt.getClaimAsString("phone"),
				Boolean.TRUE.equals(jwt.getClaim("superadmin")));
	}

	public record MeResponse(Long id, String phone, boolean superadmin) {
	}

}
