package com.pqcrypto.model;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "ML-DSA verification result")
public record VerifyResponse(
        @Schema(description = "true if the signature is valid for the message and key", example = "true")
        boolean valid,

        @Schema(description = "ML-DSA parameter set of the verification key", example = "ML-DSA-65")
        String algorithm,

        @Schema(description = "keyId used for verification, or null when a raw publicKey was supplied",
                example = "43d56a5d-5287-48cd-909c-4044160c09f9", nullable = true)
        String keyId
) {
}
