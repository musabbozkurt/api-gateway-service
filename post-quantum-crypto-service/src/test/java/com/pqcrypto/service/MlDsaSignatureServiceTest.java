package com.pqcrypto.service;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.PublicKey;
import java.security.Signature;
import java.security.SignatureException;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class MlDsaSignatureServiceTest {

    private final Provider provider = new BouncyCastleProvider();
    private final MlDsaSignatureService service = new MlDsaSignatureService(provider);

    @Test
    void generateKeyPair_ShouldDefaultToMlDsa65_WhenAlgorithmIsNull() {
        // Arrange
        // Act
        KeyPair keyPair = service.generateKeyPair(null);

        // Assertions
        assertEquals("ML-DSA-65", service.algorithmOf(keyPair.getPublic()));
        assertEquals("ML-DSA-65", service.algorithmOf(keyPair.getPrivate()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ML-DSA-44", "ML-DSA-65", "ML-DSA-87"})
    void verify_ShouldReturnTrue_WhenAnyParameterSetIsUsed(String algorithm) {
        // Arrange
        KeyPair keyPair = service.generateKeyPair(algorithm);
        byte[] message = ("signed message for " + algorithm).getBytes(StandardCharsets.UTF_8);
        byte[] signature = service.sign(keyPair.getPrivate(), message);

        // Act
        boolean valid = service.verify(keyPair.getPublic(), message, signature);

        // Assertions
        assertEquals(algorithm, service.algorithmOf(keyPair.getPublic()));
        assertTrue(signature.length > 0);
        assertTrue(valid);
    }

    @Test
    void verify_ShouldReturnFalse_WhenMessageIsTampered() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-DSA-65");
        byte[] signature = service.sign(keyPair.getPrivate(), "authentic message".getBytes(StandardCharsets.UTF_8));

        // Act
        boolean valid = service.verify(keyPair.getPublic(), "tampered message".getBytes(StandardCharsets.UTF_8), signature);

        // Assertions
        assertFalse(valid);
    }

    @Test
    void verify_ShouldReturnFalse_WhenSignatureIsTampered() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-DSA-65");
        byte[] message = "authentic message".getBytes(StandardCharsets.UTF_8);
        byte[] signature = service.sign(keyPair.getPrivate(), message);
        signature[0] ^= 0x01;

        // Act
        boolean valid = service.verify(keyPair.getPublic(), message, signature);

        // Assertions
        assertFalse(valid);
    }

    @Test
    void verify_ShouldReturnFalse_WhenPublicKeyIsWrong() {
        // Arrange
        KeyPair signer = service.generateKeyPair("ML-DSA-65");
        KeyPair other = service.generateKeyPair("ML-DSA-65");
        byte[] message = "who signed this?".getBytes(StandardCharsets.UTF_8);
        byte[] signature = service.sign(signer.getPrivate(), message);

        // Act
        boolean valid = service.verify(other.getPublic(), message, signature);

        // Assertions
        assertFalse(valid);
    }

    @Test
    void verify_ShouldReturnFalse_WhenSignatureIsMalformed() {
        // Arrange
        PublicKey publicKey = service.generateKeyPair("ML-DSA-65").getPublic();
        byte[] message = "message".getBytes(StandardCharsets.UTF_8);

        // Act
        // Assertions
        assertFalse(service.verify(publicKey, message, new byte[0]));
        assertFalse(service.verify(publicKey, message, new byte[]{1, 2, 3}));
        assertFalse(service.verify(publicKey, message, null));
    }

    @Test
    void decodeKeys_ShouldReturnUsableKeys_WhenEncodedKeysAreValid() {
        // Arrange
        KeyPair keyPair = service.generateKeyPair("ML-DSA-65");
        String publicKey = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
        String privateKey = Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded());
        byte[] message = "stateless signing".getBytes(StandardCharsets.UTF_8);

        // Act
        PublicKey decodedPublic = service.decodePublicKey(publicKey);
        PrivateKey decodedPrivate = service.decodePrivateKey(privateKey);

        // Assertions
        assertEquals("ML-DSA-65", service.algorithmOf(decodedPublic));
        assertEquals("ML-DSA-65", service.algorithmOf(decodedPrivate));
        assertTrue(service.verify(decodedPublic, message, service.sign(decodedPrivate, message)));
    }

    @Test
    void generateKeyPair_ShouldThrowCryptoException_WhenAlgorithmIsUnsupported() {
        // Arrange
        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> service.generateKeyPair("Dilithium5"));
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
    void generateKeyPair_ShouldDefaultToMlDsa65_WhenAlgorithmIsBlank() {
        // Arrange
        // Act
        KeyPair keyPair = service.generateKeyPair(" ");

        // Assertions
        assertEquals("ML-DSA-65", service.algorithmOf(keyPair.getPublic()));
    }

    @Test
    void cryptoOperations_ShouldThrowCryptoException_WhenProviderLacksMlDsa() {
        // Arrange
        MlDsaSignatureService broken = new MlDsaSignatureService(new Provider("EMPTY", "1.0", "no algorithms") {
        });
        KeyPair keyPair = service.generateKeyPair("ML-DSA-65");
        PrivateKey privateKey = keyPair.getPrivate();
        PublicKey publicKey = keyPair.getPublic();
        byte[] message = "message".getBytes(StandardCharsets.UTF_8);

        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> broken.generateKeyPair(null));
        assertThrows(CryptoException.class, () -> broken.sign(privateKey, message));
        assertThrows(CryptoException.class, () -> broken.verify(publicKey, message, new byte[]{1}));
    }

    @Test
    void verify_ShouldReturnFalse_WhenSignatureEngineRejectsSignature() throws GeneralSecurityException {
        // Arrange
        PublicKey publicKey = service.generateKeyPair("ML-DSA-65").getPublic();
        Signature engine = mock(Signature.class);
        when(engine.verify(any(byte[].class))).thenThrow(new SignatureException("bad encoding"));

        try (MockedStatic<Signature> signatures = mockStatic(Signature.class)) {
            signatures.when(() -> Signature.getInstance(MlDsaSignatureService.KEY_TYPE, provider)).thenReturn(engine);

            // Act
            boolean valid = service.verify(publicKey, new byte[0], new byte[]{1});

            // Assertions
            assertFalse(valid);
        }
    }

    @Test
    void sign_ShouldThrowNullPointerException_WhenPrivateKeyIsNull() {
        // Arrange
        byte[] message = "message".getBytes(StandardCharsets.UTF_8);

        // Act
        // Assertions
        assertThrows(NullPointerException.class, () -> service.sign(null, message));
    }

    @Test
    void sign_ShouldThrowNullPointerException_WhenMessageIsNull() {
        // Arrange
        PrivateKey privateKey = service.generateKeyPair("ML-DSA-65").getPrivate();

        // Act
        // Assertions
        assertThrows(NullPointerException.class, () -> service.sign(privateKey, null));
    }

    @Test
    void verify_ShouldThrowNullPointerException_WhenPublicKeyIsNull() {
        // Arrange
        byte[] message = "message".getBytes(StandardCharsets.UTF_8);

        // Act
        // Assertions
        assertThrows(NullPointerException.class, () -> service.verify(null, message, new byte[0]));
    }

    @Test
    void verify_ShouldThrowNullPointerException_WhenMessageIsNull() {
        // Arrange
        PublicKey publicKey = service.generateKeyPair("ML-DSA-65").getPublic();

        // Act
        // Assertions
        assertThrows(NullPointerException.class, () -> service.verify(publicKey, null, new byte[0]));
    }

    @Test
    void algorithmOf_ShouldThrowCryptoException_WhenKeyIsNotMlDsa() {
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
