package com.mb.apigateway.filter;

import com.redis.testcontainers.RedisContainer;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.DefaultOAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.server.resource.introspection.ReactiveOpaqueTokenIntrospector;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.mb.apigateway.constant.GatewayServiceConstants.CLIENT_ID;
import static com.mb.apigateway.constant.GatewayServiceConstants.IDEMPOTENCY_KEY_HEADER;
import static com.mb.apigateway.constant.GatewayServiceConstants.USERNAME;
import static com.mb.apigateway.constant.GatewayServiceConstants.USER_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Write requests that carry {@code X-Idempotency-Key} reach the backend once; everything else passes through.
 */
@AutoConfigureWebTestClient
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        properties = {
                "eureka.client.enabled=false",
                "spring.docker.compose.enabled=false",
                "spring.cloud.discovery.enabled=false"
        },
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT
)
class IdempotencyFilterTest {

    private static final String URI = "/orders-service/items";

    @Container
    private static final RedisContainer redis = new RedisContainer("redis:8.6.1").withExposedPorts(6379);

    private static MockWebServer backend;

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean(name = "opaqueTokenIntrospector")
    private ReactiveOpaqueTokenIntrospector opaqueTokenIntrospector;

    @MockitoBean(name = "stockExchangeTokenIntrospector")
    private ReactiveOpaqueTokenIntrospector stockExchangeTokenIntrospector;

    @BeforeAll
    static void startBackend() throws IOException {
        backend = new MockWebServer();
        backend.start();
    }

    @AfterAll
    static void stopBackend() throws IOException {
        backend.shutdown();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", redis::getFirstMappedPort);
        registry.add("spring.cloud.gateway.server.webflux.default-filters[0]", () -> "StripPrefix=1");
        registry.add("spring.cloud.gateway.server.webflux.routes[0].id", () -> "orders-service");
        registry.add("spring.cloud.gateway.server.webflux.routes[0].uri", () -> "http://localhost:" + backend.getPort());
        registry.add("spring.cloud.gateway.server.webflux.routes[0].predicates[0]", () -> "Path=/orders-service/**");
    }

    @BeforeEach
    void mockTokenIntrospection() {
        // the token value doubles as the user id, so a test can act as different users
        when(opaqueTokenIntrospector.introspect(anyString())).thenAnswer(invocation -> {
            String token = invocation.getArgument(0);
            return Mono.just(new DefaultOAuth2AuthenticatedPrincipal(token, Map.of(
                    "active", true,
                    CLIENT_ID, "test-client",
                    USER_ID, token,
                    USERNAME, token
            ), List.of()));
        });
    }

    @Test
    void post_ShouldForwardOnlyOnce_WhenSameKeyIsSentTwice() {
        String key = UUID.randomUUID().toString();
        int before = backend.getRequestCount();
        backend.enqueue(response(201));

        send("POST", URI, "user-1", key).expectStatus().isCreated();
        send("POST", URI, "user-1", key).expectStatus().isEqualTo(409)
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody().jsonPath("$.error.code").isEqualTo("DUPLICATE_REQUEST");

        assertThat(backend.getRequestCount() - before).isEqualTo(1);
    }

    @Test
    void put_ShouldForwardOnlyOnce_WhenSameKeyIsSentTwice() {
        String key = UUID.randomUUID().toString();
        int before = backend.getRequestCount();
        backend.enqueue(response(200));

        send("PUT", URI + "/1", "user-1", key).expectStatus().isOk();
        send("PUT", URI + "/1", "user-1", key).expectStatus().isEqualTo(409);

        assertThat(backend.getRequestCount() - before).isEqualTo(1);
    }

    @Test
    void post_ShouldForwardAll_WhenKeyUserOrQueryDiffers() {
        String key = UUID.randomUUID().toString();
        int before = backend.getRequestCount();
        for (int i = 0; i < 4; i++) {
            backend.enqueue(response(201));
        }

        send("POST", URI, "user-1", key).expectStatus().isCreated();
        send("POST", URI, "user-1", UUID.randomUUID().toString()).expectStatus().isCreated();
        send("POST", URI, "user-2", key).expectStatus().isCreated();
        send("POST", URI + "?version=2", "user-1", key).expectStatus().isCreated();

        assertThat(backend.getRequestCount() - before).isEqualTo(4);
    }

    @Test
    void post_ShouldAllowRetry_WhenFirstRequestFailed() {
        String key = UUID.randomUUID().toString();
        int before = backend.getRequestCount();
        backend.enqueue(response(500));
        backend.enqueue(response(201));

        send("POST", URI, "user-1", key).expectStatus().is5xxServerError();
        // the key is released right after the failed response
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> send("POST", URI, "user-1", key).expectStatus().isCreated());

        assertThat(backend.getRequestCount() - before).isEqualTo(2);
    }

    @Test
    void request_ShouldNotBeDeduplicated_WhenKeyIsMissingOrMethodIsRead() {
        String key = UUID.randomUUID().toString();
        int before = backend.getRequestCount();
        for (int i = 0; i < 4; i++) {
            backend.enqueue(response(200));
        }

        send("POST", URI, "user-1", null).expectStatus().isOk();
        send("POST", URI, "user-1", null).expectStatus().isOk();
        send("GET", URI, "user-1", key).expectStatus().isOk();
        send("GET", URI, "user-1", key).expectStatus().isOk();

        assertThat(backend.getRequestCount() - before).isEqualTo(4);
    }

    private WebTestClient.ResponseSpec send(String method, String uri, String token, String idempotencyKey) {
        WebTestClient.RequestBodySpec request = webTestClient.method(HttpMethod.valueOf(method))
                .uri(uri)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        if (idempotencyKey != null) {
            request.header(IDEMPOTENCY_KEY_HEADER, idempotencyKey);
        }
        if ("GET".equals(method)) {
            return request.exchange();
        }
        return request.contentType(MediaType.APPLICATION_JSON).bodyValue("{\"name\":\"test\"}").exchange();
    }

    private MockResponse response(int statusCode) {
        return new MockResponse().setResponseCode(statusCode).setHeader("Content-Type", "application/json").setBody("{}");
    }
}
