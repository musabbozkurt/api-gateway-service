package com.mb.notificationservice.util;

import com.mb.notificationservice.exception.BaseException;
import com.mb.notificationservice.exception.NotificationErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static com.mb.notificationservice.util.Base64TestUtils.encode;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class Base64UtilsTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   \n\t"})
    void decodeToUtf8_ShouldReturnInputUnchanged_WhenBlank(String value) {
        // Arrange
        // Act
        String result = Base64Utils.decodeToUtf8(value);

        // Assertions
        assertEquals(value, result);
    }

    @Test
    void decodeToUtf8_ShouldDecode_WhenValidBase64() {
        // Arrange
        String encoded = encode("<p>Hello {{name}}</p>");

        // Act
        String result = Base64Utils.decodeToUtf8(encoded);

        // Assertions
        assertEquals("<p>Hello {{name}}</p>", result);
    }

    @Test
    void decodeToUtf8_ShouldPreserveUnicode_WhenMultiByteCharacters() {
        // Arrange
        String html = "<p>Merhaba şğüöç İ 😀</p>";

        // Act
        String result = Base64Utils.decodeToUtf8(encode(html));

        // Assertions
        assertEquals(html, result);
    }

    @Test
    void decodeToUtf8_ShouldTrim_WhenSurroundedByWhitespace() {
        // Arrange
        String encoded = "  " + encode("abc") + "\n";

        // Act
        String result = Base64Utils.decodeToUtf8(encoded);

        // Assertions
        assertEquals("abc", result);
    }

    @Test
    void decodeToUtf8_ShouldAccept_WhenLineWrappedWithCrLfOrLf() {
        // Arrange
        String html = "<div>" + "x".repeat(10_000) + "</div>";
        String wrapped = Base64.getMimeEncoder(76, "\r\n".getBytes(StandardCharsets.UTF_8)).encodeToString(html.getBytes(StandardCharsets.UTF_8));

        // Act
        String crLfResult = Base64Utils.decodeToUtf8(wrapped);
        String lfResult = Base64Utils.decodeToUtf8(wrapped.replace("\r\n", "\n"));

        // Assertions
        assertEquals(html, crLfResult);
        assertEquals(html, lfResult);
    }

    @Test
    void decodeToUtf8_ShouldAccept_WhenOnlyLfInsideValue() {
        // Arrange
        String encoded = encode("hello world");
        String withLf = encoded.substring(0, 4) + "\n" + encoded.substring(4);

        // Act
        String result = Base64Utils.decodeToUtf8(withLf);

        // Assertions
        assertEquals("hello world", result);
    }

    @Test
    void decodeToUtf8_ShouldAccept_WhenOnlyCrInsideValue() {
        // Arrange
        String encoded = encode("hello world");
        String withCr = encoded.substring(0, 4) + "\r" + encoded.substring(4);

        // Act
        String result = Base64Utils.decodeToUtf8(withCr);

        // Assertions
        assertEquals("hello world", result);
    }

    @Test
    void decodeToUtf8_ShouldAccept_WhenMultipleMixedLineBreaksInsideValue() {
        // Arrange
        String encoded = encode("hello world, this is a template");
        String mixed = encoded.substring(0, 4) + "\r\n" + encoded.substring(4, 8) + "\n\n" + encoded.substring(8, 12) + "\r" + encoded.substring(12);

        // Act
        String result = Base64Utils.decodeToUtf8(mixed);

        // Assertions
        assertEquals("hello world, this is a template", result);
    }

    @Test
    void decodeToUtf8_ShouldThrow_WhenLineBreakedValueContainsIllegalCharacter() {
        // Arrange
        String encoded = encode("hello world");
        String invalid = encoded.substring(0, 4) + "\r\n$" + encoded.substring(4);

        // Act
        BaseException ex = assertThrows(BaseException.class, () -> Base64Utils.decodeToUtf8(invalid));

        // Assertions
        assertEquals(NotificationErrorCode.INVALID_BASE64, ex.getErrorCode());
    }

    @Test
    void decodeToUtf8_ShouldThrow_WhenStrippedValueDecodesToInvalidUtf8() {
        // Act
        BaseException ex = assertThrows(BaseException.class, () -> Base64Utils.decodeToUtf8("ab\ncd\r"));

        // Assertions
        assertEquals(NotificationErrorCode.INVALID_BASE64, ex.getErrorCode());
    }

    @Test
    void decodeToUtf8_ShouldAccept_WhenAtMaxDecodedSize() {
        // Arrange
        String encoded = encode("a".repeat(Base64Utils.MAX_DECODED_BYTES));

        // Act
        String result = Base64Utils.decodeToUtf8(encoded);

        // Assertions
        assertEquals(Base64Utils.MAX_DECODED_BYTES, result.length());
    }

    @Test
    void decodeToUtf8_ShouldThrow_WhenDecodedSizeExceedsLimit() {
        // Arrange
        String encoded = encode("a".repeat(Base64Utils.MAX_DECODED_BYTES + 1));

        // Act
        BaseException ex = assertThrows(BaseException.class, () -> Base64Utils.decodeToUtf8(encoded));

        // Assertions
        assertEquals(NotificationErrorCode.INVALID_BASE64, ex.getErrorCode());
    }

    @Test
    void decodeToUtf8_ShouldThrow_WhenEncodedLengthExceedsLimit() {
        // Arrange
        String encoded = "A".repeat(Base64Utils.MAX_ENCODED_LENGTH + 1);

        // Act
        BaseException ex = assertThrows(BaseException.class, () -> Base64Utils.decodeToUtf8(encoded));

        // Assertions
        assertEquals(NotificationErrorCode.INVALID_BASE64, ex.getErrorCode());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "<p>Not base64</p>",
            "Hello World",
            "abc$def==",
            "YWJj ZGVm",
            "YWJj=ZGVm",
            "YWJjZ===",
            "YWJj\u0000ZGVm"
    })
    void decodeToUtf8_ShouldThrow_WhenNotStrictBase64(String value) {
        // Arrange
        // Act
        BaseException ex = assertThrows(BaseException.class, () -> Base64Utils.decodeToUtf8(value));

        // Assertions
        assertEquals(NotificationErrorCode.INVALID_BASE64, ex.getErrorCode());
    }

    @Test
    void decodeToUtf8_ShouldThrow_WhenUrlSafeAlphabetUsed() {
        // Arrange
        String urlSafe = Base64.getUrlEncoder().encodeToString(new byte[]{(byte) 0xfb, (byte) 0xff, (byte) 0xfe});

        // Act
        BaseException ex = assertThrows(BaseException.class, () -> Base64Utils.decodeToUtf8(urlSafe));

        // Assertions
        assertEquals(NotificationErrorCode.INVALID_BASE64, ex.getErrorCode());
    }

    @ParameterizedTest
    @ValueSource(strings = {"wyg=", "//79"})
    void decodeToUtf8_ShouldThrow_WhenBytesAreNotValidUtf8(String invalidUtf8Base64) {
        // Arrange
        // Act
        BaseException ex = assertThrows(BaseException.class, () -> Base64Utils.decodeToUtf8(invalidUtf8Base64));

        // Assertions
        assertEquals(NotificationErrorCode.INVALID_BASE64, ex.getErrorCode());
    }

    @Test
    void decodeToUtf8_ShouldNotLeakPayload_WhenExceptionThrown() {
        // Arrange
        // Act
        BaseException ex = assertThrows(BaseException.class, () -> Base64Utils.decodeToUtf8("secret-payload!"));

        // Assertions
        assertFalse(String.valueOf(ex.getMessage()).contains("secret-payload"));
    }
}
