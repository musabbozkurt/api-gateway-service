package com.pqcrypto.service;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.KeyPair;
import java.security.Provider;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MlDsaSignatureServiceTest {

    private final Provider provider = new BouncyCastleProvider();
    private final MlDsaSignatureService service = new MlDsaSignatureService(provider);

    @Test
    void defaultAlgorithmIsMlDsa65() {
        KeyPair keyPair = service.generateKeyPair(null);
        assertEquals("ML-DSA-65", service.algorithmOf(keyPair.getPublic()));
        assertEquals("ML-DSA-65", service.algorithmOf(keyPair.getPrivate()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ML-DSA-44", "ML-DSA-65", "ML-DSA-87"})
    void signAndVerifyAllParameterSets(String algorithm) {
        KeyPair keyPair = service.generateKeyPair(algorithm);
        assertEquals(algorithm, service.algorithmOf(keyPair.getPublic()));

        byte[] message = ("signed message for " + algorithm).getBytes(StandardCharsets.UTF_8);
        byte[] signature = service.sign(keyPair.getPrivate(), message);

        assertTrue(signature.length > 0);
        assertTrue(service.verify(keyPair.getPublic(), message, signature));
    }

    @Test
    void verificationFailsForTamperedMessage() {
        KeyPair keyPair = service.generateKeyPair("ML-DSA-65");
        byte[] message = "authentic message".getBytes(StandardCharsets.UTF_8);
        byte[] signature = service.sign(keyPair.getPrivate(), message);

        assertFalse(service.verify(keyPair.getPublic(), "tampered message".getBytes(StandardCharsets.UTF_8), signature));
    }

    @Test
    void verificationFailsForTamperedSignature() {
        KeyPair keyPair = service.generateKeyPair("ML-DSA-65");
        byte[] message = "authentic message".getBytes(StandardCharsets.UTF_8);
        byte[] signature = service.sign(keyPair.getPrivate(), message);
        signature[0] ^= 0x01;

        assertFalse(service.verify(keyPair.getPublic(), message, signature));
    }

    @Test
    void verificationFailsForWrongKey() {
        KeyPair signer = service.generateKeyPair("ML-DSA-65");
        KeyPair other = service.generateKeyPair("ML-DSA-65");
        byte[] message = "who signed this?".getBytes(StandardCharsets.UTF_8);
        byte[] signature = service.sign(signer.getPrivate(), message);

        assertFalse(service.verify(other.getPublic(), message, signature));
    }

    @Test
    void malformedSignatureReturnsFalse() {
        KeyPair keyPair = service.generateKeyPair("ML-DSA-65");
        byte[] message = "message".getBytes(StandardCharsets.UTF_8);

        assertFalse(service.verify(keyPair.getPublic(), message, new byte[0]));
        assertFalse(service.verify(keyPair.getPublic(), message, new byte[]{1, 2, 3}));
        assertFalse(service.verify(keyPair.getPublic(), message, null));
    }

    @Test
    void encodedKeysCanBeDecodedAndUsed() {
        KeyPair keyPair = service.generateKeyPair("ML-DSA-65");
        String publicKey = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
        String privateKey = Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded());

        var decodedPublic = service.decodePublicKey(publicKey);
        var decodedPrivate = service.decodePrivateKey(privateKey);
        assertEquals("ML-DSA-65", service.algorithmOf(decodedPublic));
        assertEquals("ML-DSA-65", service.algorithmOf(decodedPrivate));

        byte[] message = "stateless signing".getBytes(StandardCharsets.UTF_8);
        byte[] signature = service.sign(decodedPrivate, message);
        assertTrue(service.verify(decodedPublic, message, signature));
    }

    @Test
    void invalidKeysAndAlgorithmsAreRejected() {
        assertThrows(CryptoException.class, () -> service.generateKeyPair("Dilithium5"));
        assertThrows(CryptoException.class, () -> service.decodePublicKey("not-base64!!"));
        assertThrows(CryptoException.class, () -> service.decodePublicKey(Base64.getEncoder().encodeToString(new byte[32])));
        assertThrows(CryptoException.class, () -> service.decodePrivateKey(""));
    }

    // --- Missing test cases added below ---

    @Test
    void signWithNullPrivateKeyThrows() {
        assertThrows(NullPointerException.class, () -> service.sign(null, "message".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void signWithNullMessageThrows() {
        KeyPair keyPair = service.generateKeyPair("ML-DSA-65");
        assertThrows(NullPointerException.class, () -> service.sign(keyPair.getPrivate(), null));
    }

    @Test
    void verifyWithNullPublicKeyThrows() {
        assertThrows(NullPointerException.class, () -> service.verify(null, "message".getBytes(StandardCharsets.UTF_8), new byte[0]));
    }

    @Test
    void verifyWithNullMessageThrows() {
        KeyPair keyPair = service.generateKeyPair("ML-DSA-65");
        assertThrows(NullPointerException.class, () -> service.verify(keyPair.getPublic(), null, new byte[0]));
    }

    @Test
    void algorithmOfWithNonMlDsaKeyThrows() {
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

    @Test
    void decodePublicKeyWithNullThrows() {
        assertThrows(CryptoException.class, () -> service.decodePublicKey(null));
    }

    @Test
    void decodePrivateKeyWithNullThrows() {
        assertThrows(CryptoException.class, () -> service.decodePrivateKey(null));
    }
}
