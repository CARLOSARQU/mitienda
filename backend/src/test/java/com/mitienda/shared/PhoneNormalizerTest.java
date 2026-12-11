package com.mitienda.shared;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PhoneNormalizerTest {

	@ParameterizedTest
	@ValueSource(strings = {
			"+51987654321",
			"+51 987654321",
			"+51-987-654-321",
			"51987654321",
			"51 987654321",
			"987654321",
			"987 654 321",
			"987-654-321"
	})
	void acceptedVariantsNormalizeToE164(String raw) {
		assertEquals("+51987654321", PhoneNormalizer.normalize(raw));
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"",
			"   ",
			"98765432",
			"9876543210",
			"abcdefghi",
			"123456789",
			"+123456789",
			"5198765432"
	})
	void invalidInputsThrowIllegalArgumentException(String raw) {
		assertThrows(IllegalArgumentException.class, () -> PhoneNormalizer.normalize(raw));
	}

	@Test
	void nullInputThrowsIllegalArgumentException() {
		assertThrows(IllegalArgumentException.class, () -> PhoneNormalizer.normalize(null));
	}

}
