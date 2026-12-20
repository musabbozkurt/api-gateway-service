package com.mb.notificationservice.api.controller.swagger;

import com.mb.notificationservice.api.request.NotificationTemplateRequest;
import com.mb.notificationservice.api.response.ApiResponse;
import com.mb.notificationservice.api.response.NotificationTemplateResponse;
import com.mb.notificationservice.enums.NotificationChannel;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Tag(name = "Notification Template", description = "CRUD operations for notification templates")
public interface NotificationTemplateApi {

    @Operation(
            summary = "Create a notification template",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(examples = {
                            @ExampleObject(name = "Email template", value = """
                                    {
                                      "channel": "EMAIL",
                                      "code": "ORDER_CONFIRMATION",
                                      "name": "Order Confirmation",
                                      "subject": "Your Order #{{orderNumber}} is Confirmed",
                                      "body": "PHA+RGVhciB7e2N1c3RvbWVyTmFtZX19LCB5b3VyIG9yZGVyICN7e29yZGVyTnVtYmVyfX0gaGFzIGJlZW4gY29uZmlybWVkLjwvcD4=",
                                      "description": "Sent after a successful order placement",
                                      "active": true
                                    }"""),
                            @ExampleObject(name = "SMS template", value = """
                                    {
                                      "channel": "SMS",
                                      "code": "OTP_VERIFICATION",
                                      "name": "OTP Verification",
                                      "body": "WW91ciB2ZXJpZmljYXRpb24gY29kZSBpcyB7e290cENvZGV9fS4gVmFsaWQgZm9yIHt7dmFsaWRNaW51dGVzfX0gbWludXRlcy4=",
                                      "description": "OTP code sent for user verification",
                                      "active": true
                                    }"""),
                            @ExampleObject(name = "Push template", value = """
                                    {
                                      "channel": "PUSH",
                                      "code": "ORDER_SHIPPED",
                                      "name": "Order Shipped",
                                      "subject": "Your order is on its way!",
                                      "body": "WW91ciBvcmRlciAje3tvcmRlck51bWJlcn19IGhhcyBiZWVuIHNoaXBwZWQgYW5kIHdpbGwgYXJyaXZlIGJ5IHt7ZGVsaXZlcnlEYXRlfX0u",
                                      "description": "Push notification sent when an order is shipped",
                                      "active": true
                                    }""")
                    })
            )
    )
    ApiResponse<NotificationTemplateResponse> create(@Valid NotificationTemplateRequest request);

    @Operation(
            summary = "Update a notification template",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(examples = {
                            @ExampleObject(name = "Email template", value = """
                                    {
                                      "channel": "EMAIL",
                                      "code": "ORDER_CONFIRMATION",
                                      "name": "Order Confirmation v2",
                                      "subject": "Order #{{orderNumber}} Confirmed",
                                      "body": "PGgxPlRoYW5rIHlvdSE8L2gxPjxwPkRlYXIge3tjdXN0b21lck5hbWV9fSwgeW91ciBvcmRlciBoYXMgYmVlbiBjb25maXJtZWQuPC9wPg==",
                                      "description": "Updated order confirmation email template",
                                      "active": true
                                    }"""),
                            @ExampleObject(name = "SMS template", value = """
                                    {
                                      "channel": "SMS",
                                      "code": "OTP_VERIFICATION",
                                      "name": "OTP Verification v2",
                                      "body": "e3tvdHBDb2RlfX0gaXMgeW91ciB2ZXJpZmljYXRpb24gY29kZS4gRXhwaXJlcyBpbiB7e3ZhbGlkTWludXRlc319IG1pbi4=",
                                      "description": "Updated OTP verification SMS",
                                      "active": true
                                    }"""),
                            @ExampleObject(name = "Push template", value = """
                                    {
                                      "channel": "PUSH",
                                      "code": "ORDER_SHIPPED",
                                      "name": "Order Shipped v2",
                                      "subject": "Shipment update",
                                      "body": "R3JlYXQgbmV3cyEgT3JkZXIgI3t7b3JkZXJOdW1iZXJ9fSBpcyBvdXQgZm9yIGRlbGl2ZXJ5Lg==",
                                      "description": "Updated shipment push notification",
                                      "active": true
                                    }""")
                    })
            )
    )
    ApiResponse<NotificationTemplateResponse> update(@Parameter(description = "Template ID", example = "1") Long id,
                                                     @Valid NotificationTemplateRequest request);

    @Operation(summary = "Get a notification template by ID")
    ApiResponse<NotificationTemplateResponse> getById(@Parameter(description = "Template ID", example = "1") Long id);

    @Operation(summary = "Get a notification template by code and channel")
    ApiResponse<NotificationTemplateResponse> getByCodeAndChannel(@Parameter(description = "Template code", example = "ORDER_CONFIRMATION") String code,
                                                                  @Parameter(description = "Notification channel", example = "EMAIL") NotificationChannel channel);

    @Operation(summary = "Get all notification templates (paginated)")
    ApiResponse<Page<NotificationTemplateResponse>> getAll(Pageable pageable);

    @Operation(summary = "Delete a notification template")
    ApiResponse<Void> delete(@Parameter(description = "Template ID", example = "1") Long id);
}
