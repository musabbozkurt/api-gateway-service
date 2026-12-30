package com.pqcrypto.service;

import com.pqcrypto.model.EncryptedPayload;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PqHybridEncryptionServiceTest {

    private final Provider provider = new BouncyCastleProvider();
    private final PqHybridEncryptionService service = new PqHybridEncryptionService(provider);

    @Test
    void roundTripWithDefaultAlgorithm() {
        KeyPair keyPair = service.generateKeyPair(null);
        assertEquals("ML-KEM-768", service.algorithmOf(keyPair.getPublic()));

        byte[] plaintext = "Attack at dawn — post-quantum safe!".getBytes(StandardCharsets.UTF_8);
        EncryptedPayload payload = service.encrypt(keyPair.getPublic(), plaintext, null);

        assertEquals(PqHybridEncryptionService.PAYLOAD_VERSION, payload.version());
        assertEquals("ML-KEM-768/AES-256-GCM/HKDF-SHA256", payload.algorithm());
        assertEquals("", payload.aad());
        assertEquals(1088, Base64.getDecoder().decode(payload.kemCiphertext()).length, "ML-KEM-768 encapsulation is 1088 bytes");
        assertEquals(32, Base64.getDecoder().decode(payload.salt()).length);
        assertEquals(12, Base64.getDecoder().decode(payload.iv()).length);

        byte[] decrypted = service.decrypt(keyPair.getPrivate(), payload);
        assertArrayEquals(plaintext, decrypted);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ML-KEM-512", "ML-KEM-768", "ML-KEM-1024"})
    void roundTripAllParameterSets(String algorithm) {
        KeyPair keyPair = service.generateKeyPair(algorithm);
        assertEquals(algorithm, service.algorithmOf(keyPair.getPublic()));

        byte[] plaintext = ("secret for " + algorithm).getBytes(StandardCharsets.UTF_8);
        EncryptedPayload payload = service.encrypt(keyPair.getPublic(), plaintext, "tenant-42");
        assertEquals(algorithm + "/AES-256-GCM/HKDF-SHA256", payload.algorithm());
        assertEquals("tenant-42", payload.aad());

        assertArrayEquals(plaintext, service.decrypt(keyPair.getPrivate(), payload));
    }

    @Test
    void encryptingSamePlaintextTwiceProducesDifferentPayloads() {
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        byte[] plaintext = "same message".getBytes(StandardCharsets.UTF_8);

        EncryptedPayload first = service.encrypt(keyPair.getPublic(), plaintext, null);
        EncryptedPayload second = service.encrypt(keyPair.getPublic(), plaintext, null);

        assertNotEquals(first.kemCiphertext(), second.kemCiphertext());
        assertNotEquals(first.salt(), second.salt());
        assertNotEquals(first.iv(), second.iv());
        assertNotEquals(first.ciphertext(), second.ciphertext());
    }

    @Test
    void binaryAndEmptyPayloadsRoundTrip() {
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        byte[] binary = new byte[256];
        for (int i = 0; i < binary.length; i++) {
            binary[i] = (byte) i;
        }
        assertArrayEquals(binary, service.decrypt(keyPair.getPrivate(), service.encrypt(keyPair.getPublic(), binary, null)));
        assertArrayEquals(new byte[0], service.decrypt(keyPair.getPrivate(), service.encrypt(keyPair.getPublic(), new byte[0], null)));
    }

    @Test
    void largePlaintextRoundTrip() {
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        byte[] large = new byte[100_000];
        for (int i = 0; i < large.length; i++) {
            large[i] = (byte) (i % 256);
        }
        assertArrayEquals(large, service.decrypt(keyPair.getPrivate(), service.encrypt(keyPair.getPublic(), large, null)));
    }

    @Test
    void decryptWithWrongPrivateKeyFails() {
        KeyPair recipient = service.generateKeyPair("ML-KEM-768");
        KeyPair attacker = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = service.encrypt(recipient.getPublic(), "top secret".getBytes(StandardCharsets.UTF_8), null);

        PrivateKey privateKey = attacker.getPrivate();
        CryptoException ex = assertThrows(CryptoException.class, () -> service.decrypt(privateKey, payload));
        assertTrue(ex.getMessage().contains("authentication tag mismatch"));
    }

    @Test
    void tamperedCiphertextFails() {
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = service.encrypt(keyPair.getPublic(), "integrity matters".getBytes(StandardCharsets.UTF_8), null);

        byte[] ciphertext = Base64.getDecoder().decode(payload.ciphertext());
        ciphertext[0] ^= 0x01;
        EncryptedPayload tampered = withCiphertext(payload, Base64.getEncoder().encodeToString(ciphertext));

        assertThrows(CryptoException.class, () -> service.decrypt(keyPair.getPrivate(), tampered));
    }

    @Test
    void tamperedAuthenticationTagFails() {
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = service.encrypt(keyPair.getPublic(), "integrity matters".getBytes(StandardCharsets.UTF_8), null);

        byte[] ciphertext = Base64.getDecoder().decode(payload.ciphertext());
        ciphertext[ciphertext.length - 1] ^= 0x01; // flip a bit in the GCM tag
        EncryptedPayload tampered = withCiphertext(payload, Base64.getEncoder().encodeToString(ciphertext));

        assertThrows(CryptoException.class, () -> service.decrypt(keyPair.getPrivate(), tampered));
    }

    @Test
    void tamperedAadFieldFails() {
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = service.encrypt(keyPair.getPublic(), "bound to aad".getBytes(StandardCharsets.UTF_8), "context-A");

        EncryptedPayload tampered = new EncryptedPayload(
                payload.version(), payload.algorithm(), payload.kemCiphertext(), payload.salt(),
                payload.iv(), payload.ciphertext(), "context-B");

        assertThrows(CryptoException.class, () -> service.decrypt(keyPair.getPrivate(), tampered));
    }

    @Test
    void tamperedKemCiphertextFails() {
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = service.encrypt(keyPair.getPublic(), "kem binding".getBytes(StandardCharsets.UTF_8), null);

        byte[] kemCiphertext = Base64.getDecoder().decode(payload.kemCiphertext());
        kemCiphertext[10] ^= 0x01;
        EncryptedPayload tampered = new EncryptedPayload(
                payload.version(), payload.algorithm(), Base64.getEncoder().encodeToString(kemCiphertext), payload.salt(),
                payload.iv(), payload.ciphertext(), payload.aad());

        assertThrows(CryptoException.class, () -> service.decrypt(keyPair.getPrivate(), tampered));
    }

    @Test
    void tamperedIvOrSaltFails() {
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = service.encrypt(keyPair.getPublic(), "header binding".getBytes(StandardCharsets.UTF_8), null);

        byte[] iv = Base64.getDecoder().decode(payload.iv());
        iv[0] ^= 0x01;
        EncryptedPayload tamperedIv = new EncryptedPayload(
                payload.version(), payload.algorithm(), payload.kemCiphertext(), payload.salt(),
                Base64.getEncoder().encodeToString(iv), payload.ciphertext(), payload.aad());
        assertThrows(CryptoException.class, () -> service.decrypt(keyPair.getPrivate(), tamperedIv));

        byte[] salt = Base64.getDecoder().decode(payload.salt());
        salt[0] ^= 0x01;
        EncryptedPayload tamperedSalt = new EncryptedPayload(
                payload.version(), payload.algorithm(), payload.kemCiphertext(), Base64.getEncoder().encodeToString(salt),
                payload.iv(), payload.ciphertext(), payload.aad());
        assertThrows(CryptoException.class, () -> service.decrypt(keyPair.getPrivate(), tamperedSalt));
    }

    @Test
    void unsupportedVersionOrAlgorithmIsRejected() {
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = service.encrypt(keyPair.getPublic(), "versioned".getBytes(StandardCharsets.UTF_8), null);

        EncryptedPayload wrongVersion = new EncryptedPayload(
                99, payload.algorithm(), payload.kemCiphertext(), payload.salt(),
                payload.iv(), payload.ciphertext(), payload.aad());
        assertThrows(CryptoException.class, () -> service.decrypt(keyPair.getPrivate(), wrongVersion));

        EncryptedPayload wrongAlgorithm = new EncryptedPayload(
                payload.version(), "ML-KEM-768/AES-128-CBC", payload.kemCiphertext(), payload.salt(),
                payload.iv(), payload.ciphertext(), payload.aad());
        assertThrows(CryptoException.class, () -> service.decrypt(keyPair.getPrivate(), wrongAlgorithm));
    }

    @Test
    void keyAlgorithmMustMatchPayloadAlgorithm() {
        KeyPair kem512 = service.generateKeyPair("ML-KEM-512");
        KeyPair kem768 = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = service.encrypt(kem768.getPublic(), "mismatch".getBytes(StandardCharsets.UTF_8), null);

        CryptoException ex = assertThrows(CryptoException.class, () -> service.decrypt(kem512.getPrivate(), payload));
        assertTrue(ex.getMessage().contains("does not match"));
    }

    @Test
    void malformedPayloadsAreRejected() {
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = service.encrypt(keyPair.getPublic(), "valid".getBytes(StandardCharsets.UTF_8), null);

        // not Base64
        EncryptedPayload badBase64 = new EncryptedPayload(
                payload.version(), payload.algorithm(), "!!!not-base64!!!", payload.salt(),
                payload.iv(), payload.ciphertext(), payload.aad());
        assertThrows(CryptoException.class, () -> service.decrypt(keyPair.getPrivate(), badBase64));

        // truncated KEM ciphertext
        EncryptedPayload shortKem = new EncryptedPayload(
                payload.version(), payload.algorithm(), Base64.getEncoder().encodeToString(new byte[10]), payload.salt(),
                payload.iv(), payload.ciphertext(), payload.aad());
        assertThrows(CryptoException.class, () -> service.decrypt(keyPair.getPrivate(), shortKem));

        // wrong IV length
        EncryptedPayload shortIv = new EncryptedPayload(
                payload.version(), payload.algorithm(), payload.kemCiphertext(), payload.salt(),
                Base64.getEncoder().encodeToString(new byte[4]), payload.ciphertext(), payload.aad());
        assertThrows(CryptoException.class, () -> service.decrypt(keyPair.getPrivate(), shortIv));

        assertThrows(CryptoException.class, () -> service.decrypt(keyPair.getPrivate(), null));
    }

    @Test
    void encodedKeysCanBeDecodedAndUsed() {
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        String publicKey = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
        String privateKey = Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded());

        var decodedPublic = service.decodePublicKey(publicKey);
        var decodedPrivate = service.decodePrivateKey(privateKey);
        assertEquals("ML-KEM-768", service.algorithmOf(decodedPublic));
        assertEquals("ML-KEM-768", service.algorithmOf(decodedPrivate));

        byte[] plaintext = "stateless round trip".getBytes(StandardCharsets.UTF_8);
        EncryptedPayload payload = service.encrypt(decodedPublic, plaintext, null);
        assertArrayEquals(plaintext, service.decrypt(decodedPrivate, payload));
    }

    @Test
    void invalidKeysAndAlgorithmsAreRejected() {
        assertThrows(CryptoException.class, () -> service.generateKeyPair("RSA-2048"));
        assertThrows(CryptoException.class, () -> service.decodePublicKey("not-base64!!"));
        assertThrows(CryptoException.class, () -> service.decodePublicKey(Base64.getEncoder().encodeToString(new byte[32])));
        assertThrows(CryptoException.class, () -> service.decodePrivateKey(""));
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        EncryptedPayload payload = service.encrypt(keyPair.getPublic(), "x".getBytes(StandardCharsets.UTF_8), null);
        assertFalse(payload.ciphertext().isEmpty());
    }

    // --- Missing test cases added below ---

    @Test
    void encryptWithNullPublicKeyThrows() {
        assertThrows(NullPointerException.class, () -> service.encrypt(null, "data".getBytes(StandardCharsets.UTF_8), null));
    }

    @Test
    void encryptWithNullPlaintextThrows() {
        KeyPair keyPair = service.generateKeyPair("ML-KEM-768");
        assertThrows(NullPointerException.class, () -> service.encrypt(keyPair.getPublic(), null, null));
    }

    @Test
    void decryptWithNullPrivateKeyThrows() {
        assertThrows(NullPointerException.class, () -> service.decrypt(null, null));
    }

    @Test
    void decodePublicKeyWithNullThrows() {
        assertThrows(CryptoException.class, () -> service.decodePublicKey(null));
    }

    @Test
    void decodePrivateKeyWithNullThrows() {
        assertThrows(CryptoException.class, () -> service.decodePrivateKey(null));
    }

    @Test
    void algorithmOfWithNonMlKemKeyThrows() {
        Key rsaKey = new java.security.Key() {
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
        assertThrows(CryptoException.class, () -> service.algorithmOf(rsaKey));
    }

    private static EncryptedPayload withCiphertext(EncryptedPayload payload, String ciphertext) {
        return new EncryptedPayload(payload.version(), payload.algorithm(), payload.kemCiphertext(),
                payload.salt(), payload.iv(), ciphertext, payload.aad());
    }
}
