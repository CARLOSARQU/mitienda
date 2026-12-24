package com.mitienda.shared.web;

/**
 * Signals a missing resource that must be rendered as an HTTP 404 problem detail.
 */
public class NotFoundException extends RuntimeException {

	public NotFoundException(String message) {
		super(message);
	}

}
