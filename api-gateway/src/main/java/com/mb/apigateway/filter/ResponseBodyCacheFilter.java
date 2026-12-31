package com.mb.apigateway.filter;

import com.mb.apigateway.constant.GatewayServiceConstants;
import org.jspecify.annotations.NonNull;
import org.reactivestreams.Publisher;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferFactory;
import org.springframework.core.io.buffer.DataBuffers;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.Set;

@Component
public class ResponseBodyCacheFilter implements GlobalFilter, Ordered {

    private static final Set<String> ERRORS = Set.of("GENERAL-0001");

    @NonNull
    @Override
    public Mono<Void> filter(@NonNull ServerWebExchange exchange, @NonNull GatewayFilterChain chain) {
        if (Boolean.TRUE.equals(exchange.getAttribute(GatewayServiceConstants.SENSITIVE_BODY))) {
            return chain.filter(exchange);
        }

        ServerHttpResponse originalResponse = exchange.getResponse();
        DataBufferFactory bufferFactory = originalResponse.bufferFactory();

        ServerHttpResponseDecorator decoratedResponse = new ServerHttpResponseDecorator(originalResponse) {

            @NonNull
            @Override
            public Mono<Void> writeWith(@NonNull Publisher<? extends DataBuffer> body) {
                if (isStreamingResponse()) {
                    return super.writeWith(body);
                }

                // Only JSON is read; files (Excel, PDF, attachments) pass through untouched
                if (body instanceof Flux<? extends DataBuffer> fluxBody
                        && MediaType.APPLICATION_JSON.isCompatibleWith(getHeaders().getContentType())
                        && !getHeaders().getContentDisposition().isAttachment()) {
                    return super.writeWith(fluxBody.buffer().map(dataBuffers -> {
                        DataBuffer joinedBuffer = bufferFactory.join(dataBuffers);
                        byte[] content = new byte[joinedBuffer.readableByteCount()];
                        joinedBuffer.read(content);
                        DataBuffers.release(joinedBuffer);

                        String responseBody = new String(content, StandardCharsets.UTF_8);
                        exchange.getAttributes().put(GatewayServiceConstants.RESPONSE_BODY, responseBody);
                        exchange.getAttributes().put(GatewayServiceConstants.RESPONSE_BODY_CONTAINS_ANY_ERROR, ERRORS.stream().anyMatch(responseBody::contains));

                        return bufferFactory.wrap(content);
                    }));
                }
                return super.writeWith(body);
            }

            @NonNull
            @Override
            public Mono<Void> writeAndFlushWith(@NonNull Publisher<? extends Publisher<? extends DataBuffer>> body) {
                if (isStreamingResponse()) {
                    return getDelegate().writeAndFlushWith(body);
                }
                return writeWith(Flux.from(body).flatMapSequential(p -> p));
            }

            private boolean isStreamingResponse() {
                MediaType contentType = getHeaders().getContentType();
                return contentType != null && contentType.isCompatibleWith(MediaType.TEXT_EVENT_STREAM);
            }
        };

        return chain.filter(exchange.mutate().response(decoratedResponse).build());
    }

    /**
     * This filter runs after {@link AuthenticationFilter} which has {@link Ordered#HIGHEST_PRECEDENCE} + 1,
     * and before {@link LoggingFilter} to cache response body first.
     *
     * @return {@link Ordered#HIGHEST_PRECEDENCE} + 2
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 2;
    }
}
