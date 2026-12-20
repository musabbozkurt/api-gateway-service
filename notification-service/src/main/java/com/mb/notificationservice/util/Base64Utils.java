package com.mb.notificationservice.util;

import com.mb.notificationservice.exception.BaseException;
import com.mb.notificationservice.exception.NotificationErrorCode;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Base64Utils {

    public static final int MAX_DECODED_BYTES = 2 * 1024 * 1024;
    // Base64 expands 3 bytes to 4 chars; ~3% headroom for line-wrapped input
    public static final int MAX_ENCODED_LENGTH = (MAX_DECODED_BYTES + 2) / 3 * 4 * 103 / 100;

    /**
     * Strictly decodes a Base64 string into UTF-8 text. CR/LF line wrapping is tolerated;
     * any other illegal character, invalid UTF-8 or oversized input raises {@code invalid-base64}.
     * Blank input is returned unchanged so bean validation can report it.
     */
    public static String decodeToUtf8(String encoded) {
        if (StringUtils.isBlank(encoded)) {
            return encoded;
        }
        // Cheap length check first so oversized payloads are rejected before any allocation
        if (encoded.length() > MAX_ENCODED_LENGTH) {
            log.warn("Base64 value rejected: encoded length {} exceeds limit {}", encoded.length(), MAX_ENCODED_LENGTH);
            throw new BaseException(NotificationErrorCode.INVALID_BASE64);
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(stripLineBreaks(encoded.strip()));
            if (decoded.length > MAX_DECODED_BYTES) {
                log.warn("Base64 value rejected: decoded size {} exceeds limit {}", decoded.length, MAX_DECODED_BYTES);
                throw new BaseException(NotificationErrorCode.INVALID_BASE64);
            }
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(decoded))
                    .toString();
        } catch (IllegalArgumentException | CharacterCodingException e) {
            // Never log the payload or stack trace: input is untrusted and may be large
            log.warn("Base64 value rejected: invalid base64/UTF-8 ({})", e.getClass().getSimpleName());
            throw new BaseException(NotificationErrorCode.INVALID_BASE64);
        }
    }

    private static String stripLineBreaks(String value) {
        if (value.indexOf('\n') < 0 && value.indexOf('\r') < 0) {
            return value;
        }
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c != '\n' && c != '\r') {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
