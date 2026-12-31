package com.pqcrypto.controller;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.regex.Pattern;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PqCryptoControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private static String read(String json, String path) {
        return JsonPath.read(json, path);
    }

    @Test
    void getAlgorithms_ShouldDescribeSupportedSchemes_WhenCalled() throws Exception {
        // Arrange
        // Act
        // Assertions
        mockMvc.perform(get("/api/pq/algorithms"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kem").value("ML-KEM"))
                .andExpect(jsonPath("$.kemAlgorithms", hasItem("ML-KEM-768")))
                .andExpect(jsonPath("$.encryptionScheme").value("ML-KEM + HKDF-SHA256 + AES-256-GCM"))
                .andExpect(jsonPath("$.signature").value("ML-DSA"))
                .andExpect(jsonPath("$.signatureAlgorithms", hasItem("ML-DSA-65")))
                .andExpect(jsonPath("$.kdf").value("HKDF-SHA256"))
                .andExpect(jsonPath("$.aead").value("AES-256-GCM"));
    }

    @Test
    void generateKey_ShouldCreateMlKem768Key_WhenBodyIsEmpty() throws Exception {
        // Arrange
        // Act
        // Assertions
        mockMvc.perform(post("/api/pq/keys"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("ML-KEM"))
                .andExpect(jsonPath("$.algorithm").value("ML-KEM-768"))
                .andExpect(jsonPath("$.publicKey").isNotEmpty())
                .andExpect(jsonPath("$.privateKey").isNotEmpty())
                .andExpect(jsonPath("$.keyId").isNotEmpty());
    }

    @Test
    void generateKey_ShouldCreateSignatureKey_WhenMlDsa44IsRequested() throws Exception {
        // Arrange
        String body = """
                {"type":"ML-DSA","algorithm":"ML-DSA-44"}
                """;

        // Act
        // Assertions
        mockMvc.perform(post("/api/pq/keys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("ML-DSA"))
                .andExpect(jsonPath("$.algorithm").value("ML-DSA-44"))
                .andExpect(jsonPath("$.publicKey").isNotEmpty())
                .andExpect(jsonPath("$.privateKey").isNotEmpty());
    }

    @Test
    void generateKey_ShouldReturnBadRequest_WhenTypeIsUnsupported() throws Exception {
        // Arrange
        String body = """
                {"type":"RSA","algorithm":"RSA-2048"}
                """;

        // Act
        // Assertions
        mockMvc.perform(post("/api/pq/keys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Unsupported key type")));
    }

    @Test
    void generateKey_ShouldReturnBadRequest_WhenAlgorithmIsUnsupported() throws Exception {
        // Arrange
        String body = """
                {"type":"ML-KEM","algorithm":"RSA-2048"}
                """;

        // Act
        // Assertions
        mockMvc.perform(post("/api/pq/keys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Unsupported ML-KEM algorithm")));
    }

    @Test
    void getKey_ShouldNotExposePrivateKey_WhenKeyExists() throws Exception {
        // Arrange
        String keyId = read(createKey("""
                {"type":"ML-KEM","algorithm":"ML-KEM-768"}
                """), "$.keyId");

        // Act
        // Assertions
        mockMvc.perform(get("/api/pq/keys/" + keyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keyId").value(keyId))
                .andExpect(jsonPath("$.algorithm").value("ML-KEM-768"))
                .andExpect(jsonPath("$.publicKey").isNotEmpty())
                .andExpect(jsonPath("$.privateKey").doesNotExist());
    }

    @Test
    void getKey_ShouldReturnNotFound_WhenKeyIdIsUnknown() throws Exception {
        // Arrange
        // Act
        // Assertions
        mockMvc.perform(get("/api/pq/keys/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void deleteKey_ShouldRemoveKey_WhenKeyExists() throws Exception {
        // Arrange
        String keyId = read(createKey("{}"), "$.keyId");

        // Act
        // Assertions
        mockMvc.perform(delete("/api/pq/keys/" + keyId))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/pq/keys/" + keyId))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteKey_ShouldReturnNotFound_WhenKeyIdIsUnknown() throws Exception {
        // Arrange
        // Act
        // Assertions
        mockMvc.perform(delete("/api/pq/keys/does-not-exist"))
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ML-KEM-512", "ML-KEM-768", "ML-KEM-1024"})
    void encrypt_ShouldProduceDecryptablePayload_WhenStoredKeyIdIsUsed(String algorithm) throws Exception {
        // Arrange
        String keyId = read(createKey("{\"type\":\"ML-KEM\",\"algorithm\":\"" + algorithm + "\"}"), "$.keyId");

        // Act
        String payload = encrypt("{\"keyId\":\"" + keyId + "\",\"plaintext\":\"hello post-quantum world\",\"aad\":\"order-1234\"}");

        // Assertions
        assertEquals(1, (Integer) JsonPath.read(payload, "$.version"));
        assertEquals(algorithm + "/AES-256-GCM/HKDF-SHA256", read(payload, "$.algorithm"));
        assertEquals("order-1234", read(payload, "$.aad"));
        assertEquals("hello post-quantum world", decrypt(keyId, payload));
    }

    @Test
    void decrypt_ShouldReturnPlaintext_WhenRawKeysAreUsed() throws Exception {
        // Arrange
        String created = createKey("{\"type\":\"ML-KEM\",\"algorithm\":\"ML-KEM-768\"}");
        String publicKey = read(created, "$.publicKey");
        String privateKey = read(created, "$.privateKey");
        String payload = encrypt("{\"publicKey\":\"" + publicKey + "\",\"plaintext\":\"stateless path\"}");

        // Act
        // Assertions
        mockMvc.perform(post("/api/pq/decrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"privateKey\":\"" + privateKey + "\",\"payload\":" + payload + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plaintext").value("stateless path"));
    }

    @Test
    void encrypt_ShouldPreferKeyId_WhenPublicKeyIsAlsoSupplied() throws Exception {
        // Arrange
        String keyId = read(createKey("{}"), "$.keyId");
        String otherPublicKey = read(createKey("{}"), "$.publicKey");

        // Act
        String payload = encrypt("{\"keyId\":\"" + keyId + "\",\"publicKey\":\"" + otherPublicKey + "\",\"plaintext\":\"keyId wins\"}");

        // Assertions
        assertEquals("keyId wins", decrypt(keyId, payload));
    }

    @Test
    void encrypt_ShouldReturnBadRequest_WhenPlaintextIsBlank() throws Exception {
        // Arrange
        String keyId = read(createKey("{}"), "$.keyId");

        // Act
        // Assertions
        mockMvc.perform(post("/api/pq/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"plaintext\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.plaintext").isNotEmpty());
    }

    @Test
    void encrypt_ShouldReturnBadRequest_WhenJsonIsMalformed() throws Exception {
        // Arrange
        // Act
        // Assertions
        mockMvc.perform(post("/api/pq/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void encrypt_ShouldReturnBadRequest_WhenKeyMaterialIsMissing() throws Exception {
        // Arrange
        // Act
        // Assertions
        mockMvc.perform(post("/api/pq/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plaintext\":\"no key supplied\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("keyId")));
    }

    @Test
    void encrypt_ShouldReturnBadRequest_WhenSignatureKeyIsUsed() throws Exception {
        // Arrange
        String dsaKeyId = read(createKey("{\"type\":\"ML-DSA\",\"algorithm\":\"ML-DSA-65\"}"), "$.keyId");

        // Act
        // Assertions
        mockMvc.perform(post("/api/pq/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + dsaKeyId + "\",\"plaintext\":\"wrong key type\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("expected ML-KEM")));
    }

    @Test
    void decrypt_ShouldReturnBadRequest_WhenCiphertextIsTampered() throws Exception {
        // Arrange
        String keyId = read(createKey("{}"), "$.keyId");
        String payload = encrypt("{\"keyId\":\"" + keyId + "\",\"plaintext\":\"do not tamper\"}");
        String ciphertext = read(payload, "$.ciphertext");
        char replacement = ciphertext.charAt(0) == 'A' ? 'B' : 'A';
        String tamperedPayload = payload.replaceFirst("\"ciphertext\":\"" + Pattern.quote(ciphertext) + "\"", "\"ciphertext\":\"" + replacement + ciphertext.substring(1) + "\"");
        assertNotEquals(payload, tamperedPayload, "ciphertext should have been replaced");

        // Act
        // Assertions
        mockMvc.perform(post("/api/pq/decrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"payload\":" + tamperedPayload + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(containsString("authentication tag mismatch")));
    }

    @Test
    void decrypt_ShouldReturnBadRequest_WhenAadIsTampered() throws Exception {
        // Arrange
        String keyId = read(createKey("{}"), "$.keyId");
        String payload = encrypt("{\"keyId\":\"" + keyId + "\",\"plaintext\":\"bound\",\"aad\":\"tenant-A\"}");
        String tamperedPayload = payload.replace("\"aad\":\"tenant-A\"", "\"aad\":\"tenant-B\"");
        assertNotEquals(payload, tamperedPayload, "aad should have been replaced");

        // Act
        // Assertions
        mockMvc.perform(post("/api/pq/decrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"payload\":" + tamperedPayload + "}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void decrypt_ShouldReturnBadRequest_WhenKeyIsWrong() throws Exception {
        // Arrange
        String firstKeyId = read(createKey("{}"), "$.keyId");
        String secondKeyId = read(createKey("{}"), "$.keyId");
        String payload = encrypt("{\"keyId\":\"" + firstKeyId + "\",\"plaintext\":\"for first key only\"}");

        // Act
        // Assertions
        mockMvc.perform(post("/api/pq/decrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + secondKeyId + "\",\"payload\":" + payload + "}"))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ML-DSA-44", "ML-DSA-65", "ML-DSA-87"})
    void verify_ShouldReturnValid_WhenSignedWithStoredKey(String algorithm) throws Exception {
        // Arrange
        String keyId = read(createKey("{\"type\":\"ML-DSA\",\"algorithm\":\"" + algorithm + "\"}"), "$.keyId");
        String signature = sign("{\"keyId\":\"" + keyId + "\",\"message\":\"transfer 10 units\"}", algorithm);

        // Act
        // Assertions
        mockMvc.perform(post("/api/pq/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"message\":\"transfer 10 units\",\"signature\":\"" + signature + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.algorithm").value(algorithm));
    }

    @Test
    void verify_ShouldReturnInvalid_WhenMessageIsTampered() throws Exception {
        // Arrange
        String keyId = read(createKey("""
                {"type":"ML-DSA","algorithm":"ML-DSA-65"}
                """), "$.keyId");
        String signature = sign("{\"keyId\":\"" + keyId + "\",\"message\":\"original message\"}", "ML-DSA-65");

        // Act
        // Assertions
        mockMvc.perform(post("/api/pq/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"message\":\"tampered message\",\"signature\":\"" + signature + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false));
    }

    @Test
    void verify_ShouldReturnValid_WhenRawKeysAreUsed() throws Exception {
        // Arrange
        String created = createKey("{\"type\":\"ML-DSA\",\"algorithm\":\"ML-DSA-87\"}");
        String publicKey = read(created, "$.publicKey");
        String privateKey = read(created, "$.privateKey");
        String signature = sign("{\"privateKey\":\"" + privateKey + "\",\"message\":\"raw key message\"}", "ML-DSA-87");

        // Act
        // Assertions
        mockMvc.perform(post("/api/pq/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publicKey\":\"" + publicKey + "\",\"message\":\"raw key message\",\"signature\":\"" + signature + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.algorithm").value("ML-DSA-87"));
    }

    @Test
    void verify_ShouldReturnBadRequest_WhenSignatureIsNotBase64() throws Exception {
        // Arrange
        String keyId = read(createKey("""
                {"type":"ML-DSA","algorithm":"ML-DSA-65"}
                """), "$.keyId");

        // Act
        // Assertions
        mockMvc.perform(post("/api/pq/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"message\":\"hello\",\"signature\":\"!!!not-base64!!!\"}"))
                .andExpect(status().isBadRequest());
    }

    private String createKey(String body) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/pq/keys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return result.getResponse().getContentAsString();
    }

    private String encrypt(String body) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/pq/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getContentAsString();
    }

    private String decrypt(String keyId, String payload) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/pq/decrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"payload\":" + payload + "}"))
                .andExpect(status().isOk())
                .andReturn();
        return read(result.getResponse().getContentAsString(), "$.plaintext");
    }

    private String sign(String body, String expectedAlgorithm) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/pq/sign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.algorithm").value(expectedAlgorithm))
                .andReturn();
        return read(result.getResponse().getContentAsString(), "$.signature");
    }
}
