package com.mitienda.shop.service;

/**
 * Read model of a shop seller account.
 */
public record SellerView(long id, String phone, String fullName, String email, boolean active) {

}
