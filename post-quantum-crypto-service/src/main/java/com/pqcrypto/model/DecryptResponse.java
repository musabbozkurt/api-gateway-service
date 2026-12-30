package com.pqcrypto.model;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Decryption result")
public record DecryptResponse(
        @Schema(description = "Decrypted UTF-8 plaintext", example = "Hello from the post-quantum world!")
        String plaintext,

        @Schema(description = "Hybrid scheme the payload was encrypted with",
                example = "ML-KEM-768/AES-256-GCM/HKDF-SHA256")
        String algorithm,

        @Schema(description = "keyId used for decryption, or null when a raw privateKey was supplied",
                example = "fda8508e-6125-40ae-935e-e43923187a94", nullable = true)
        String keyId
) {
}
