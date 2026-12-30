package com.pqcrypto.service;

import com.pqcrypto.model.EncryptedPayload;
import org.bouncycastle.crypto.digests.SHA256Digest;
import org.bouncycastle.crypto.generators.HKDFBytesGenerator;
import org.bouncycastle.crypto.params.HKDFParameters;
import org.bouncycastle.jcajce.interfaces.MLKEMKey;
import org.bouncycastle.jcajce.spec.MLKEMParameterSpec;
import org.springframework.stereotype.Service;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.DecapsulateException;
import javax.crypto.KEM;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Post-quantum hybrid encryption built from standardized (NIST FIPS 203) ML-KEM
 * and a symmetric AEAD:
 *
 * <ol>
 *   <li><b>Key encapsulation</b>: ML-KEM (default ML-KEM-768) produces a random
 *       shared secret and a KEM ciphertext bound to the recipient's public key.</li>
 *   <li><b>Key derivation</b>: HKDF-SHA256 turns the shared secret, a fresh random
 *       salt and the payload algorithm id into a 256-bit AES key.</li>
 *   <li><b>Encryption</b>: AES-256-GCM encrypts the plaintext with a fresh random
 *       96-bit IV. The GCM additional authenticated data (AAD) binds the algorithm
 *       id, KEM ciphertext, salt, IV and caller supplied AAD, so tampering with any
 *       header field or mixing ciphertext components is detected.</li>
 * </ol>
 *
 * <p>Symmetric AES-256 is already quantum-safe against Grover's algorithm
 * (128-bit post-quantum security), so only the key exchange needs to be
 * post-quantum.
 */
@Service
public class PqHybridEncryptionService {

    public static final String KEY_TYPE = "ML-KEM";
    public static final String DEFAULT_ALGORITHM = "ML-KEM-768";
    public static final List<String> SUPPORTED_ALGORITHMS = List.of("ML-KEM-512", "ML-KEM-768", "ML-KEM-1024");
    public static final String HYBRID_SCHEME = "ML-KEM + HKDF-SHA256 + AES-256-GCM";
    public static final String KDF = "HKDF-SHA256";
    public static final String AEAD = "AES-256-GCM";
    public static final int PAYLOAD_VERSION = 1;

    private static final String PAYLOAD_ALGORITHM_SUFFIX = "/AES-256-GCM/HKDF-SHA256";
    private static final String AES_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int AES_KEY_BYTES = 32;
    private static final int SALT_BYTES = 32;
    private static final int IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final int GCM_TAG_BYTES = GCM_TAG_BITS / 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Provider provider;

    public PqHybridEncryptionService(Provider provider) {
        this.provider = Objects.requireNonNull(provider, "provider");
    }

