package com.pqcrypto.controller;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

    @Test
    void algorithmsEndpointDescribesSchemes() throws Exception {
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
    void emptyBodyGeneratesDefaultMlKem768Key() throws Exception {
        mockMvc.perform(post("/api/pq/keys"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("ML-KEM"))
                .andExpect(jsonPath("$.algorithm").value("ML-KEM-768"))
                .andExpect(jsonPath("$.publicKey").isNotEmpty())
                .andExpect(jsonPath("$.privateKey").isNotEmpty())
                .andExpect(jsonPath("$.keyId").isNotEmpty());
    }

    @Test
    void generateKeyWithMlDsa44() throws Exception {
        mockMvc.perform(post("/api/pq/keys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"ML-DSA\",\"algorithm\":\"ML-DSA-44\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("ML-DSA"))
                .andExpect(jsonPath("$.algorithm").value("ML-DSA-44"))
                .andExpect(jsonPath("$.publicKey").isNotEmpty())
                .andExpect(jsonPath("$.privateKey").isNotEmpty());
    }

    @Test
    void generateKeyWithInvalidTypeReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/pq/keys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"RSA\",\"algorithm\":\"RSA-2048\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Unsupported key type")));
    }

    @Test
    void encryptAndDecryptByStoredKeyId() throws Exception {
        String created = createKey("{\"type\":\"ML-KEM\",\"algorithm\":\"ML-KEM-768\"}");
        String keyId = read(created, "$.keyId");

        String payload = encrypt("{\"keyId\":\"" + keyId + "\",\"plaintext\":\"hello post-quantum world\",\"aad\":\"order-1234\"}");
        assertEquals(1, (Integer) JsonPath.read(payload, "$.version"));
        assertEquals("ML-KEM-768/AES-256-GCM/HKDF-SHA256", JsonPath.read(payload, "$.algorithm"));
        assertEquals("order-1234", JsonPath.read(payload, "$.aad"));
        assertEquals("hello post-quantum world", decrypt(keyId, payload, "$.plaintext"));
        assertEquals("ML-KEM-768/AES-256-GCM/HKDF-SHA256", JsonPath.read(payload, "$.algorithm"));
    }

    @Test
    void encryptWithMlKem512RoundTrip() throws Exception {
        String created = createKey("{\"type\":\"ML-KEM\",\"algorithm\":\"ML-KEM-512\"}");
        String keyId = read(created, "$.keyId");

        String payload = encrypt("{\"keyId\":\"" + keyId + "\",\"plaintext\":\"ml-kem-512 test\"}");
        assertEquals("ML-KEM-512/AES-256-GCM/HKDF-SHA256", JsonPath.read(payload, "$.algorithm"));
        assertEquals("ml-kem-512 test", decrypt(keyId, payload, "$.plaintext"));
    }

    @Test
    void encryptWithMlKem1024RoundTrip() throws Exception {
        String created = createKey("{\"type\":\"ML-KEM\",\"algorithm\":\"ML-KEM-1024\"}");
        String keyId = read(created, "$.keyId");

        String payload = encrypt("{\"keyId\":\"" + keyId + "\",\"plaintext\":\"ml-kem-1024 test\"}");
        assertEquals("ML-KEM-1024/AES-256-GCM/HKDF-SHA256", JsonPath.read(payload, "$.algorithm"));
        assertEquals("ml-kem-1024 test", decrypt(keyId, payload, "$.plaintext"));
    }

    @Test
    void encryptWithRawPublicKeyAndDecryptWithRawPrivateKey() throws Exception {
        String created = createKey("{\"type\":\"ML-KEM\",\"algorithm\":\"ML-KEM-768\"}");
        String publicKey = read(created, "$.publicKey");
        String privateKey = read(created, "$.privateKey");

        String payload = encrypt("{\"publicKey\":\"" + publicKey + "\",\"plaintext\":\"stateless path\"}");

        MvcResult result = mockMvc.perform(post("/api/pq/decrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"privateKey\":\"" + privateKey + "\",\"payload\":" + payload + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plaintext").value("stateless path"))
                .andReturn();
        assertEquals("stateless path", JsonPath.read(result.getResponse().getContentAsString(), "$.plaintext"));
    }

    @Test
    void encryptWithBothKeyIdAndPublicKeyUsesKeyId() throws Exception {
        String created = createKey("{\"type\":\"ML-KEM\",\"algorithm\":\"ML-KEM-768\"}");
        String keyId = read(created, "$.keyId");
        String publicKey = read(created, "$.publicKey");

        String payload = encrypt("{\"keyId\":\"" + keyId + "\",\"publicKey\":\"" + publicKey + "\",\"plaintext\":\"keyId wins\"}");
        assertEquals("keyId wins", decrypt(keyId, payload, "$.plaintext"));
    }

    @Test
    void decryptWithTamperedCiphertextReturnsBadRequest() throws Exception {
        String created = createKey("{\"type\":\"ML-KEM\",\"algorithm\":\"ML-KEM-768\"}");
        String keyId = read(created, "$.keyId");
        String payload = encrypt("{\"keyId\":\"" + keyId + "\",\"plaintext\":\"do not tamper\"}");

        String ciphertext = JsonPath.read(payload, "$.ciphertext");
        char first = ciphertext.charAt(0);
        char replacement = first == 'A' ? 'B' : 'A';
        String tamperedCiphertext = replacement + ciphertext.substring(1);
        String tamperedPayload = payload.replaceFirst(
                "\"ciphertext\":\"" + java.util.regex.Pattern.quote(ciphertext) + "\"",
                "\"ciphertext\":\"" + tamperedCiphertext + "\"");
        assertTrue(!tamperedPayload.equals(payload), "ciphertext should have been replaced");

        mockMvc.perform(post("/api/pq/decrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"payload\":" + tamperedPayload + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("authentication tag mismatch")));
    }

    @Test
    void decryptWithTamperedAadReturnsBadRequest() throws Exception {
        String created = createKey("{\"type\":\"ML-KEM\",\"algorithm\":\"ML-KEM-768\"}");
        String keyId = read(created, "$.keyId");
        String payload = encrypt("{\"keyId\":\"" + keyId + "\",\"plaintext\":\"bound\",\"aad\":\"tenant-A\"}");
        String tamperedPayload = payload.replace("\"aad\":\"tenant-A\"", "\"aad\":\"tenant-B\"");

        mockMvc.perform(post("/api/pq/decrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"payload\":" + tamperedPayload + "}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void decryptWithWrongKeyReturnsBadRequest() throws Exception {
        String firstKey = read(createKey("{}"), "$.keyId");
        String secondKey = read(createKey("{}"), "$.keyId");
        String payload = encrypt("{\"keyId\":\"" + firstKey + "\",\"plaintext\":\"for first key only\"}");

        mockMvc.perform(post("/api/pq/decrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + secondKey + "\",\"payload\":" + payload + "}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownKeyIdReturnsNotFound() throws Exception {
        mockMvc.perform(get("/api/pq/keys/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void deleteUnknownKeyIdReturnsNotFound() throws Exception {
        mockMvc.perform(delete("/api/pq/keys/does-not-exist"))
                .andExpect(status().isNotFound());
    }

    @Test
    void blankPlaintextFailsValidation() throws Exception {
        String keyId = read(createKey("{}"), "$.keyId");

        mockMvc.perform(post("/api/pq/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"plaintext\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.plaintext").isNotEmpty());
    }

    @Test
    void malformedJsonReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/pq/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void encryptWithoutKeyMaterialReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/pq/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plaintext\":\"no key supplied\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("keyId")));
    }

    @Test
    void usingSignatureKeyForEncryptionReturnsBadRequest() throws Exception {
        String dsaKeyId = read(createKey("{\"type\":\"ML-DSA\",\"algorithm\":\"ML-DSA-65\"}"), "$.keyId");

        mockMvc.perform(post("/api/pq/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + dsaKeyId + "\",\"plaintext\":\"wrong key type\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("expected ML-KEM")));
    }

    @Test
    void unsupportedAlgorithmReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/pq/keys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"ML-KEM\",\"algorithm\":\"RSA-2048\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Unsupported ML-KEM algorithm")));
    }

    @Test
    void keyMetadataDoesNotExposePrivateKeyAndCanBeDeleted() throws Exception {
        String created = createKey("{\"type\":\"ML-KEM\",\"algorithm\":\"ML-KEM-768\"}");
        String keyId = read(created, "$.keyId");

        mockMvc.perform(get("/api/pq/keys/" + keyId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keyId").value(keyId))
                .andExpect(jsonPath("$.algorithm").value("ML-KEM-768"))
                .andExpect(jsonPath("$.publicKey").isNotEmpty())
                .andExpect(jsonPath("$.privateKey").doesNotExist());

        mockMvc.perform(delete("/api/pq/keys/" + keyId))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/pq/keys/" + keyId))
                .andExpect(status().isNotFound());
    }

    @Test
    void signAndVerifyWithStoredKey() throws Exception {
        String created = createKey("{\"type\":\"ML-DSA\",\"algorithm\":\"ML-DSA-65\"}");
        String keyId = read(created, "$.keyId");
        String message = "transfer 10 units to account 7";

        MvcResult signResult = mockMvc.perform(post("/api/pq/sign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"message\":\"" + message + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.algorithm").value("ML-DSA-65"))
                .andReturn();
        String signature = JsonPath.read(signResult.getResponse().getContentAsString(), "$.signature");

        mockMvc.perform(post("/api/pq/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"message\":\"" + message + "\",\"signature\":\"" + signature + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));

        mockMvc.perform(post("/api/pq/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"message\":\"tampered message\",\"signature\":\"" + signature + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false));
    }

    @Test
    void signWithMlDsa44AndVerify() throws Exception {
        String created = createKey("{\"type\":\"ML-DSA\",\"algorithm\":\"ML-DSA-44\"}");
        String keyId = read(created, "$.keyId");
        String message = "ml-dsa-44 signature test";

        MvcResult signResult = mockMvc.perform(post("/api/pq/sign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"message\":\"" + message + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.algorithm").value("ML-DSA-44"))
                .andReturn();
        String signature = JsonPath.read(signResult.getResponse().getContentAsString(), "$.signature");

        mockMvc.perform(post("/api/pq/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"message\":\"" + message + "\",\"signature\":\"" + signature + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));
    }

    @Test
    void verifyWithInvalidBase64SignatureReturnsBadRequest() throws Exception {
        String created = createKey("{\"type\":\"ML-DSA\",\"algorithm\":\"ML-DSA-65\"}");
        String keyId = read(created, "$.keyId");

        mockMvc.perform(post("/api/pq/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"message\":\"hello\",\"signature\":\"!!!not-base64!!!\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void signAndVerifyWithRawKeys() throws Exception {
        String created = createKey("{\"type\":\"ML-DSA\",\"algorithm\":\"ML-DSA-87\"}");
        String publicKey = read(created, "$.publicKey");
        String privateKey = read(created, "$.privateKey");

        MvcResult signResult = mockMvc.perform(post("/api/pq/sign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"privateKey\":\"" + privateKey + "\",\"message\":\"raw key message\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.algorithm").value("ML-DSA-87"))
                .andReturn();
        String signature = JsonPath.read(signResult.getResponse().getContentAsString(), "$.signature");

        mockMvc.perform(post("/api/pq/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publicKey\":\"" + publicKey + "\",\"message\":\"raw key message\",\"signature\":\"" + signature + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.algorithm").value("ML-DSA-87"));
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

    private String decrypt(String keyId, String payload, String path) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/pq/decrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyId\":\"" + keyId + "\",\"payload\":" + payload + "}"))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    private static String read(String json, String path) {
        return JsonPath.read(json, path);
    }
}
