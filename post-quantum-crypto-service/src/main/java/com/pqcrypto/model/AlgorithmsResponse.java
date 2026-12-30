package com.pqcrypto.model;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Supported post-quantum schemes and parameter sets")
public record AlgorithmsResponse(
        @Schema(description = "Key encapsulation mechanism family", example = "ML-KEM")
        String kem,

        @Schema(description = "Supported ML-KEM parameter sets",
                example = """
                        ["ML-KEM-512","ML-KEM-768","ML-KEM-1024"]
                        """)
        List<String> kemAlgorithms,

        @Schema(description = "Hybrid encryption scheme", example = "ML-KEM + HKDF-SHA256 + AES-256-GCM")
        String encryptionScheme,

        @Schema(description = "Format of the payload algorithm field",
                example = "ML-KEM-{512,768,1024}/AES-256-GCM/HKDF-SHA256")
        String payloadAlgorithmFormat,

        @Schema(description = "Current payload envelope version", example = "1")
        int payloadVersion,

        @Schema(description = "Signature family", example = "ML-DSA")
        String signature,

        @Schema(description = "Supported ML-DSA parameter sets",
                example = """
                        ["ML-DSA-44","ML-DSA-65","ML-DSA-87"]
                        """)
        List<String> signatureAlgorithms,

        @Schema(description = "Key derivation function", example = "HKDF-SHA256")
        String kdf,

        @Schema(description = "Authenticated encryption algorithm", example = "AES-256-GCM")
        String aead) {
}
