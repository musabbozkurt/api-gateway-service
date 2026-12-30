package com.pqcrypto.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * Encrypt with either a stored key ({@code keyId}) or a raw Base64 X.509
 * ML-KEM public key ({@code publicKey}). {@code keyId} takes precedence.
 *
 * @param aad optional additional authenticated data (not encrypted, but integrity protected)
 */
@Schema(description = "Encryption request. Supply either keyId or publicKey.")
public record EncryptRequest(
        @Schema(description = "Id of a stored ML-KEM key pair (from POST /api/pq/keys). Takes precedence over publicKey.",
                example = "fda8508e-6125-40ae-935e-e43923187a94", nullable = true)
        String keyId,

        @Schema(description = "Base64 X.509 SubjectPublicKeyInfo of an ML-KEM public key, for stateless use.",
                example = "MIIEsjALBglghkgBZQMEBAIDggShAOu2Jadzfmlx...", nullable = true)
        String publicKey,

        @NotBlank(message = "plaintext must not be blank")
        @Schema(description = "UTF-8 plaintext to encrypt", example = "Hello from the post-quantum world!", requiredMode = Schema.RequiredMode.REQUIRED)
        String plaintext,

        @Schema(description = "Optional additional authenticated data: not encrypted, but integrity protected "
                + "(changing it makes decryption fail)", example = "order-42", nullable = true)
        String aad
) {
}
