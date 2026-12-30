package com.pqcrypto.controller;

import com.pqcrypto.model.AlgorithmsResponse;
import com.pqcrypto.model.ApiError;
import com.pqcrypto.model.DecryptRequest;
import com.pqcrypto.model.DecryptResponse;
import com.pqcrypto.model.EncryptRequest;
import com.pqcrypto.model.EncryptedPayload;
import com.pqcrypto.model.GenerateKeyRequest;
import com.pqcrypto.model.GeneratedKeyResponse;
import com.pqcrypto.model.KeyResponse;
import com.pqcrypto.model.SignRequest;
import com.pqcrypto.model.SignatureResponse;
import com.pqcrypto.model.VerifyRequest;
import com.pqcrypto.model.VerifyResponse;
import com.pqcrypto.service.CryptoException;
import com.pqcrypto.service.KeyRegistryService;
import com.pqcrypto.service.MlDsaSignatureService;
import com.pqcrypto.service.PqHybridEncryptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Base64;

@RestController
@RequestMapping("/api/pq")
public class PqCryptoController {

    private static final String JSON = "application/json";

    private final KeyRegistryService keyRegistry;
    private final PqHybridEncryptionService encryptionService;
    private final MlDsaSignatureService signatureService;

    public PqCryptoController(KeyRegistryService keyRegistry,
                              PqHybridEncryptionService encryptionService,
                              MlDsaSignatureService signatureService) {
        this.keyRegistry = keyRegistry;
        this.encryptionService = encryptionService;
        this.signatureService = signatureService;
    }

    @Operation(
            operationId = "getAlgorithms",
            tags = "Metadata",
            summary = "List supported post-quantum algorithms",
            description = "Returns the supported ML-KEM / ML-DSA parameter sets, the hybrid encryption scheme, "
                    + "the KDF/AEAD pair and the current payload format version."
    )
    @ApiResponse(responseCode = "200", description = "Scheme description")
    @GetMapping("/algorithms")
    public AlgorithmsResponse algorithms() {
        return new AlgorithmsResponse(
                PqHybridEncryptionService.KEY_TYPE,
                PqHybridEncryptionService.SUPPORTED_ALGORITHMS,
                PqHybridEncryptionService.HYBRID_SCHEME,
                "ML-KEM-{512,768,1024}/AES-256-GCM/HKDF-SHA256",
                PqHybridEncryptionService.PAYLOAD_VERSION,
                MlDsaSignatureService.KEY_TYPE,
                MlDsaSignatureService.SUPPORTED_ALGORITHMS,
                PqHybridEncryptionService.KDF,
                PqHybridEncryptionService.AEAD
        );
    }

    @Operation(
            operationId = "generateKey",
            tags = "Keys",
            summary = "Generate a post-quantum key pair",
            description = "Generates an ML-KEM (encryption) or ML-DSA (signature) key pair and stores it in the "
                    + "in-memory registry under a new keyId. The private key is returned only in this response. "
                    + "An empty body defaults to type ML-KEM with algorithm ML-KEM-768."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Key pair generated"),
            @ApiResponse(responseCode = "400", description = "Unsupported key type or algorithm",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    })
    @PostMapping("/keys")
    @ResponseStatus(HttpStatus.CREATED)
    public GeneratedKeyResponse generateKey(@Valid @RequestBody(required = false) GenerateKeyRequest request) {
        return request == null
                ? keyRegistry.generate(null, null)
                : keyRegistry.generate(request.type(), request.algorithm());
    }

    @Operation(
            operationId = "getKey",
            tags = "Keys",
            summary = "Get public metadata of a stored key",
            description = "Returns keyId, type, algorithm, creation time and the Base64 X.509 public key. "
                    + "The private key is never returned."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Public key metadata"),
            @ApiResponse(responseCode = "404", description = "Unknown keyId",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    })
    @GetMapping("/keys/{keyId}")
    public KeyResponse getKey(
            @Parameter(description = "Key id returned by POST /api/pq/keys", example = "fda8508e-6125-40ae-935e-e43923187a94")
            @PathVariable String keyId) {
        return keyRegistry.get(keyId);
    }

    @Operation(
            operationId = "deleteKey",
            tags = "Keys",
            summary = "Delete a stored key pair",
            description = "Removes the key pair from the in-memory registry. Data encrypted for a deleted key can no "
                    + "longer be decrypted via keyId."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Key deleted"),
            @ApiResponse(responseCode = "404", description = "Unknown keyId",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    })
    @DeleteMapping("/keys/{keyId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteKey(
            @Parameter(description = "Key id returned by POST /api/pq/keys", example = "fda8508e-6125-40ae-935e-e43923187a94")
            @PathVariable String keyId) {
        keyRegistry.delete(keyId);
    }

