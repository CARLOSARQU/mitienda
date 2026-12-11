package com.mitienda.auth.web;

import com.mitienda.auth.domain.AppUser;
import com.mitienda.auth.service.AuthService;
import com.mitienda.auth.service.JwtService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

	private final AuthService authService;

	private final JwtService jwtService;

	public AuthController(AuthService authService, JwtService jwtService) {
		this.authService = authService;
		this.jwtService = jwtService;
	}

	@PostMapping("/login")
	public LoginResponse login(@Valid @RequestBody LoginRequest request) {
		AppUser user = authService.login(request.phone(), request.password());
		JwtService.IssuedToken issuedToken = jwtService.issue(user);
		return new LoginResponse(issuedToken.token(), "Bearer", issuedToken.expiresIn());
	}

	public record LoginRequest(@NotBlank String phone, @NotBlank String password) {
	}

	public record LoginResponse(String accessToken, String tokenType, long expiresIn) {
	}

}
