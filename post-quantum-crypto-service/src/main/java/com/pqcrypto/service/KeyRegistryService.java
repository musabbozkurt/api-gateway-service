package com.pqcrypto.service;

import com.pqcrypto.model.GeneratedKeyResponse;
import com.pqcrypto.model.KeyResponse;
import org.springframework.stereotype.Service;

import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory registry of generated ML-KEM and ML-DSA key pairs, keyed by an opaque
 * UUID. Suitable for a demo / single-node service; replace with an HSM, KMS or
 * encrypted database for production use.
 */
@Service
public class KeyRegistryService {

    public static final String TYPE_ML_KEM = "ML-KEM";
    public static final String TYPE_ML_DSA = "ML-DSA";

    private record StoredKey(String keyId, String type, String algorithm, KeyPair keyPair, Instant createdAt) {
    }

    private final Map<String, StoredKey> keys = new ConcurrentHashMap<>();
    private final PqHybridEncryptionService encryptionService;
    private final MlDsaSignatureService signatureService;

    public KeyRegistryService(PqHybridEncryptionService encryptionService, MlDsaSignatureService signatureService) {
        this.encryptionService = encryptionService;
        this.signatureService = signatureService;
    }

    /**
     * Generates and stores a key pair.
     *
     * @param requestedType      "ML-KEM" (default) or "ML-DSA"
     * @param requestedAlgorithm algorithm name, or null/blank for the default of the type
     */
    public GeneratedKeyResponse generate(String requestedType, String requestedAlgorithm) {
        String type = normalizeType(requestedType);
        KeyPair keyPair;
        String algorithm;
        if (TYPE_ML_KEM.equals(type)) {
            keyPair = encryptionService.generateKeyPair(requestedAlgorithm);
            algorithm = encryptionService.algorithmOf(keyPair.getPublic());
        } else {
            keyPair = signatureService.generateKeyPair(requestedAlgorithm);
            algorithm = signatureService.algorithmOf(keyPair.getPublic());
        }
        String keyId = UUID.randomUUID().toString();
        Instant createdAt = Instant.now();
        keys.put(keyId, new StoredKey(keyId, type, algorithm, keyPair, createdAt));
        return new GeneratedKeyResponse(
                keyId,
                type,
                algorithm,
                encodeKey(keyPair.getPublic()),
                encodeKey(keyPair.getPrivate()),
                createdAt.toString()
        );
    }

    public KeyResponse get(String keyId) {
        StoredKey stored = require(keyId);
        return new KeyResponse(
                stored.keyId(),
                stored.type(),
                stored.algorithm(),
                encodeKey(stored.keyPair().getPublic()),
                stored.createdAt().toString()
        );
    }

    public void delete(String keyId) {
        if (keys.remove(keyId) == null) {
            throw new KeyNotFoundException(keyId);
        }
    }

    public PublicKey resolveKemPublicKey(String keyId, String encodedPublicKey) {
        if (hasText(keyId)) {
            return requireType(keyId, TYPE_ML_KEM).keyPair().getPublic();
        }
        if (!hasText(encodedPublicKey)) {
            throw new CryptoException("Either 'keyId' or 'publicKey' must be provided");
        }
        return encryptionService.decodePublicKey(encodedPublicKey);
    }

    public PrivateKey resolveKemPrivateKey(String keyId, String encodedPrivateKey) {
        if (hasText(keyId)) {
            return requireType(keyId, TYPE_ML_KEM).keyPair().getPrivate();
        }
        if (!hasText(encodedPrivateKey)) {
            throw new CryptoException("Either 'keyId' or 'privateKey' must be provided");
        }
        return encryptionService.decodePrivateKey(encodedPrivateKey);
    }

    public PublicKey resolveDsaPublicKey(String keyId, String encodedPublicKey) {
        if (hasText(keyId)) {
            return requireType(keyId, TYPE_ML_DSA).keyPair().getPublic();
        }
        if (!hasText(encodedPublicKey)) {
            throw new CryptoException("Either 'keyId' or 'publicKey' must be provided");
        }
        return signatureService.decodePublicKey(encodedPublicKey);
    }

    public PrivateKey resolveDsaPrivateKey(String keyId, String encodedPrivateKey) {
        if (hasText(keyId)) {
            return requireType(keyId, TYPE_ML_DSA).keyPair().getPrivate();
        }
        if (!hasText(encodedPrivateKey)) {
            throw new CryptoException("Either 'keyId' or 'privateKey' must be provided");
        }
        return signatureService.decodePrivateKey(encodedPrivateKey);
    }

    private StoredKey require(String keyId) {
        if (!hasText(keyId)) {
            throw new CryptoException("keyId must not be blank");
        }
        StoredKey stored = keys.get(keyId);
        if (stored == null) {
            throw new KeyNotFoundException(keyId);
        }
        return stored;
    }

    private StoredKey requireType(String keyId, String expectedType) {
        StoredKey stored = require(keyId);
        if (!stored.type().equals(expectedType)) {
            throw new CryptoException("Key '" + keyId + "' is of type " + stored.type() + ", expected " + expectedType);
        }
        return stored;
    }

    private static String normalizeType(String requestedType) {
        if (!hasText(requestedType)) {
            return TYPE_ML_KEM;
        }
        String type = requestedType.trim().toUpperCase(Locale.ROOT);
        if (!TYPE_ML_KEM.equals(type) && !TYPE_ML_DSA.equals(type)) {
            throw new CryptoException("Unsupported key type '" + requestedType + "'. Supported: ML-KEM, ML-DSA");
        }
        return type;
    }

    private static String encodeKey(java.security.Key key) {
        return Base64.getEncoder().encodeToString(key.getEncoded());
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
