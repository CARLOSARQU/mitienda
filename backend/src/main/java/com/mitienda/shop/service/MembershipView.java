package com.mitienda.shop.service;

/**
 * Read model of a shop membership for the current user.
 */
public record MembershipView(long shopId, String shopName, String role) {
}
