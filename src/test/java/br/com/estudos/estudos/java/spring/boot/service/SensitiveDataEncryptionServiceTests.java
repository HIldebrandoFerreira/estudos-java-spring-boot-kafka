package br.com.estudos.estudos.java.spring.boot.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SensitiveDataEncryptionServiceTests {

	private static final String KEY_BASE64 = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

	@Test
	void encryptsAndDecryptsWithRandomizedAuthenticatedCiphertext() {
		SensitiveDataEncryptionService encryptionService =
				new SensitiveDataEncryptionService(KEY_BASE64, "test-v1");

		String first = encryptionService.encrypt("document", "12345678900");
		String second = encryptionService.encrypt("document", "12345678900");

		assertTrue(first.startsWith("enc:test-v1:"));
		assertNotEquals("12345678900", first);
		assertNotEquals(first, second);
		assertEquals("12345678900", encryptionService.decrypt("document", first));
	}

	@Test
	void rejectsCiphertextForAnotherField() {
		SensitiveDataEncryptionService encryptionService =
				new SensitiveDataEncryptionService(KEY_BASE64, "test-v1");
		String ciphertext = encryptionService.encrypt("document", "12345678900");

		assertThrows(
				IllegalArgumentException.class,
				() -> encryptionService.decrypt("nome", ciphertext));
	}

	@Test
	void rejectsInvalidKeyLength() {
		assertThrows(
				IllegalStateException.class,
				() -> new SensitiveDataEncryptionService("YWJj", "test-v1"));
	}
}
