package com.mb.apigateway.filter;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Set;

import static com.mb.apigateway.constant.GatewayServiceConstants.CLIENT_ID;
import static com.mb.apigateway.constant.GatewayServiceConstants.IDEMPOTENCY_KEY_HEADER;
import static com.mb.apigateway.constant.GatewayServiceConstants.IDEMPOTENCY_REDIS_KEY_PREFIX;
import static com.mb.apigateway.constant.GatewayServiceConstants.USER_ID;

/**
 * Stops the same write request from being processed twice, based on the {@code X-Idempotency-Key} header.
 * <p>
 * The first request with a key claims it in Redis ({@code SET NX}) and is forwarded. Duplicates get {@code 409}
 * without reaching the downstream service. After a successful response the key stays claimed for {@link #COMPLETED_TTL};
 * after a failed or cancelled request it is released so the client can retry.
 * <p>
 * Requests without the header, anonymous requests and read methods are not touched. Redis problems fail open.
 * Disable with {@code idempotency.enabled=false}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "idempotency.enabled", havingValue = "true", matchIfMissing = true)
public class IdempotencyFilter implements GlobalFilter, Ordered {

    private static final Set<HttpMethod> WRITE_METHODS = Set.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE);
    private static final String IN_PROGRESS = "IN_PROGRESS";
    private static final String COMPLETED = "COMPLETED";
    private static final Duration IN_PROGRESS_TTL = Duration.ofMinutes(10);
    private static final Duration COMPLETED_TTL = Duration.ofHours(24);
    private static final Duration REDIS_TIMEOUT = Duration.ofMillis(200);
    private static final String DUPLICATE_RESPONSE = """
            {
               "success": false,
               "error": {
                  "code": "DUPLICATE_REQUEST",
                  "message": "This request was already received and is being or has been processed. Please do not send it again."
               }
            }
            """;

    private final ReactiveStringRedisTemplate redisTemplate;

    @Override
    public @NonNull Mono<Void> filter(@NonNull ServerWebExchange exchange, @NonNull GatewayFilterChain chain) {
        String redisKey = resolveRedisKey(exchange);
        if (redisKey == null) {
            return chain.filter(exchange);
        }

        return redisTemplate.opsForValue()
                .setIfAbsent(redisKey, IN_PROGRESS, IN_PROGRESS_TTL)
                .timeout(REDIS_TIMEOUT)
                .defaultIfEmpty(true)
                .onErrorResume(error -> {
                    log.warn("Idempotency check skipped, Redis unavailable: {}", error.toString());
                    return Mono.just(true); // fail open
                })
                .flatMap(claimed -> Boolean.TRUE.equals(claimed) ? process(exchange, chain, redisKey) : reject(exchange));
    }

    /**
     * Must run after {@link AuthenticationFilter} (which sets the client and user attributes), so it is ordered
     * after the logging and response filters, and before the route filters.
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 5;
    }

    private Mono<Void> process(ServerWebExchange exchange, GatewayFilterChain chain, String redisKey) {
        return chain.filter(exchange)
                .then(Mono.defer(() -> finish(redisKey, isSuccessful(exchange.getResponse().getStatusCode()))))
                .onErrorResume(error -> finish(redisKey, false).then(Mono.error(error)))
                // a cancelled request has no downstream signal left to wait on, so the key is released on a separate thread
                .doOnCancel(() -> Schedulers.boundedElastic().schedule(() -> finish(redisKey, false).block()));
    }

    /**
     * Keeps the key after a success, releases it otherwise. A Redis problem is logged and never fails the request.
     */
    private Mono<Void> finish(String redisKey, boolean succeeded) {
        Mono<?> update = succeeded ? redisTemplate.opsForValue().set(redisKey, COMPLETED, COMPLETED_TTL) : redisTemplate.delete(redisKey);
        return update.timeout(REDIS_TIMEOUT)
                .onErrorResume(error -> {
                    log.warn("Idempotency key state not updated: {}", error.toString());
                    return Mono.empty();
                })
                .then();
    }

    private boolean isSuccessful(HttpStatusCode statusCode) {
        return statusCode == null || statusCode.is2xxSuccessful() || statusCode.is3xxRedirection();
    }

    private Mono<Void> reject(ServerWebExchange exchange) {
        log.info("Duplicate request rejected. Method: {}, Path: {}, IdempotencyKey: {}", exchange.getRequest().getMethod(), exchange.getRequest().getURI().getPath(), exchange.getRequest().getHeaders().getFirst(IDEMPOTENCY_KEY_HEADER));
        exchange.getResponse().setStatusCode(HttpStatus.CONFLICT);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] body = DUPLICATE_RESPONSE.getBytes(StandardCharsets.UTF_8);
        return exchange.getResponse().writeWith(Mono.just(exchange.getResponse().bufferFactory().wrap(body)));
    }

    /**
     * @return Redis key for this request, or {@code null} if the request is not subject to idempotency
     */
    private String resolveRedisKey(ServerWebExchange exchange) {
        if (!WRITE_METHODS.contains(exchange.getRequest().getMethod())) {
            return null;
        }
        String idempotencyKey = exchange.getRequest().getHeaders().getFirst(IDEMPOTENCY_KEY_HEADER);
        if (StringUtils.isBlank(idempotencyKey)) {
            return null;
        }
        String clientId = attribute(exchange, CLIENT_ID);
        String userId = attribute(exchange, USER_ID);
        if (StringUtils.isAllBlank(clientId, userId)) {
            return null; // anonymous request, nobody to scope the key to
        }
        URI uri = exchange.getRequest().getURI();
        // scoped to who, what and where (path and query), so the same key value cannot collide across users or endpoints
        return IDEMPOTENCY_REDIS_KEY_PREFIX + sha256(String.join("|",
                StringUtils.defaultString(clientId),
                StringUtils.defaultString(userId),
                exchange.getRequest().getMethod().name(),
                uri.getRawPath(),
                StringUtils.defaultString(uri.getRawQuery()),
                idempotencyKey.trim()));
    }

    private String attribute(ServerWebExchange exchange, String name) {
        Object value = exchange.getAttributes().get(name);
        return value == null ? null : value.toString();
    }

    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
