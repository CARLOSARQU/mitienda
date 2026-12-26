package com.mitienda.shop.service;

import java.util.List;

/**
 * Read model of a shop and its OWNER accounts for the admin API.
 */
public record AdminShopView(long id, String name, String address, String phone, boolean usesCashDrawer,
		boolean active, List<OwnerView> owners) {

	/**
	 * Read model of a shop owner account.
	 */
	public record OwnerView(long id, String phone, String fullName, String email) {
	}

}
