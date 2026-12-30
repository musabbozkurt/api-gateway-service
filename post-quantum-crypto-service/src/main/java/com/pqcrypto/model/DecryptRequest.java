package com.pqcrypto.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.Valid;

/**
 * Decrypt with either a stored key ({@code keyId}) or a raw Base64 PKCS#8
 * ML-KEM private key ({@code privateKey}). {@code keyId} takes precedence.
 */
@Schema(description = "Decryption request. Supply either keyId or privateKey, plus the payload returned by /encrypt.")
public record DecryptRequest(
        @Schema(description = "Id of a stored ML-KEM key pair. Takes precedence over privateKey.", example = "fda8508e-6125-40ae-935e-e43923187a94", nullable = true)
        String keyId,

        @Schema(description = "Base64 PKCS#8 PrivateKeyInfo of the recipient's ML-KEM private key, for stateless use.", example = "MIIKvgIBADALBglghkgBZQMEBAIEggqH...", nullable = true)
        String privateKey,

        @Valid
        @NotNull(message = "payload must not be null")
        @Schema(description = "Encrypted payload exactly as returned by /encrypt", requiredMode = Schema.RequiredMode.REQUIRED)
        EncryptedPayload payload) {
}
