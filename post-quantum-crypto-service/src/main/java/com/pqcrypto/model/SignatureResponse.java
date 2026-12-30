package com.pqcrypto.model;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * @param algorithm e.g. {@code ML-DSA-65}
 * @param signature Base64 encoded ML-DSA signature
 */
@Schema(description = "ML-DSA signature")
public record SignatureResponse(
        @Schema(description = "ML-DSA parameter set of the signing key", example = "ML-DSA-65")
        String algorithm,

        @Schema(description = "Base64 encoded signature (2420, 3309 or 4627 bytes for ML-DSA-44/65/87)",
                example = "vJ8kZ2hYc3...")
        String signature,

        @Schema(description = "keyId used for signing, or null when a raw privateKey was supplied",
                example = "43d56a5d-5287-48cd-909c-4044160c09f9", nullable = true)
        String keyId
) {
}
