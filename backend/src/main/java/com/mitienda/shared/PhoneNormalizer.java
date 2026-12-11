package com.mitienda.shared;

/**
 * Normalizes Peruvian mobile phone numbers to E.164 format.
 */
public final class PhoneNormalizer {

	private static final String COUNTRY_CODE = "+51";

	private static final int LOCAL_DIGITS = 9;

	private static final String ACCEPTED_FORMAT = "^(?:\\+?51)?9\\d{8}$";

	private PhoneNormalizer() {
	}

	/**
	 * Normalizes a Peruvian mobile number to {@code +519XXXXXXXX}.
	 * @param raw a number in {@code +51 9XXXXXXXX}, {@code 519XXXXXXXX} or
	 * {@code 9XXXXXXXX} form, with optional spaces or dashes
	 * @return the number in E.164 format
	 * @throws IllegalArgumentException if the input is null or not a valid
	 * Peruvian mobile number
	 */
	public static String normalize(String raw) {
		if (raw == null) {
			throw new IllegalArgumentException("Phone number is required");
		}
		String compact = raw.replaceAll("[\\s-]", "");
		if (!compact.matches(ACCEPTED_FORMAT)) {
			throw new IllegalArgumentException("Invalid Peruvian mobile phone number");
		}
		String localNumber = compact.substring(compact.length() - LOCAL_DIGITS);
		return COUNTRY_CODE + localNumber;
	}

}
