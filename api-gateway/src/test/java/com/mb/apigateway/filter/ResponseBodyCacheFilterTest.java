package com.mb.apigateway.filter;

import com.mb.apigateway.config.LoggingConfig;
import com.mb.apigateway.constant.GatewayServiceConstants;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ResponseBodyCacheFilterTest {

    private static final DefaultDataBufferFactory BUFFER_FACTORY = new DefaultDataBufferFactory();

    private final ResponseBodyCacheFilter filter = new ResponseBodyCacheFilter();

    @Test
    void filter_ShouldStoreJsonResponseBody_WhenContentTypeIsJson() {
        ServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/test").build());
        String json = """
                {
                    "success":true
                }
                """;

        GatewayFilterChain chain = ex -> {
            ServerHttpResponse response = ex.getResponse();
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            return response.writeWith(Flux.just(BUFFER_FACTORY.wrap(json.getBytes())));
        };

        filter.filter(exchange, chain).block();

        assertThat(exchange.getAttributes()).containsEntry(GatewayServiceConstants.RESPONSE_BODY, json);
    }

    @Test
    void filter_ShouldNotStoreResponseBody_WhenPathIsSensitive() {
        LoggingConfig loggingConfig = new LoggingConfig();
        loggingConfig.setSensitivePaths(List.of("/secret/**"));
        ServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/secret;v=1/keys").build());

        GatewayFilterChain chain = ex -> {
            ServerHttpResponse response = ex.getResponse();
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            return response.writeWith(Flux.just(BUFFER_FACTORY.wrap("{\"privateKey\":\"x\"}".getBytes())));
        };

        new LoggingFilter(loggingConfig).filter(exchange, ex -> filter.filter(ex, chain)).block();

        assertThat(exchange.getAttributes()).doesNotContainKey(GatewayServiceConstants.RESPONSE_BODY);
    }

    @Test
    void filter_ShouldNotBufferPdfResponse_WhenContentTypeIsPdf() {
        ServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/test").build());

        GatewayFilterChain chain = ex -> {
            ServerHttpResponse response = ex.getResponse();
            response.getHeaders().setContentType(MediaType.APPLICATION_PDF);
            return response.writeWith(Flux.just(BUFFER_FACTORY.wrap("%PDF".getBytes())));
        };

        filter.filter(exchange, chain).block();

        assertThat(exchange.getAttributes()).doesNotContainKey(GatewayServiceConstants.RESPONSE_BODY);
    }
}
