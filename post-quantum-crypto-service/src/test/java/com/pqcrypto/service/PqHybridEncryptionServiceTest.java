package com.pqcrypto.service;

import com.pqcrypto.model.EncryptedPayload;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

import javax.crypto.Cipher;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.KeyPair;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.PublicKey;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockStatic;

class PqHybridEncryptionServiceTest {

    private final Provider provider = new BouncyCastleProvider();
    private final PqHybridEncryptionService service = new PqHybridEncryptionService(provider);

    private static EncryptedPayload withCiphertext(EncryptedPayload payload, String ciphertext) {
        return new EncryptedPayload(payload.version(), payload.algorithm(), payload.kemCiphertext(), payload.salt(), payload.iv(), ciphertext, payload.aad());
    }

    private static String flipBit(String base64, int index) {
        byte[] bytes = Base64.getDecoder().decode(base64);
        bytes[index] ^= 0x01;
        return Base64.getEncoder().encodeToString(bytes);
    }

    private EncryptedPayload encryptSample(PublicKey publicKey) {
        return service.encrypt(publicKey, "integrity matters".getBytes(StandardCharsets.UTF_8), "context-A");
    }

    @Test
    void generateKeyPair_ShouldDefaultToMlKem768_WhenAlgorithmIsNull() {
        // Arrange
        // Act
        KeyPair keyPair = service.generateKeyPair(null);

        // Assertions
        assertEquals("ML-KEM-768", service.algorithmOf(keyPair.getPublic()));
    }

    @Test
    void encrypt_ShouldPopulatePayloadFields_WhenAadIsNull() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");

        // Act
        EncryptedPayload payload = service.encrypt(keyPair.getPublic(), "Attack at dawn".getBytes(StandardCharsets.UTF_8), null);

        // Assertions
        assertEquals(PqHybridEncryptionService.PAYLOAD_VERSION, payload.version());
        assertEquals("ML-KEM-768/AES-256-GCM/HKDF-SHA256", payload.algorithm());
        assertEquals("", payload.aad());
        assertEquals(1088, Base64.getDecoder().decode(payload.kemCiphertext()).length, "ML-KEM-768 encapsulation is 1088 bytes");
        assertEquals(32, Base64.getDecoder().decode(payload.salt()).length);
        assertEquals(12, Base64.getDecoder().decode(payload.iv()).length);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ML-KEM-512", "ML-KEM-768", "ML-KEM-1024"})
    void decrypt_ShouldReturnPlaintext_WhenAnyParameterSetIsUsed(String algorithm) {
        // Arrange
        KeyPair keyPair = service.generateKeyPair(algorithm);
        byte[] plaintext = ("secret for " + algorithm).getBytes(StandardCharsets.UTF_8);
        EncryptedPayload payload = service.encrypt(keyPair.getPublic(), plaintext, "tenant-42");

        // Act
        byte[] decrypted = service.decrypt(keyPair.getPrivate(), payload);

        // Assertions
        assertEquals(algorithm, service.algorithmOf(keyPair.getPublic()));
        assertEquals(algorithm + "/AES-256-GCM/HKDF-SHA256", payload.algorithm());
        assertEquals("tenant-42", payload.aad());
        assertArrayEquals(plaintext, decrypted);
    }

    @Test
    void encrypt_ShouldProduceDifferentPayloads_WhenSamePlaintextIsEncryptedTwice() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        byte[] plaintext = "same message".getBytes(StandardCharsets.UTF_8);

        // Act
        EncryptedPayload first = service.encrypt(keyPair.getPublic(), plaintext, null);
        EncryptedPayload second = service.encrypt(keyPair.getPublic(), plaintext, null);

