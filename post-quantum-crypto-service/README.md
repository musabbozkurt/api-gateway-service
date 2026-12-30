# Post-Quantum Crypto Service — Post-Quantum Encryption & Signing Service (Spring Boot 4 · Java 27)

A REST service that encrypts and decrypts data in a **post-quantum** way, using NIST-standardized
algorithms from Bouncy Castle:

| Purpose                          | Algorithm                                       | Standard        |
|----------------------------------|-------------------------------------------------|-----------------|
| Key encapsulation (key exchange) | **ML-KEM-768** (also 512 / 1024)                | FIPS 203        |
| Key derivation                   | **HKDF-SHA256** (with random 256-bit salt)      | RFC 5869        |
| Authenticated encryption         | **AES-256-GCM** (96-bit random IV, 128-bit tag) | NIST SP 800-38D |
| Digital signatures (bonus)       | **ML-DSA-65** (also 44 / 87)                    | FIPS 204        |

**Stack:** Spring Boot **4.2.1** · Java **27** (`release 27`) · Bouncy Castle **1.87** · springdoc-openapi **3.3.1**
(Swagger UI 5.36) · Maven · JUnit 6 / MockMvc.

Verified with Temurin **JDK 27.0.1.1** (compile, 63 tests, packaged jar, live HTTP smoke test, Swagger UI).

---

## Why this is post-quantum

