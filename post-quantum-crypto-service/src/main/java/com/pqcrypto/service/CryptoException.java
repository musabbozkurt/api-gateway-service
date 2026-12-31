package com.pqcrypto.service;

/**
 * Raised for invalid keys, malformed payloads and authentication failures.
 * Mapped to HTTP 400 by {@code GlobalExceptionHandler}.
 */
public class CryptoException extends RuntimeException {

    public CryptoException(String message) {
        super(message);
    }

    public CryptoException(String message, Throwable cause) {
        super(message, cause);
    }
}
