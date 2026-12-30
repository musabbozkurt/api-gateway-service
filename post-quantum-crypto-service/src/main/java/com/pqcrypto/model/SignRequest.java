package com.pqcrypto.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * Sign a message with either a stored ML-DSA key ({@code keyId}) or a raw
 * Base64 PKCS#8 ML-DSA private key ({@code privateKey}).
 */
@Schema(description = "ML-DSA signing request. Supply either keyId or privateKey.")
public record SignRequest(
        @Schema(description = "Id of a stored ML-DSA key pair. Takes precedence over privateKey.",
                example = "43d56a5d-5287-48cd-909c-4044160c09f9", nullable = true)
        String keyId,

        @Schema(description = "Base64 PKCS#8 PrivateKeyInfo of an ML-DSA private key, for stateless use.",
                example = "MIIKvgIBADALBglghkgBZQMEBBQEggqH...", nullable = true)
        String privateKey,

        @NotBlank(message = "message must not be blank")
        @Schema(description = "UTF-8 message to sign", example = "I authorize this transfer",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String message
) {
}
