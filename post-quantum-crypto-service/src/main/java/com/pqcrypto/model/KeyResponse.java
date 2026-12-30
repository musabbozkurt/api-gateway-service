package com.pqcrypto.model;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Public metadata for a stored key. Deliberately does not expose the private key.
 */
@Schema(description = "Public metadata of a stored key (no private key).")
public record KeyResponse(
        @Schema(description = "Opaque key id", example = "fda8508e-6125-40ae-935e-e43923187a94")
        String keyId,

        @Schema(description = "Key type: ML-KEM or ML-DSA", example = "ML-KEM")
        String type,

        @Schema(description = "Concrete parameter set", example = "ML-KEM-768")
        String algorithm,

        @Schema(description = "Base64 X.509 SubjectPublicKeyInfo", example = "MIIEsjALBglghkgBZQMEBAIDggShAOu2Jadzfmlx...")
        String publicKey,

        @Schema(description = "Creation time (ISO-8601, UTC)", example = "2026-12-29T19:32:51.457963700Z")
        String createdAt
) {
}
