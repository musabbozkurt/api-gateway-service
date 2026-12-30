package com.pqcrypto.service;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.Test;

import java.security.Provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class KeyRegistryServiceTest {

    private final Provider provider = new BouncyCastleProvider();
    private final KeyRegistryService service = new KeyRegistryService(new PqHybridEncryptionService(provider), new MlDsaSignatureService(provider));

    @Test
    void generate_ShouldDefaultToMlKem_WhenTypeIsBlank() {
        // Arrange
        // Act
        String type = service.generate(" ", null).type();

        // Assertions
        assertEquals(KeyRegistryService.TYPE_ML_KEM, type);
    }

    @Test
    void get_ShouldThrowCryptoException_WhenKeyIdIsBlank() {
        // Arrange
        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> service.get(" "));
    }

    @Test
    void resolveKeys_ShouldThrowCryptoException_WhenKeyMaterialIsMissing() {
        // Arrange
        // Act
        // Assertions
        assertThrows(CryptoException.class, () -> service.resolveKemPublicKey(null, null));
        assertThrows(CryptoException.class, () -> service.resolveKemPrivateKey(null, null));
        assertThrows(CryptoException.class, () -> service.resolveDsaPublicKey(null, null));
        assertThrows(CryptoException.class, () -> service.resolveDsaPrivateKey(null, null));
    }
}
