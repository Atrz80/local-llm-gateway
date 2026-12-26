package com.arengineering.llmgateway.config;

import com.arengineering.llmgateway.service.FixedWindowRateLimiter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

@Component
public class RateLimitFilter implements WebFilter {

    private final FixedWindowRateLimiter limiter;

    public RateLimitFilter(GatewayProperties properties) {
        this.limiter = new FixedWindowRateLimiter(properties.rateLimit().requestsPerMinute());
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getPath().value();
        if (!path.startsWith("/api/")) {
            return chain.filter(exchange);
        }
        String clientKey = exchange.getRequest().getHeaders().getFirst("X-Client-Id");
        if (clientKey == null || clientKey.isBlank()) {
            InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
            clientKey = (remote == null) ? "unknown" : remote.getAddress().getHostAddress();
        }
        if (limiter.tryAcquire(clientKey)) {
            return chain.filter(exchange);
        }
        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        byte[] body = "{\"error\":\"rate limit exceeded\"}".getBytes(StandardCharsets.UTF_8);
        return exchange.getResponse().writeWith(
                Mono.just(exchange.getResponse().bufferFactory().wrap(body)));
    }
}
