package com.pqcrypto.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * Verify a signature with either a stored ML-DSA key ({@code keyId}) or a raw
 * Base64 X.509 ML-DSA public key ({@code publicKey}).
 */
@Schema(description = "ML-DSA verification request. Supply either keyId or publicKey.")
public record VerifyRequest(
        @Schema(description = "Id of a stored ML-DSA key pair. Takes precedence over publicKey.",
                example = "43d56a5d-5287-48cd-909c-4044160c09f9", nullable = true)
        String keyId,

        @Schema(description = "Base64 X.509 SubjectPublicKeyInfo of an ML-DSA public key, for stateless use.",
                example = "MIIFsjALBglghkgBZQMEBBUDggShAOu2Jadzfmlx...", nullable = true)
        String publicKey,

        @NotBlank(message = "message must not be blank")
        @Schema(description = "UTF-8 message that was signed", example = "I authorize this transfer",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String message,

        @NotBlank(message = "signature must not be blank")
        @Schema(description = "Base64 signature returned by /sign", example = "vJ8kZ2hYc3...",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String signature
) {
}
