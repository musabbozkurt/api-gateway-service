package com.pqcrypto.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class OpenApiDocumentationTest {

    private static final String API_DOCS = "/post-quantum-crypto/api-docs";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void apiDocs_ShouldDescribeTheApi_WhenRequested() throws Exception {
        // Arrange
        // Act
        // Assertions
        mockMvc.perform(get(API_DOCS))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.openapi", startsWith("3.")))
                .andExpect(jsonPath("$.info.title").value("Post-Quantum Crypto Service API"))
                .andExpect(jsonPath("$.info.version").value("0.0.1"))
                .andExpect(jsonPath("$.info.description", containsString("ML-KEM-768")))
                .andExpect(jsonPath("$.tags[*].name", hasItems("Metadata", "Keys", "Encryption", "Signatures")))
                .andExpect(jsonPath("$.paths", hasKey("/api/pq/algorithms")))
                .andExpect(jsonPath("$.paths", hasKey("/api/pq/keys")))
                .andExpect(jsonPath("$.paths", hasKey("/api/pq/keys/{keyId}")))
                .andExpect(jsonPath("$.paths", hasKey("/api/pq/encrypt")))
                .andExpect(jsonPath("$.paths", hasKey("/api/pq/decrypt")))
                .andExpect(jsonPath("$.paths", hasKey("/api/pq/sign")))
                .andExpect(jsonPath("$.paths", hasKey("/api/pq/verify")));
    }

    @Test
    void apiDocs_ShouldDescribeOperations_WhenRequested() throws Exception {
        // Arrange
        // Act
        // Assertions
        mockMvc.perform(get(API_DOCS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/pq/encrypt'].post.operationId").value("encrypt"))
                .andExpect(jsonPath("$.paths['/api/pq/encrypt'].post.summary").value("Encrypt data with post-quantum hybrid encryption"))
                .andExpect(jsonPath("$.paths['/api/pq/encrypt'].post.tags[0]").value("Encryption"))
                .andExpect(jsonPath("$.paths['/api/pq/encrypt'].post.responses['200'].content['application/json'].schema['$ref']").value("#/components/schemas/EncryptedPayload"))
                .andExpect(jsonPath("$.paths['/api/pq/encrypt'].post.responses['400'].content['application/json'].schema['$ref']").value("#/components/schemas/ApiError"))
                .andExpect(jsonPath("$.paths['/api/pq/decrypt'].post.operationId").value("decrypt"))
                .andExpect(jsonPath("$.paths['/api/pq/decrypt'].post.responses['404']", notNullValue()))
                .andExpect(jsonPath("$.paths['/api/pq/keys'].post.operationId").value("generateKey"))
                .andExpect(jsonPath("$.paths['/api/pq/keys'].post.responses['201']", notNullValue()))
                .andExpect(jsonPath("$.paths['/api/pq/keys/{keyId}'].get.operationId").value("getKey"))
                .andExpect(jsonPath("$.paths['/api/pq/keys/{keyId}'].delete.operationId").value("deleteKey"))
                .andExpect(jsonPath("$.paths['/api/pq/sign'].post.operationId").value("sign"))
                .andExpect(jsonPath("$.paths['/api/pq/verify'].post.operationId").value("verify"))
                .andExpect(jsonPath("$.paths['/api/pq/algorithms'].get.operationId").value("getAlgorithms"));
    }

    @Test
    void apiDocs_ShouldDocumentSchemas_WhenRequested() throws Exception {
        // Arrange
        // Act
        // Assertions
        mockMvc.perform(get(API_DOCS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas", hasKey("EncryptedPayload")))
                .andExpect(jsonPath("$.components.schemas.EncryptedPayload.properties", hasKey("kemCiphertext")))
                .andExpect(jsonPath("$.components.schemas.EncryptedPayload.properties", hasKey("ciphertext")))
                .andExpect(jsonPath("$.components.schemas.EncryptedPayload.properties.aad.example").value("order-42"))
                .andExpect(jsonPath("$.components.schemas", hasKey("EncryptRequest")))
                .andExpect(jsonPath("$.components.schemas.EncryptRequest.description", containsString("Supply either keyId or publicKey")))
                .andExpect(jsonPath("$.components.schemas.EncryptRequest.properties.plaintext.example").value("Hello from the post-quantum world!"))
                .andExpect(jsonPath("$.components.schemas", hasKey("GenerateKeyRequest")))
                .andExpect(jsonPath("$.components.schemas", hasKey("GeneratedKeyResponse")))
                .andExpect(jsonPath("$.components.schemas", hasKey("KeyResponse")))
                .andExpect(jsonPath("$.components.schemas", hasKey("DecryptRequest")))
                .andExpect(jsonPath("$.components.schemas", hasKey("DecryptResponse")))
                .andExpect(jsonPath("$.components.schemas", hasKey("SignRequest")))
                .andExpect(jsonPath("$.components.schemas", hasKey("SignatureResponse")))
                .andExpect(jsonPath("$.components.schemas", hasKey("VerifyRequest")))
                .andExpect(jsonPath("$.components.schemas", hasKey("VerifyResponse")))
                .andExpect(jsonPath("$.components.schemas", hasKey("AlgorithmsResponse")))
                .andExpect(jsonPath("$.components.schemas", hasKey("ApiError")))
                .andExpect(jsonPath("$.components.schemas.GenerateKeyRequest.properties.type.example").value("ML-KEM"));
    }

    @Test
    void rootPath_ShouldRedirectToSwaggerUi_WhenRequested() throws Exception {
        // Arrange
        // Act
        // Assertions
        mockMvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/swagger-ui.html"));

        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/swagger-ui/index.html"));

        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Swagger UI")));
    }
}