    /** Generates an ML-KEM key pair. {@code algorithm} defaults to ML-KEM-768 when null/blank. */
    public KeyPair generateKeyPair(String algorithm) {
        String normalized = normalizeAlgorithm(algorithm);
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance(KEY_TYPE, provider);
            generator.initialize(parameterSpec(normalized), RANDOM);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new CryptoException("ML-KEM key pair generation failed", e);
        }
    }

    /**
     * Encrypts {@code plaintext} for the holder of {@code publicKey}.
     *
     * @param aad optional additional authenticated data, may be {@code null}
     */
    public EncryptedPayload encrypt(PublicKey publicKey, byte[] plaintext, String aad) {
        Objects.requireNonNull(publicKey, "publicKey");
        Objects.requireNonNull(plaintext, "plaintext");

        String kemAlgorithm = algorithmOf(publicKey);
        String payloadAlgorithm = payloadAlgorithm(kemAlgorithm);
        String aadValue = aad == null ? "" : aad;

        byte[] kemCiphertext;
        byte[] sharedSecret;
        try {
            KEM kem = KEM.getInstance(KEY_TYPE, provider);
            KEM.Encapsulated encapsulated = kem.newEncapsulator(publicKey).encapsulate();
            kemCiphertext = encapsulated.encapsulation();
            SecretKey secret = encapsulated.key();
            sharedSecret = secret.getEncoded();
        } catch (InvalidKeyException | NoSuchAlgorithmException e) {
            throw new CryptoException("ML-KEM encapsulation failed", e);
        }

        byte[] salt = randomBytes(SALT_BYTES);
        byte[] iv = randomBytes(IV_BYTES);
        byte[] aesKey = null;
        try {
            aesKey = deriveAesKey(sharedSecret, salt, payloadAlgorithm);
            Cipher cipher = Cipher.getInstance(AES_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(aesKey, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
            cipher.updateAAD(buildAad(payloadAlgorithm, kemCiphertext, salt, iv, aadValue));
            byte[] ciphertext = cipher.doFinal(plaintext);

            return new EncryptedPayload(
                    PAYLOAD_VERSION,
                    payloadAlgorithm,
                    encode(kemCiphertext),
                    encode(salt),
                    encode(iv),
                    encode(ciphertext),
                    aadValue
            );
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Hybrid encryption failed", e);
        } finally {
            Arrays.fill(sharedSecret, (byte) 0);
            if (aesKey != null) {
                Arrays.fill(aesKey, (byte) 0);
            }
        }
    }

    /**
     * Decrypts a payload produced by {@link #encrypt(PublicKey, byte[], String)}.
     *
     * @throws CryptoException if the payload is malformed, tampered with, or was
     *                         encrypted for a different key
     */
    public byte[] decrypt(PrivateKey privateKey, EncryptedPayload payload) {
        Objects.requireNonNull(privateKey, "privateKey");
        if (payload == null) {
            throw new CryptoException("Encrypted payload must not be null");
        }
        if (payload.version() != PAYLOAD_VERSION) {
            throw new CryptoException("Unsupported payload version: " + payload.version());
        }

        String payloadAlgorithm = payload.algorithm();
        String kemAlgorithm = parseKemAlgorithm(payloadAlgorithm);
        String keyAlgorithm = algorithmOf(privateKey);
        if (!keyAlgorithm.equals(kemAlgorithm)) {
            throw new CryptoException("Key algorithm " + keyAlgorithm + " does not match payload algorithm " + kemAlgorithm);
        }

        byte[] kemCiphertext = decode(payload.kemCiphertext(), "kemCiphertext");
        byte[] salt = decode(payload.salt(), "salt");
        byte[] iv = decode(payload.iv(), "iv");
        byte[] ciphertext = decode(payload.ciphertext(), "ciphertext");
        if (salt.length != SALT_BYTES) {
            throw new CryptoException("Invalid salt length: expected " + SALT_BYTES + " bytes, got " + salt.length);
        }
        if (iv.length != IV_BYTES) {
            throw new CryptoException("Invalid IV length: expected " + IV_BYTES + " bytes, got " + iv.length);
        }
        if (ciphertext.length < GCM_TAG_BYTES) {
            throw new CryptoException("Invalid ciphertext length");
        }
        String aadValue = payload.aad() == null ? "" : payload.aad();

        byte[] sharedSecret;
        try {
            KEM kem = KEM.getInstance(KEY_TYPE, provider);
            KEM.Decapsulator decapsulator = kem.newDecapsulator(privateKey);
            if (kemCiphertext.length != decapsulator.encapsulationSize()) {
                throw new CryptoException("Malformed ML-KEM ciphertext length: expected "
                        + decapsulator.encapsulationSize() + " bytes, got " + kemCiphertext.length);
            }
            sharedSecret = decapsulator.decapsulate(kemCiphertext).getEncoded();
        } catch (InvalidKeyException | NoSuchAlgorithmException | DecapsulateException e) {
            throw new CryptoException("ML-KEM decapsulation failed", e);
        }

        byte[] aesKey = null;
        try {
            aesKey = deriveAesKey(sharedSecret, salt, payloadAlgorithm);
            Cipher cipher = Cipher.getInstance(AES_TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(aesKey, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
            cipher.updateAAD(buildAad(payloadAlgorithm, kemCiphertext, salt, iv, aadValue));
            return cipher.doFinal(ciphertext);
        } catch (AEADBadTagException e) {
            // Do not leak whether the key, AAD or ciphertext was wrong.
            throw new CryptoException("Decryption failed: authentication tag mismatch (wrong key or tampered payload)");
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Hybrid decryption failed", e);
        } finally {
            Arrays.fill(sharedSecret, (byte) 0);
            if (aesKey != null) {
                Arrays.fill(aesKey, (byte) 0);
            }
        }
    }

    /** Decodes a Base64 X.509 SubjectPublicKeyInfo into an ML-KEM public key. */
    public PublicKey decodePublicKey(String base64) {
        byte[] der = decode(base64, "publicKey");
        try {
            return KeyFactory.getInstance(KEY_TYPE, provider).generatePublic(new X509EncodedKeySpec(der));
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Invalid ML-KEM public key (expected Base64 X.509 SubjectPublicKeyInfo)", e);
        }
    }

    /** Decodes a Base64 PKCS#8 PrivateKeyInfo into an ML-KEM private key. */
    public PrivateKey decodePrivateKey(String base64) {
        byte[] der = decode(base64, "privateKey");
        try {
            return KeyFactory.getInstance(KEY_TYPE, provider).generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Invalid ML-KEM private key (expected Base64 PKCS#8 PrivateKeyInfo)", e);
        }
    }

    /** Returns the canonical ML-KEM algorithm name of a key, e.g. {@code ML-KEM-768}. */
    public String algorithmOf(Key key) {
        if (key instanceof MLKEMKey mlkemKey) {
            return mlkemKey.getParameterSpec().getName();
        }
        throw new CryptoException("Unsupported key: expected an ML-KEM key");
    }

    public static String encode(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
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

    private static byte[] randomBytes(int length) {
        byte[] bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    private static byte[] deriveAesKey(byte[] sharedSecret, byte[] salt, String payloadAlgorithm) {
        byte[] info = ("pq-hybrid-v1|" + payloadAlgorithm).getBytes(StandardCharsets.US_ASCII);
        HKDFBytesGenerator hkdf = new HKDFBytesGenerator(new SHA256Digest());
        hkdf.init(new HKDFParameters(sharedSecret, salt, info));
        byte[] key = new byte[AES_KEY_BYTES];
        hkdf.generateBytes(key, 0, key.length);
        return key;
    }

    /**
     * Length-prefixed encoding of all authenticated fields. Length prefixes make the
     * binding unambiguous regardless of field contents.
     */
    private static byte[] buildAad(String payloadAlgorithm, byte[] kemCiphertext, byte[] salt, byte[] iv, String aad) {
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(buffer);
            writeField(out, payloadAlgorithm.getBytes(StandardCharsets.US_ASCII));
            writeField(out, kemCiphertext);
            writeField(out, salt);
            writeField(out, iv);
            writeField(out, aad.getBytes(StandardCharsets.UTF_8));
            out.flush();
            return buffer.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void writeField(DataOutputStream out, byte[] value) throws IOException {
        out.writeInt(value.length);
        out.write(value);
    }

    private static String payloadAlgorithm(String kemAlgorithm) {
        return kemAlgorithm + PAYLOAD_ALGORITHM_SUFFIX;
    }

    private static String parseKemAlgorithm(String payloadAlgorithm) {
        if (payloadAlgorithm == null || !payloadAlgorithm.endsWith(PAYLOAD_ALGORITHM_SUFFIX)) {
            throw new CryptoException("Unsupported payload algorithm: " + payloadAlgorithm);
        }
        String kemAlgorithm = payloadAlgorithm.substring(0, payloadAlgorithm.length() - PAYLOAD_ALGORITHM_SUFFIX.length());
        if (!SUPPORTED_ALGORITHMS.contains(kemAlgorithm)) {
            throw new CryptoException("Unsupported payload algorithm: " + payloadAlgorithm);
        }
        return kemAlgorithm;
    }

    private static String normalizeAlgorithm(String algorithm) {
        if (algorithm == null || algorithm.isBlank()) {
            return DEFAULT_ALGORITHM;
        }
        String normalized = algorithm.trim().toUpperCase(Locale.ROOT);
        if (!SUPPORTED_ALGORITHMS.contains(normalized)) {
            throw new CryptoException("Unsupported ML-KEM algorithm '" + algorithm + "'. Supported: " + SUPPORTED_ALGORITHMS);
        }
        return normalized;
    }

    private static MLKEMParameterSpec parameterSpec(String algorithm) {
        return switch (algorithm) {
            case "ML-KEM-512" -> MLKEMParameterSpec.ml_kem_512;
            case "ML-KEM-768" -> MLKEMParameterSpec.ml_kem_768;
            case "ML-KEM-1024" -> MLKEMParameterSpec.ml_kem_1024;
            default -> throw new CryptoException("Unsupported ML-KEM algorithm: " + algorithm);
        };
    }
}
