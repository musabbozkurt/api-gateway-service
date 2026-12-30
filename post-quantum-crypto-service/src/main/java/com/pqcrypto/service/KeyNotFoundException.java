package com.pqcrypto.service;

/**
 * Raised when a key id is not present in the in-memory key registry.
 * Mapped to HTTP 404 by {@code GlobalExceptionHandler}.
 */
public class KeyNotFoundException extends RuntimeException {

    public KeyNotFoundException(String keyId) {
        super("No key found for id '" + keyId + "'");
    }
}
