package com.pqcrypto.model;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Returned once at key creation time. The private key is never returned again by the API.
 *
 * @param publicKey  X.509 SubjectPublicKeyInfo, Base64
 * @param privateKey PKCS#8 PrivateKeyInfo, Base64
 */
@Schema(description = "Newly generated key pair. The private key is returned only in this response.")
public record GeneratedKeyResponse(
        @Schema(description = "Opaque id used as keyId in later requests",
                example = "fda8508e-6125-40ae-935e-e43923187a94")
        String keyId,

        @Schema(description = "Key type: ML-KEM or ML-DSA", example = "ML-KEM")
        String type,

        @Schema(description = "Concrete parameter set", example = "ML-KEM-768")
        String algorithm,

        @Schema(description = "Base64 X.509 SubjectPublicKeyInfo (ML-KEM public keys are 800, 1184 or 1568 bytes; ML-DSA keys 1312, 1952 or 2592 bytes)",
                example = "MIIEsjALBglghkgBZQMEBAIDggShAOu2Jadzfmlx...")
        String publicKey,

        @Schema(description = "Base64 PKCS#8 PrivateKeyInfo. Keep secret; use as privateKey for stateless decrypt/sign.",
                example = "MIIKvgIBADALBglghkgBZQMEBAIEggqH...")
        String privateKey,

        @Schema(description = "Creation time (ISO-8601, UTC)", example = "2026-12-29T19:32:51.457963700Z")
        String createdAt
) {
}
