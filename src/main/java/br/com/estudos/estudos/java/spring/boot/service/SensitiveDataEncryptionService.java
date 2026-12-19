package br.com.estudos.estudos.java.spring.boot.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.regex.Pattern;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class SensitiveDataEncryptionService {

	private static final String CIPHER = "AES/GCM/NoPadding";
	private static final int KEY_LENGTH_BYTES = 32;
	private static final int NONCE_LENGTH_BYTES = 12;
	private static final int TAG_LENGTH_BITS = 128;
	private static final Pattern KEY_ID_PATTERN = Pattern.compile("[A-Za-z0-9._-]{1,64}");

	private final SecretKeySpec key;
	private final String keyId;
	private final SecureRandom secureRandom = new SecureRandom();

	public SensitiveDataEncryptionService(
			@Value("${app.encryption.key-base64:}") String keyBase64,
			@Value("${app.encryption.key-id:local-v1}") String keyId) {
		if (keyBase64 == null || keyBase64.isBlank()) {
			throw new IllegalStateException(
					"APP_ENCRYPTION_KEY_BASE64 must be provided through a secret");
		}
		if (keyId == null || !KEY_ID_PATTERN.matcher(keyId).matches()) {
			throw new IllegalStateException("APP_ENCRYPTION_KEY_ID has an invalid format");
		}

		byte[] keyBytes;
		try {
			keyBytes = Base64.getDecoder().decode(keyBase64);
		} catch (IllegalArgumentException exception) {
			throw new IllegalStateException("APP_ENCRYPTION_KEY_BASE64 must be valid Base64", exception);
		}
		if (keyBytes.length != KEY_LENGTH_BYTES) {
			throw new IllegalStateException("APP_ENCRYPTION_KEY_BASE64 must decode to exactly 32 bytes");
		}

		this.key = new SecretKeySpec(keyBytes, "AES");
		this.keyId = keyId;
	}

	public String encrypt(String field, String plaintext) {
		if (plaintext == null) {
			return null;
		}

		byte[] nonce = new byte[NONCE_LENGTH_BYTES];
		secureRandom.nextBytes(nonce);
		try {
			Cipher cipher = Cipher.getInstance(CIPHER);
			cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, nonce));
			cipher.updateAAD(additionalData(field));
			byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
			byte[] payload = new byte[nonce.length + encrypted.length];
			System.arraycopy(nonce, 0, payload, 0, nonce.length);
			System.arraycopy(encrypted, 0, payload, nonce.length, encrypted.length);
			return prefix() + Base64.getEncoder().encodeToString(payload);
		} catch (GeneralSecurityException exception) {
			throw new IllegalStateException("Sensitive data encryption failed", exception);
		}
	}

	public String decrypt(String field, String ciphertext) {
		if (ciphertext == null) {
			return null;
		}
		if (!ciphertext.startsWith(prefix())) {
			throw new IllegalArgumentException("Ciphertext does not match the configured encryption key");
		}

		byte[] payload;
		try {
			payload = Base64.getDecoder().decode(ciphertext.substring(prefix().length()));
		} catch (IllegalArgumentException exception) {
			throw new IllegalArgumentException("Ciphertext is not valid Base64", exception);
		}
		if (payload.length < NONCE_LENGTH_BYTES + TAG_LENGTH_BITS / Byte.SIZE) {
			throw new IllegalArgumentException("Ciphertext is too short");
		}

		byte[] nonce = new byte[NONCE_LENGTH_BYTES];
		byte[] encrypted = new byte[payload.length - nonce.length];
		System.arraycopy(payload, 0, nonce, 0, nonce.length);
		System.arraycopy(payload, nonce.length, encrypted, 0, encrypted.length);

		try {
			Cipher cipher = Cipher.getInstance(CIPHER);
			cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, nonce));
			cipher.updateAAD(additionalData(field));
			return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
		} catch (AEADBadTagException exception) {
			throw new IllegalArgumentException("Ciphertext authentication failed", exception);
		} catch (GeneralSecurityException exception) {
			throw new IllegalStateException("Sensitive data decryption failed", exception);
		}
	}

	private byte[] additionalData(String field) {
		if (field == null || field.isBlank()) {
			throw new IllegalArgumentException("Encrypted field name must not be blank");
		}
		return ("estudos-java-spring-boot|" + keyId + "|" + field).getBytes(StandardCharsets.UTF_8);
	}

	private String prefix() {
		return "enc:" + keyId + ":";
	}
}