Shor's algorithm breaks RSA/ECC key exchange, but not symmetric ciphers. So the service keeps
AES-256-GCM (Grover's algorithm only halves its strength → ~128-bit post-quantum security) and makes
the **key exchange** post-quantum with ML-KEM (Module-Lattice-Based Key-Encapsulation Mechanism),
the finalized NIST standard (FIPS 203, formerly "Kyber").

### Encryption flow (`POST /api/pq/encrypt`)

1. **ML-KEM encapsulate** with the recipient's ML-KEM public key → random shared secret + KEM ciphertext.
2. **HKDF-SHA256**(shared secret, fresh 32-byte salt, info = `pq-hybrid-v1|<algorithm>`) → 256-bit AES key.
3. **AES-256-GCM** encrypt with a fresh 12-byte IV.
4. **AAD binding:** the GCM additional authenticated data is a length-prefixed encoding of
   `algorithm | kemCiphertext | salt | iv | caller AAD`. Every header field is therefore integrity
   protected, and ciphertext components cannot be mixed or tampered with.
5. Versioned JSON envelope returned (`version: 1`). Fresh KEM ciphertext/salt/IV per call → encrypting
   the same plaintext twice yields completely different payloads.

### Decryption flow (`POST /api/pq/decrypt`)

1. Validate version, algorithm, field lengths and Base64.
2. **ML-KEM decapsulate** the KEM ciphertext with the recipient's private key → shared secret.
3. Recompute the AES key with HKDF, rebuild the AAD, decrypt and verify the GCM tag.
4. Any tampering (ciphertext, tag, IV, salt, KEM ciphertext, AAD, algorithm, version) or wrong key
   results in HTTP **400** with a deliberately generic `authentication tag mismatch` message.

ML-DSA (FIPS 204, formerly "Dilithium") is included for post-quantum signatures (`/sign`, `/verify`).

---

## Project layout

```
pom.xml
scripts/smoke-test.ps1                      # live end-to-end check
src/main/java/com/pqcrypto/
├── PqCryptoApplication.java
├── config/CryptoConfig.java                # BouncyCastleProvider bean (no global JCE mutation)
├── config/OpenApiConfig.java               # OpenAPI info, tag descriptions
├── config/WebMvcConfig.java                # "/" -> Swagger UI
├── config/InstallOpenTelemetryAppender.java # ships logs over OTLP
├── controller/PqCryptoController.java      # REST API + springdoc annotations
├── controller/GlobalExceptionHandler.java  # JSON errors (400 / 404)
├── service/PqHybridEncryptionService.java  # ML-KEM + HKDF + AES-GCM
├── service/MlDsaSignatureService.java      # ML-DSA sign/verify
├── service/KeyRegistryService.java         # in-memory key registry
├── service/CryptoException.java, KeyNotFoundException.java
└── model/                                  # request/response records, @Schema descriptions
src/main/resources/application.yml
src/test/java/...                           # 63 tests (unit + MockMvc integration + OpenAPI/Swagger UI)
```

---

## Requirements & build

- **JDK 27** (the POM sets `<java.version>27</java.version>` → `--release 27`)
- Maven 3.9+

```bash
mvn test                 # 63 tests
mvn package              # bootable jar: target/post-quantum-crypto-service-0.0.1-SNAPSHOT.jar
java -jar target/post-quantum-crypto-service-0.0.1-SNAPSHOT.jar   # Swagger UI: http://localhost:8086/
# or: mvn spring-boot:run   (./mvnw works too)
# Docker (from the repo root): docker compose --profile start_application up -d --build post-quantum-crypto-service
```

The service registers with Eureka (`service-registry`) and exports metrics, traces and logs over OTLP, like the other
services. Through the API gateway it is available under <http://localhost:8080/post-quantum-crypto/api/pq/algorithms>,
and its API appears in the gateway Swagger UI. The gateway never captures or logs bodies for this route
(`logging.request.sensitivePaths`).

> **Older JDK fallback:** a Maven profile (`older-jdk-fallback`, active for JDK < 27) lowers the
> bytecode target to 25 so the project can still be compiled and tested on JDK 25. The main build
> configuration targets Java 27, and the project was verified on both JDK 27 and JDK 25.

Run the end-to-end check against a running server (PowerShell):

```powershell
powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1 -BaseUrl http://localhost:8086
```

---

## Swagger UI / OpenAPI

Swagger UI is the **default page** of the application: just open <http://localhost:8086/>,
which redirects to `/swagger-ui.html` and then `/swagger-ui/index.html`.

| URL                                                                 | What                                                                                    |
|---------------------------------------------------------------------|-----------------------------------------------------------------------------------------|
| <http://localhost:8086/>                                            | Interactive Swagger UI (redirects to `/swagger-ui/index.html`)                          |
| <http://localhost:8086/post-quantum-crypto/api-docs>                | OpenAPI 3.1 document as JSON (importable into Postman, Insomnia, code generators, etc.) |
| <http://localhost:8086/post-quantum-crypto/api-docs.yaml>           | Same document as YAML                                                                   |
| <http://localhost:8086/post-quantum-crypto/api-docs/swagger-config> | Swagger UI bootstrap config                                                             |

The documentation is generated from the code with **springdoc-openapi 3.3.1** (the Spring Boot 4 line):

- Operations are grouped into **Metadata**, **Keys**, **Encryption** and **Signatures** tags, each with a
  summary, a detailed description, operation id, response codes (`200/201/204`, `400`, `404`) and
  error schemas (`ApiError`).
- Every request/response model carries `@Schema` descriptions, examples, allowed values and
  required flags (e.g. `EncryptedPayload` documents each envelope field and its decoded byte size).
- "Try it out" is enabled, with request duration displayed. Typical flow:
    1. `POST /api/pq/keys` → copy `keyId`
    2. `POST /api/pq/encrypt` with that `keyId` and a plaintext → copy the returned payload object
    3. `POST /api/pq/decrypt` with the same `keyId` and paste the payload into `payload`
    4. For signatures: generate an `ML-DSA` key, call `/sign`, then paste `signature` into `/verify`
- The generated document is covered by `OpenApiDocumentationTest` (paths, tags, summaries,
  response schemas, model descriptions, Swagger UI availability).

Disable the docs in production (in `application.yml`):

```yaml
springdoc:
  api-docs:
    enabled: false
  swagger-ui:
    enabled: false
```

---

## REST API

Base path: `/api/pq`

| Method   | Path            | Description                                                                                                           |
|----------|-----------------|-----------------------------------------------------------------------------------------------------------------------|
| `GET`    | `/algorithms`   | Supported schemes and parameter sets                                                                                  |
| `POST`   | `/keys`         | Generate a key pair. Body optional: `{"type":"ML-KEM"\|"ML-DSA","algorithm":"…"}`. Defaults: `ML-KEM` + `ML-KEM-768`. |
| `GET`    | `/keys/{keyId}` | Public key metadata (never returns the private key)                                                                   |
| `DELETE` | `/keys/{keyId}` | Delete a stored key pair                                                                                              |
| `POST`   | `/encrypt`      | Encrypt with `keyId` **or** raw Base64 `publicKey`                                                                    |
| `POST`   | `/decrypt`      | Decrypt with `keyId` **or** raw Base64 `privateKey`                                                                   |
| `POST`   | `/sign`         | ML-DSA sign with `keyId` **or** raw Base64 `privateKey`                                                               |
| `POST`   | `/verify`       | ML-DSA verify with `keyId` **or** raw Base64 `publicKey`                                                              |

Errors are JSON: `{"timestamp": "...", "status": 400, "error": "Bad Request", "message": "...", "fieldErrors": {}}`.

### Curl walkthrough

```bash
BASE=http://localhost:8086/api/pq

# 1. Generate an ML-KEM-768 key pair (privateKey is returned ONLY here)
curl -s -X POST $BASE/keys -H 'Content-Type: application/json' \
  -d '{"type":"ML-KEM","algorithm":"ML-KEM-768"}'
# -> {"keyId":"...","type":"ML-KEM","algorithm":"ML-KEM-768",
#     "publicKey":"MIIEsj...","privateKey":"MII...","createdAt":"..."}

# 2. Encrypt (stored key id)
curl -s -X POST $BASE/encrypt -H 'Content-Type: application/json' -d '{
  "keyId": "<KEY_ID>",
  "plaintext": "Hello from the post-quantum world!",
  "aad": "order-42"
}'
# -> {"version":1,"algorithm":"ML-KEM-768/AES-256-GCM/HKDF-SHA256",
#     "kemCiphertext":"...","salt":"...","iv":"...","ciphertext":"...","aad":"order-42"}

# 3. Decrypt
curl -s -X POST $BASE/decrypt -H 'Content-Type: application/json' -d '{
  "keyId": "<KEY_ID>",
  "payload": { "version": 1, "algorithm": "ML-KEM-768/AES-256-GCM/HKDF-SHA256",
               "kemCiphertext": "...", "salt": "...", "iv": "...",
               "ciphertext": "...", "aad": "order-42" }
}'
# -> {"plaintext":"Hello from the post-quantum world!","algorithm":"...","keyId":"..."}

# Stateless variant: encrypt with raw publicKey and decrypt with raw privateKey
#   {"publicKey":"<BASE64>","plaintext":"..."}          -> /encrypt
#   {"privateKey":"<BASE64>","payload":{...}}           -> /decrypt
# Also works with keyId omitted and ML-KEM-512 / ML-KEM-1024 keys.

# 4. Sign / verify with ML-DSA-65
curl -s -X POST $BASE/keys -H 'Content-Type: application/json' \
  -d '{"type":"ML-DSA","algorithm":"ML-DSA-65"}'
curl -s -X POST $BASE/sign -H 'Content-Type: application/json' \
  -d '{"keyId":"<DSA_KEY_ID>","message":"I authorize this transfer"}'
curl -s -X POST $BASE/verify -H 'Content-Type: application/json' \
  -d '{"keyId":"<DSA_KEY_ID>","message":"I authorize this transfer","signature":"<BASE64>"}'
# -> {"valid":true,"algorithm":"ML-DSA-65","keyId":"..."}
```

### Encrypted payload format (`version: 1`)

| Field           | Size (decoded)                             | Notes                                                     |
|-----------------|--------------------------------------------|-----------------------------------------------------------|
| `version`       | —                                          | `1`; other values rejected                                |
| `algorithm`     | —                                          | e.g. `ML-KEM-768/AES-256-GCM/HKDF-SHA256`; bound into AAD |
| `kemCiphertext` | 1088 B (768) / 768 B (512) / 1568 B (1024) | Base64 ML-KEM encapsulation                               |
| `salt`          | 32 B                                       | Base64 HKDF salt, fresh per message                       |
| `iv`            | 12 B                                       | Base64 GCM nonce, fresh per message                       |
| `ciphertext`    | plaintext + 16 B tag                       | Base64 AES-256-GCM output                                 |
| `aad`           | variable, may be `""`                      | Not secret; integrity-protected via GCM AAD               |

Key encoding: public keys are Base64 X.509 `SubjectPublicKeyInfo`, private keys are Base64 PKCS#8
`PrivateKeyInfo` (both generated by Bouncy Castle).

---

## Security notes & production hardening

This is a complete, tested reference service, but a few things are intentionally demo-grade:

- **Key storage is in-memory** (`KeyRegistryService`, `ConcurrentHashMap`) and lost on restart.
  Production: HSM / cloud KMS / encrypted database with access control; never return private keys
  from an API as `/keys` does here. The `/keys` response returns the private key once so you can try
  the stateless raw-key flow locally.
- **Transport:** always run behind TLS 1.3 (ideally with hybrid X25519MLKEM768 key exchange) and
  authentication/authorization.
- **Swagger UI:** it is enabled by default for local exploration. Disable `springdoc.api-docs` and
  `springdoc.swagger-ui` in production or protect them behind auth, since they expose the full API
  surface.
- **Symmetric/hybrid choice:** ML-KEM + AES-256-GCM is the standard post-quantum hybrid pattern;
  if you also want a classical fallback in the KEM itself, Bouncy Castle 1.87 provides composite KEMs
  such as `MLKEM768-X25519`.
- **Java heap & zeroization:** the services zero shared secrets/AES keys in `finally` blocks, but JVM
  GC may copy arrays; use `Destroyable`/native memory if that matters for your threat model.
- **Payload limits & streaming:** the API handles UTF-8 strings in JSON; for large/binary data add
  streaming or chunked encryption on top of the same KEM/HKDF/AAD scheme.
- **Key management:** rotate keys, include a key id/version in the envelope, restrict payload sizes,
  rate-limit, and log security events without logging plaintext or secrets.
- **PQC migration:** harvest-now-decrypt-later is the reason to prefer ML-KEM today. NIST IR 8547
  plans to deprecate RSA/ECC after 2030 and disallow them after 2035; plan inventory/migration (including ML-DSA for
  signatures) accordingly.
- Keep Bouncy Castle updated; it is the only third-party crypto dependency.
