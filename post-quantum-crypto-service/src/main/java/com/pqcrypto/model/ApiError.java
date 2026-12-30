package com.pqcrypto.model;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.Map;

@Schema(description = "JSON error response")
public record ApiError(
        @Schema(description = "Error time (ISO-8601, UTC)", example = "2026-12-29T19:32:51.457963700Z")
        Instant timestamp,

        @Schema(description = "HTTP status code", example = "400")
        int status,

        @Schema(description = "HTTP reason phrase", example = "Bad Request")
        String error,

        @Schema(description = "Human-readable error message",
                example = "Decryption failed: authentication tag mismatch (wrong key or tampered payload)")
        String message,

        @Schema(description = "Field-level validation errors, keyed by JSON field name; empty when not a validation failure",
                example = """
                        {"plaintext":"plaintext must not be blank"}
                        """)
        Map<String, String> fieldErrors) {

    public static ApiError of(int status, String error, String message) {
        return new ApiError(Instant.now(), status, error, message, Map.of());
    }

    public static ApiError validation(String message, Map<String, String> fieldErrors) {
        return new ApiError(Instant.now(), 400, "Bad Request", message, fieldErrors);
    }
}
