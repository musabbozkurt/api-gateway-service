package com.pqcrypto.model;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * @param type      "ML-KEM" (encryption) or "ML-DSA" (signatures); defaults to "ML-KEM"
 * @param algorithm e.g. "ML-KEM-768" or "ML-DSA-65"; defaults per type when omitted
 */
@Schema(description = "Optional key generation parameters. Omit the body entirely to get an ML-KEM-768 key pair.")
public record GenerateKeyRequest(
        @Schema(description = "Key type: ML-KEM for encryption or ML-DSA for signatures. Defaults to ML-KEM.",
                allowableValues = {"ML-KEM", "ML-DSA"}, example = "ML-KEM", defaultValue = "ML-KEM")
        String type,

        @Schema(description = "Parameter set. Defaults to ML-KEM-768 for ML-KEM and ML-DSA-65 for ML-DSA.",
                allowableValues = {"ML-KEM-512", "ML-KEM-768", "ML-KEM-1024", "ML-DSA-44", "ML-DSA-65", "ML-DSA-87"},
                example = "ML-KEM-768")
        String algorithm
) {
}