        // Assertions
        assertNotEquals(first.kemCiphertext(), second.kemCiphertext());
        assertNotEquals(first.salt(), second.salt());
        assertNotEquals(first.iv(), second.iv());
        assertNotEquals(first.ciphertext(), second.ciphertext());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 256, 100_000})
    void decrypt_ShouldReturnBinaryPlaintext_WhenSizeVaries(int size) {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        byte[] plaintext = new byte[size];
        for (int i = 0; i < size; i++) {
            plaintext[i] = (byte) i;
        }
        EncryptedPayload payload = service.encrypt(keyPair.getPublic(), plaintext, null);

        // Act
        byte[] decrypted = service.decrypt(keyPair.getPrivate(), payload);

        // Assertions
        assertArrayEquals(plaintext, decrypted);
    }

    @Test
    void decrypt_ShouldThrowCryptoException_WhenPrivateKeyIsWrong() {
        // Arrange
        EncryptedPayload payload = encryptSample(service.generateKeyPair("ML-KEM-768").getPublic());
        PrivateKey otherPrivateKey = service.generateKeyPair("ML-KEM-768").getPrivate();

        // Act
        // Assertions
        CryptoException ex = assertThrows(CryptoException.class, () -> service.decrypt(otherPrivateKey, payload));
        assertTrue(ex.getMessage().contains("authentication tag mismatch"));
    }

    @Test
    void decrypt_ShouldThrowCryptoException_WhenCiphertextIsTampered() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = encryptSample(keyPair.getPublic());
        EncryptedPayload tampered = withCiphertext(payload, flipBit(payload.ciphertext(), 0));
        PrivateKey privateKey = keyPair.getPrivate();

        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> service.decrypt(privateKey, tampered));
    }

    @Test
    void decrypt_ShouldThrowCryptoException_WhenAuthenticationTagIsTampered() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = encryptSample(keyPair.getPublic());
        int lastByte = Base64.getDecoder().decode(payload.ciphertext()).length - 1;
        EncryptedPayload tampered = withCiphertext(payload, flipBit(payload.ciphertext(), lastByte));
        PrivateKey privateKey = keyPair.getPrivate();

        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> service.decrypt(privateKey, tampered));
    }

    @Test
    void decrypt_ShouldThrowCryptoException_WhenAadIsTampered() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = encryptSample(keyPair.getPublic());
        EncryptedPayload tampered = new EncryptedPayload(payload.version(), payload.algorithm(), payload.kemCiphertext(), payload.salt(), payload.iv(), payload.ciphertext(), "context-B");
        PrivateKey privateKey = keyPair.getPrivate();

        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> service.decrypt(privateKey, tampered));
    }

    @Test
    void decrypt_ShouldThrowCryptoException_WhenKemCiphertextIsTampered() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = encryptSample(keyPair.getPublic());
        EncryptedPayload tampered = new EncryptedPayload(payload.version(), payload.algorithm(), flipBit(payload.kemCiphertext(), 10), payload.salt(), payload.iv(), payload.ciphertext(), payload.aad());
        PrivateKey privateKey = keyPair.getPrivate();

        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> service.decrypt(privateKey, tampered));
    }

    @Test
    void decrypt_ShouldThrowCryptoException_WhenIvIsTampered() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = encryptSample(keyPair.getPublic());
        EncryptedPayload tampered = new EncryptedPayload(payload.version(), payload.algorithm(), payload.kemCiphertext(), payload.salt(), flipBit(payload.iv(), 0), payload.ciphertext(), payload.aad());
        PrivateKey privateKey = keyPair.getPrivate();

        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> service.decrypt(privateKey, tampered));
    }

    @Test
    void decrypt_ShouldThrowCryptoException_WhenSaltIsTampered() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = encryptSample(keyPair.getPublic());
        EncryptedPayload tampered = new EncryptedPayload(payload.version(), payload.algorithm(), payload.kemCiphertext(), flipBit(payload.salt(), 0), payload.iv(), payload.ciphertext(), payload.aad());
        PrivateKey privateKey = keyPair.getPrivate();

        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> service.decrypt(privateKey, tampered));
    }

    @Test
    void decrypt_ShouldThrowCryptoException_WhenVersionIsUnsupported() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = encryptSample(keyPair.getPublic());
        EncryptedPayload wrongVersion = new EncryptedPayload(99, payload.algorithm(), payload.kemCiphertext(), payload.salt(), payload.iv(), payload.ciphertext(), payload.aad());
        PrivateKey privateKey = keyPair.getPrivate();

        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> service.decrypt(privateKey, wrongVersion));
    }

    @Test
    void decrypt_ShouldThrowCryptoException_WhenPayloadAlgorithmIsUnsupported() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = encryptSample(keyPair.getPublic());
        EncryptedPayload wrongAlgorithm = new EncryptedPayload(payload.version(), "ML-KEM-768/AES-128-CBC", payload.kemCiphertext(), payload.salt(), payload.iv(), payload.ciphertext(), payload.aad());
        PrivateKey privateKey = keyPair.getPrivate();

        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> service.decrypt(privateKey, wrongAlgorithm));
    }

    @Test
    void decrypt_ShouldThrowCryptoException_WhenKeyAlgorithmDoesNotMatchPayload() {
        // Arrange
        EncryptedPayload payload = encryptSample(service.generateKeyPair("ML-KEM-768").getPublic());
        PrivateKey kem512PrivateKey = service.generateKeyPair("ML-KEM-512").getPrivate();

        // Act
        // Assertions
        CryptoException ex = assertThrows(CryptoException.class, () -> service.decrypt(kem512PrivateKey, payload));
        assertTrue(ex.getMessage().contains("does not match"));
    }

    @Test
    void decrypt_ShouldThrowCryptoException_WhenPayloadIsMalformed() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = encryptSample(keyPair.getPublic());
        EncryptedPayload badBase64 = new EncryptedPayload(payload.version(), payload.algorithm(), "!!!not-base64!!!", payload.salt(), payload.iv(), payload.ciphertext(), payload.aad());
        EncryptedPayload shortKem = new EncryptedPayload(payload.version(), payload.algorithm(), Base64.getEncoder().encodeToString(new byte[10]), payload.salt(), payload.iv(), payload.ciphertext(), payload.aad());
        EncryptedPayload shortIv = new EncryptedPayload(payload.version(), payload.algorithm(), payload.kemCiphertext(), payload.salt(), Base64.getEncoder().encodeToString(new byte[4]), payload.ciphertext(), payload.aad());
        PrivateKey privateKey = keyPair.getPrivate();

        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> service.decrypt(privateKey, badBase64));
        assertThrows(CryptoException.class, () -> service.decrypt(privateKey, shortKem));
        assertThrows(CryptoException.class, () -> service.decrypt(privateKey, shortIv));
        assertThrows(CryptoException.class, () -> service.decrypt(privateKey, null));
    }

    @Test
    void decodeKeys_ShouldReturnUsableKeys_WhenEncodedKeysAreValid() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        String publicKey = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
        String privateKey = Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded());
        byte[] plaintext = "stateless round trip".getBytes(StandardCharsets.UTF_8);

        // Act
        PublicKey decodedPublic = service.decodePublicKey(publicKey);
        PrivateKey decodedPrivate = service.decodePrivateKey(privateKey);

        // Assertions
        assertEquals("ML-KEM-768", service.algorithmOf(decodedPublic));
        assertEquals("ML-KEM-768", service.algorithmOf(decodedPrivate));
        assertArrayEquals(plaintext, service.decrypt(decodedPrivate, service.encrypt(decodedPublic, plaintext, null)));
    }

    @Test
    void generateKeyPair_ShouldThrowCryptoException_WhenAlgorithmIsUnsupported() {
        // Arrange
        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> service.generateKeyPair("RSA-2048"));
    }

    @Test
    void decodePublicKey_ShouldThrowCryptoException_WhenKeyIsInvalid() {
        // Arrange
        String truncatedKey = Base64.getEncoder().encodeToString(new byte[32]);

        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> service.decodePublicKey("not-base64!!"));
        assertThrows(CryptoException.class, () -> service.decodePublicKey(truncatedKey));
        assertThrows(CryptoException.class, () -> service.decodePublicKey(null));
    }

    @Test
    void decodePrivateKey_ShouldThrowCryptoException_WhenKeyIsInvalid() {
        // Arrange
        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> service.decodePrivateKey(""));
        assertThrows(CryptoException.class, () -> service.decodePrivateKey(null));
        String truncatedKey = Base64.getEncoder().encodeToString(new byte[32]);
        assertThrows(CryptoException.class, () -> service.decodePrivateKey(truncatedKey));
    }

    @Test
    void encrypt_ShouldThrowNullPointerException_WhenPublicKeyIsNull() {
        // Arrange
        byte[] plaintext = "data".getBytes(StandardCharsets.UTF_8);

        // Act
        // Assertions
        assertThrows(NullPointerException.class, () -> service.encrypt(null, plaintext, null));
    }

    @Test
    void encrypt_ShouldThrowNullPointerException_WhenPlaintextIsNull() {
        // Arrange
        PublicKey publicKey = service.generateKeyPair("ML-KEM-768").getPublic();

        // Act
        // Assertions
        assertThrows(NullPointerException.class, () -> service.encrypt(publicKey, null, null));
    }

    @Test
    void decrypt_ShouldThrowNullPointerException_WhenPrivateKeyIsNull() {
        // Arrange
        EncryptedPayload payload = encryptSample(service.generateKeyPair("ML-KEM-768").getPublic());

        // Act
        // Assertions
        assertThrows(NullPointerException.class, () -> service.decrypt(null, payload));
    }

    @Test
    void generateKeyPair_ShouldDefaultToMlKem768_WhenAlgorithmIsBlank() {
        // Arrange
        // Act
        KeyPair keyPair = service.generateKeyPair(" ");

        // Assertions
        assertEquals("ML-KEM-768", service.algorithmOf(keyPair.getPublic()));
    }

    @Test
    void decrypt_ShouldThrowCryptoException_WhenHeaderFieldsAreInvalid() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = encryptSample(keyPair.getPublic());
        EncryptedPayload noAlgorithm = new EncryptedPayload(payload.version(), null, payload.kemCiphertext(), payload.salt(), payload.iv(), payload.ciphertext(), payload.aad());
        EncryptedPayload unknownKem = new EncryptedPayload(payload.version(), "ML-KEM-999/AES-256-GCM/HKDF-SHA256", payload.kemCiphertext(), payload.salt(), payload.iv(), payload.ciphertext(), payload.aad());
        EncryptedPayload shortSalt = new EncryptedPayload(payload.version(), payload.algorithm(), payload.kemCiphertext(), Base64.getEncoder().encodeToString(new byte[4]), payload.iv(), payload.ciphertext(), payload.aad());
        EncryptedPayload shortCiphertext = withCiphertext(payload, Base64.getEncoder().encodeToString(new byte[4]));
        EncryptedPayload noAad = new EncryptedPayload(payload.version(), payload.algorithm(), payload.kemCiphertext(), payload.salt(), payload.iv(), payload.ciphertext(), null);
        PrivateKey privateKey = keyPair.getPrivate();

        // Act
        // Assertions
        for (EncryptedPayload invalid : List.of(noAlgorithm, unknownKem, shortSalt, shortCiphertext, noAad)) {
            assertThrows(CryptoException.class, () -> service.decrypt(privateKey, invalid));
        }
    }

    @Test
    void cryptoOperations_ShouldThrowCryptoException_WhenProviderLacksMlKem() {
        // Arrange
        PqHybridEncryptionService broken = new PqHybridEncryptionService(new Provider("EMPTY", "1.0", "no algorithms") {
        });
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = encryptSample(keyPair.getPublic());
        PublicKey publicKey = keyPair.getPublic();
        PrivateKey privateKey = keyPair.getPrivate();

        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> broken.generateKeyPair(null));
        assertThrows(CryptoException.class, () -> broken.encrypt(publicKey, new byte[0], null));
        assertThrows(CryptoException.class, () -> broken.decrypt(privateKey, payload));
    }

    @Test
    void cryptoOperations_ShouldThrowCryptoException_WhenAesCipherIsUnavailable() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = encryptSample(keyPair.getPublic());
        PublicKey publicKey = keyPair.getPublic();
        PrivateKey privateKey = keyPair.getPrivate();

        try (MockedStatic<Cipher> cipher = mockStatic(Cipher.class)) {
            cipher.when(() -> Cipher.getInstance(anyString())).thenThrow(new NoSuchAlgorithmException("AES unavailable"));

            // Act
            // Assertions
            assertThrows(CryptoException.class, () -> service.encrypt(publicKey, new byte[0], null));
            assertThrows(CryptoException.class, () -> service.decrypt(privateKey, payload));
        }
    }

    @Test
    void algorithmOf_ShouldThrowCryptoException_WhenKeyIsNotMlKem() {
        // Arrange
        Key rsaKey = new Key() {
            @Override
            public String getAlgorithm() {
                return "RSA";
            }

            @Override
            public String getFormat() {
                return "RAW";
            }

            @Override
            public byte[] getEncoded() {
                return new byte[0];
            }
        };

        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> service.algorithmOf(rsaKey));
    }
}
