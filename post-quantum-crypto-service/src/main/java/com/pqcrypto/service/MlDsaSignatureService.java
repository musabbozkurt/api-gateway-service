package com.pqcrypto.service;

import org.bouncycastle.jcajce.interfaces.MLDSAKey;
import org.bouncycastle.jcajce.spec.MLDSAParameterSpec;
import org.springframework.stereotype.Service;

import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.SignatureException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Post-quantum digital signatures using ML-DSA (NIST FIPS 204, formerly Dilithium).
 */
@Service
public class MlDsaSignatureService {

    public static final String KEY_TYPE = "ML-DSA";
    public static final String DEFAULT_ALGORITHM = "ML-DSA-65";
    public static final List<String> SUPPORTED_ALGORITHMS = List.of("ML-DSA-44", DEFAULT_ALGORITHM, "ML-DSA-87");

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Provider provider;

    public MlDsaSignatureService(Provider provider) {
        this.provider = Objects.requireNonNull(provider, "provider");
    }

    /** Generates an ML-DSA key pair. {@code algorithm} defaults to ML-DSA-65 when null/blank. */
    public KeyPair generateKeyPair(String algorithm) {
        String normalized = normalizeAlgorithm(algorithm);
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance(KEY_TYPE, provider);
            generator.initialize(parameterSpec(normalized), RANDOM);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new CryptoException("ML-DSA key pair generation failed", e);
        }
    }

    /** Signs {@code message} and returns the raw signature bytes. */
    public byte[] sign(PrivateKey privateKey, byte[] message) {
        Objects.requireNonNull(privateKey, "privateKey");
        Objects.requireNonNull(message, "message");
        try {
            Signature signature = Signature.getInstance(KEY_TYPE, provider);
            signature.initSign(privateKey, RANDOM);
            signature.update(message);
            return signature.sign();
        } catch (GeneralSecurityException e) {
            throw new CryptoException("ML-DSA signing failed", e);
        }
    }

    /**
     * Verifies a raw ML-DSA signature. A malformed signature simply returns
     * {@code false} instead of throwing.
     */
    public boolean verify(PublicKey publicKey, byte[] message, byte[] signatureBytes) {
        Objects.requireNonNull(publicKey, "publicKey");
        Objects.requireNonNull(message, "message");
        if (signatureBytes == null || signatureBytes.length == 0) {
            return false;
        }
        try {
            Signature signature = Signature.getInstance(KEY_TYPE, provider);
            signature.initVerify(publicKey);
            signature.update(message);
            return signature.verify(signatureBytes);
        } catch (SignatureException _) {
            return false;
        } catch (GeneralSecurityException e) {
            throw new CryptoException("ML-DSA verification failed", e);
        }
    }

    /** Decodes a Base64 X.509 SubjectPublicKeyInfo into an ML-DSA public key. */
    public PublicKey decodePublicKey(String base64) {
        byte[] der = decode(base64, "publicKey");
        try {
            return KeyFactory.getInstance(KEY_TYPE, provider).generatePublic(new X509EncodedKeySpec(der));
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Invalid ML-DSA public key (expected Base64 X.509 SubjectPublicKeyInfo)", e);
        }
    }

    /** Decodes a Base64 PKCS#8 PrivateKeyInfo into an ML-DSA private key. */
    public PrivateKey decodePrivateKey(String base64) {
        byte[] der = decode(base64, "privateKey");
        try {
            return KeyFactory.getInstance(KEY_TYPE, provider).generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Invalid ML-DSA private key (expected Base64 PKCS#8 PrivateKeyInfo)", e);
        }
    }

    /** Returns the canonical ML-DSA algorithm name of a key, e.g. {@code ML-DSA-65}. */
    public String algorithmOf(Key key) {
        if (key instanceof MLDSAKey mldsaKey) {
            return mldsaKey.getParameterSpec().getName();
        }
        throw new CryptoException("Unsupported key: expected an ML-DSA key");
    }

    private static byte[] decode(String base64, String field) {
        if (base64 == null || base64.isBlank()) {
            throw new CryptoException("Missing required field: " + field);
        }
        try {
            return Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            throw new CryptoException("Field '" + field + "' is not valid Base64", e);
        }
    }

    private static String normalizeAlgorithm(String algorithm) {
        if (algorithm == null || algorithm.isBlank()) {
            return DEFAULT_ALGORITHM;
        }
        String normalized = algorithm.trim().toUpperCase(Locale.ROOT);
        if (!SUPPORTED_ALGORITHMS.contains(normalized)) {
            throw new CryptoException("Unsupported ML-DSA algorithm '" + algorithm + "'. Supported: " + SUPPORTED_ALGORITHMS);
        }
        return normalized;
    }

    private static MLDSAParameterSpec parameterSpec(String algorithm) {
        return switch (algorithm) {
            case "ML-DSA-44" -> MLDSAParameterSpec.ml_dsa_44;
            case "ML-DSA-65" -> MLDSAParameterSpec.ml_dsa_65;
            case "ML-DSA-87" -> MLDSAParameterSpec.ml_dsa_87;
            default -> throw new CryptoException("Unsupported ML-DSA algorithm: " + algorithm);
        };
    }
}
