package com.mitienda.catalog.service;

/**
 * Normalizes and validates EAN/UPC barcodes, preserving leading zeros.
 */
final class BarcodeNormalizer {

	private static final String ACCEPTED_FORMAT = "^[0-9]{8,14}$";

	private static final String INVALID_MESSAGE = "Invalid barcode: must be 8 to 14 digits";

	private BarcodeNormalizer() {
	}

	/**
	 * Trims an optional barcode and maps null or blank values to {@code null}.
	 * @param raw the barcode provided by the client
	 * @return the normalized barcode, or {@code null} when absent
	 * @throws IllegalArgumentException if the value is not 8 to 14 digits
	 */
	static String normalizeOptional(String raw) {
		if (raw == null) {
			return null;
		}
		String trimmed = raw.trim();
		if (trimmed.isEmpty()) {
			return null;
		}
		if (!trimmed.matches(ACCEPTED_FORMAT)) {
			throw new IllegalArgumentException(INVALID_MESSAGE);
		}
		return trimmed;
	}

	/**
	 * Normalizes a required barcode, rejecting absent values.
	 * @param raw the barcode provided by the client
	 * @return the normalized barcode
	 * @throws IllegalArgumentException if the value is absent or not 8 to 14
	 * digits
	 */
	static String normalizeRequired(String raw) {
		String normalized = normalizeOptional(raw);
		if (normalized == null) {
			throw new IllegalArgumentException(INVALID_MESSAGE);
		}
		return normalized;
	}

}
