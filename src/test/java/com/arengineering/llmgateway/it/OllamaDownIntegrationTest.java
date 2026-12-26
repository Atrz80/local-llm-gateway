package com.arengineering.llmgateway.it;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

/** Ollama unreachable: the gateway must answer 502 with a useful hint, not hang. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"gateway.ollama.base-url=http://localhost:1",
                      "gateway.rate-limit.requests-per-minute=1000"})
@AutoConfigureWebTestClient
class OllamaDownIntegrationTest {

    @Autowired WebTestClient client;

    @Test
    void chatReturns502WhenOllamaIsDown() {
        client.post().uri("/api/chat").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"messages\":[{\"role\":\"user\",\"content\":\"hello\"}]}")
                .exchange().expectStatus().isEqualTo(502)
                .expectBody().jsonPath("$.error").isEqualTo("Ollama is not reachable");
    }

    @Test
    void healthReportsOllamaDown() {
        client.get().uri("/api/health").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.ollama").isEqualTo("down");
    }
}
