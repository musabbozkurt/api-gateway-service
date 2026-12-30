package com.pqcrypto.model;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Self-describing hybrid ciphertext produced by ML-KEM-768 encapsulation +
 * HKDF-SHA256 key derivation + AES-256-GCM authenticated encryption.
 *
 * <p>All binary fields are Base64 (standard alphabet, with padding).
 *
 * @param version       payload format version (currently {@code 1})
 * @param algorithm     e.g. {@code ML-KEM-768/AES-256-GCM/HKDF-SHA256}
 * @param kemCiphertext ML-KEM encapsulated key (1088 bytes for ML-KEM-768)
 * @param salt          random HKDF salt (32 bytes)
 * @param iv            random AES-GCM nonce (12 bytes)
 * @param ciphertext    AES-GCM ciphertext followed by the 16-byte authentication tag
 * @param aad           additional authenticated data bound to the ciphertext
 */
@Schema(description = "Self-describing post-quantum hybrid ciphertext envelope. All binary fields are Base64.")
public record EncryptedPayload(
        @Schema(description = "Payload format version (currently 1)", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        int version,

        @Schema(description = "Hybrid scheme identifier; bound into the GCM authenticated data",
                example = "ML-KEM-768/AES-256-GCM/HKDF-SHA256", requiredMode = Schema.RequiredMode.REQUIRED)
        String algorithm,

        @Schema(description = "Base64 ML-KEM encapsulation (768 bytes for ML-KEM-512, 1088 for ML-KEM-768, 1568 for ML-KEM-1024)",
                example = "9J0vV5wYp3...", requiredMode = Schema.RequiredMode.REQUIRED)
        String kemCiphertext,

        @Schema(description = "Base64 random 32-byte HKDF salt (truncated in this example)",
                example = "q83vEjRWeJCrze8SNFZ4kKvN7xI0VniQ...", requiredMode = Schema.RequiredMode.REQUIRED)
        String salt,

        @Schema(description = "Base64 random 12-byte AES-GCM nonce (truncated in this example)",
                example = "SXZJdkl2SXZJdkl2...", requiredMode = Schema.RequiredMode.REQUIRED)
        String iv,

        @Schema(description = "Base64 AES-256-GCM ciphertext followed by the 16-byte authentication tag (truncated in this example)",
                example = "q83vEjRWeJCrze8SNFZ4kKvN7xI0VniQ...", requiredMode = Schema.RequiredMode.REQUIRED)
        String ciphertext,

        @Schema(description = "Additional authenticated data bound to the ciphertext (empty string when none was supplied)",
                example = "order-42", requiredMode = Schema.RequiredMode.REQUIRED)
        String aad
) {
}
