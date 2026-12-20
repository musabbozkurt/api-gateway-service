package com.mb.notificationservice.api.request;

import com.mb.notificationservice.exception.BaseException;
import com.mb.notificationservice.exception.NotificationErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.ObjectMapper;

import static com.mb.notificationservice.util.Base64TestUtils.encode;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NotificationTemplateRequestTest {

    @Test
    void setBody_ShouldDecodeBase64_WhenValid() {
        // Arrange
        NotificationTemplateRequest request = new NotificationTemplateRequest();

        // Act
        request.setBody(encode("<p>Hello {{name}}</p>"));

        // Assertions
        assertEquals("<p>Hello {{name}}</p>", request.getBody());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   \n\t"})
    void setBody_ShouldKeepValueAsIs_WhenBlank(String body) {
        // Arrange
        NotificationTemplateRequest request = new NotificationTemplateRequest();

        // Act
        request.setBody(body);

        // Assertions
        assertEquals(body, request.getBody());
    }

    @Test
    void setBody_ShouldThrowInvalidBase64_WhenNotBase64() {
        // Arrange
        NotificationTemplateRequest request = new NotificationTemplateRequest();

        // Act
        BaseException ex = assertThrows(BaseException.class, () -> request.setBody("<p>plain html</p>"));

        // Assertions
        assertEquals(NotificationErrorCode.INVALID_BASE64, ex.getErrorCode());
        assertNull(request.getBody());
    }

    @Test
    void deserialize_ShouldDecodeBody_WhenJsonContainsBase64() {
        // Arrange
        String json = "{\"code\":\"C\",\"body\":\"" + encode("<b>hi</b>") + "\"}";

        // Act
        NotificationTemplateRequest request = new ObjectMapper().readValue(json, NotificationTemplateRequest.class);

        // Assertions
        assertEquals("<b>hi</b>", request.getBody());
    }
}