    @Operation(
            operationId = "encrypt",
            tags = "Encryption",
            summary = "Encrypt data with post-quantum hybrid encryption",
            description = """
                    Encapsulates a fresh shared secret with the recipient's ML-KEM public key, derives a 256-bit AES key
                    via HKDF-SHA256 (fresh random salt) and encrypts the UTF-8 plaintext with AES-256-GCM (fresh random IV).
                    The algorithm id, KEM ciphertext, salt, IV and AAD are bound into the GCM additional authenticated data,
                    so any modification of the returned payload is detected at decryption time.

                    Provide either `keyId` (a stored ML-KEM key) or `publicKey` (Base64 X.509 SubjectPublicKeyInfo).
                    `keyId` takes precedence when both are present."""
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Encrypted payload (self-describing envelope)"),
            @ApiResponse(responseCode = "400", description = "Validation error, missing key material, invalid key or unsupported algorithm",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Unknown keyId",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    })
    @PostMapping("/encrypt")
    public EncryptedPayload encrypt(@Valid @RequestBody EncryptRequest request) {
        PublicKey publicKey = keyRegistry.resolveKemPublicKey(request.keyId(), request.publicKey());
        byte[] plaintext = request.plaintext().getBytes(StandardCharsets.UTF_8);
        return encryptionService.encrypt(publicKey, plaintext, request.aad());
    }

    @Operation(
            operationId = "decrypt",
            tags = "Encryption",
            summary = "Decrypt a post-quantum hybrid payload",
            description = """
                    Decapsulates the ML-KEM ciphertext with the recipient's private key, re-derives the AES key with
                    HKDF-SHA256 and decrypts/authenticates with AES-256-GCM. The ciphertext, tag, IV, salt, KEM
                    ciphertext, algorithm id, version and AAD must all match the values produced at encryption time.

                    Provide either `keyId` (a stored ML-KEM key) or `privateKey` (Base64 PKCS#8 PrivateKeyInfo).
                    `keyId` takes precedence when both are present."""
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Decrypted UTF-8 plaintext"),
            @ApiResponse(responseCode = "400", description = "Malformed payload, authentication tag mismatch (wrong key or tampered data) or validation error",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Unknown keyId",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    })
    @PostMapping("/decrypt")
    public DecryptResponse decrypt(@Valid @RequestBody DecryptRequest request) {
        PrivateKey privateKey = keyRegistry.resolveKemPrivateKey(request.keyId(), request.privateKey());
        byte[] plaintext = encryptionService.decrypt(privateKey, request.payload());
        return new DecryptResponse(
                new String(plaintext, StandardCharsets.UTF_8),
                request.payload().algorithm(),
                blankToNull(request.keyId())
        );
    }

    @Operation(
            operationId = "sign",
            tags = "Signatures",
            summary = "Sign a message with ML-DSA",
            description = """
                    Signs the UTF-8 message with ML-DSA (FIPS 204) and returns the Base64 signature. The algorithm
                    (ML-DSA-44/65/87) is determined by the key. Provide either `keyId` (a stored ML-DSA key) or
                    `privateKey` (Base64 PKCS#8 PrivateKeyInfo)."""
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Signature produced"),
            @ApiResponse(responseCode = "400", description = "Validation error, missing key material or invalid key",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Unknown keyId",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    })
    @PostMapping("/sign")
    public SignatureResponse sign(@Valid @RequestBody SignRequest request) {
        PrivateKey privateKey = keyRegistry.resolveDsaPrivateKey(request.keyId(), request.privateKey());
        byte[] signature = signatureService.sign(privateKey, request.message().getBytes(StandardCharsets.UTF_8));
        return new SignatureResponse(
                signatureService.algorithmOf(privateKey),
                Base64.getEncoder().encodeToString(signature),
                blankToNull(request.keyId())
        );
    }

    @Operation(
            operationId = "verify",
            tags = "Signatures",
            summary = "Verify an ML-DSA signature",
            description = """
                    Verifies a Base64 ML-DSA signature over the UTF-8 message. Returns `valid=false` for a
                    well-formed but incorrect signature or message; provide either `keyId` (a stored ML-DSA key)
                    or `publicKey` (Base64 X.509 SubjectPublicKeyInfo)."""
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Verification result"),
            @ApiResponse(responseCode = "400", description = "Validation error, missing key material, invalid key or invalid Base64 signature",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Unknown keyId",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    })
    @PostMapping("/verify")
    public VerifyResponse verify(@Valid @RequestBody VerifyRequest request) {
        PublicKey publicKey = keyRegistry.resolveDsaPublicKey(request.keyId(), request.publicKey());
        byte[] signature = decodeBase64(request.signature());
        boolean valid = signatureService.verify(publicKey, request.message().getBytes(StandardCharsets.UTF_8), signature);
        return new VerifyResponse(valid, signatureService.algorithmOf(publicKey), blankToNull(request.keyId()));
    }

    private static byte[] decodeBase64(String value) {
        try {
            return Base64.getDecoder().decode(value);
        } catch (IllegalArgumentException e) {
            throw new CryptoException("Field 'signature' is not valid Base64", e);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
