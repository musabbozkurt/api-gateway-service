package com.pqcrypto.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.tags.Tag;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * OpenAPI metadata rendered by Swagger UI ({@code /} redirects to it;
 * raw document at {@code /post-quantum-crypto/api-docs}).
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI postQuantumCryptoOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Post-Quantum Crypto Service API")
                        .version("0.0.1")
                        .description("""
                                Post-quantum encryption, decryption and digital signatures.
                                
                                **Encryption** is hybrid and NIST-standardized:
                                1. **ML-KEM-768** (FIPS 203) encapsulates a shared secret for the recipient's public key.
                                2. **HKDF-SHA256** derives a 256-bit AES key from the shared secret and a fresh random salt.
                                3. **AES-256-GCM** encrypts the plaintext with a fresh random IV, binding the algorithm id,
                                   KEM ciphertext, salt, IV and caller AAD into the GCM additional authenticated data.
                                
                                **Signatures** use **ML-DSA-65** (FIPS 204).
                                
                                Keys can be referenced by `keyId` (in-memory registry, created via `POST /api/pq/keys`) or
                                supplied inline as Base64 X.509 (public) / PKCS#8 (private) DER keys for stateless use.
                                Inline key fields are long Base64 strings; paste them into the JSON body when using
                                "Try it out" for the raw-key variants.
                                
                                **Demo note:** the key registry is in-memory and the private key is only returned once by
                                `POST /api/pq/keys`. Use a KMS/HSM and TLS in production."""))
                .tags(List.of(
                        new Tag().name("Metadata").description("Supported schemes and parameter sets"),
                        new Tag().name("Keys").description("Generate, inspect and delete ML-KEM / ML-DSA key pairs"),
                        new Tag().name("Encryption").description("Post-quantum hybrid encryption: ML-KEM + HKDF-SHA256 + AES-256-GCM"),
                        new Tag().name("Signatures").description("Post-quantum digital signatures with ML-DSA")
                ));
    }
}
