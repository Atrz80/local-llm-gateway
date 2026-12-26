package com.arengineering.llmgateway.it;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Full-stack integration tests. Ollama is the only external dependency, so it
 * is stubbed with WireMock: the real Spring app, controllers, agents, cache
 * and RAG run end to end, while model answers are deterministic. This keeps
 * the suite fast and GPU-free; Testcontainers would need a heavy Ollama image
 * plus multi-GB model downloads for the same contract coverage.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"gateway.rate-limit.requests-per-minute=1000",
                      "gateway.ollama.max-concurrency=4"})
@AutoConfigureWebTestClient
class GatewayIntegrationTest {

    static WireMockServer ollama;

    @Autowired WebTestClient client;

    @BeforeAll
    static void startOllamaStub() {
        ollama = new WireMockServer(WireMockConfiguration.options().dynamicPort().bindAddress("127.0.0.1"));
        ollama.start();
    }

    @AfterAll
    static void stopOllamaStub() { ollama.stop(); }

    @DynamicPropertySource
    static void ollamaUrl(DynamicPropertyRegistry registry) {
        registry.add("gateway.ollama.base-url", () -> "http://127.0.0.1:" + ollama.port());
    }

    @BeforeEach
    void stubOllama() {
        ollama.resetAll();
        ollama.stubFor(get(urlEqualTo("/")).willReturn(ok("Ollama is running")));
        ollama.stubFor(get(urlEqualTo("/api/tags")).willReturn(okJson(
                "{\"models\":[{\"name\":\"llama3.2\"},{\"name\":\"nomic-embed-text\"}]}")));
        ollama.stubFor(post(urlEqualTo("/api/chat"))
                .withRequestBody(containing("\"stream\":true"))
                .willReturn(aResponse().withHeader("Content-Type", "application/x-ndjson")
                        .withBody("""
                                {"message":{"role":"assistant","content":"Hello "},"done":false}
                                {"message":{"role":"assistant","content":"world"},"done":false}
                                {"message":{"role":"assistant","content":""},"done":true}
                                """)));
        ollama.stubFor(post(urlEqualTo("/api/chat"))
                .withRequestBody(containing("\"stream\":false"))
                .willReturn(okJson(
                        "{\"message\":{\"role\":\"assistant\",\"content\":\"Stubbed answer.\"},\"done\":true}")));
        ollama.stubFor(post(urlEqualTo("/api/embed")).willReturn(okJson(
                "{\"embeddings\":[[1.0,0.0,0.0]]}")));
    }

    @Test
    void chatReturnsAnswerAndSecondIdenticalCallIsCached() {
        String body = "{\"messages\":[{\"role\":\"user\",\"content\":\"Say hi to the cache test\"}]}";
        client.post().uri("/api/chat").contentType(MediaType.APPLICATION_JSON).bodyValue(body)
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.content").isEqualTo("Stubbed answer.")
                .jsonPath("$.cached").isEqualTo(false);
        client.post().uri("/api/chat").contentType(MediaType.APPLICATION_JSON).bodyValue(body)
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.cached").isEqualTo(true);
        // The cache must have absorbed the second call.
        ollama.verify(1, postRequestedFor(urlEqualTo("/api/chat")));
    }

    @Test
    void streamingChatTranslatesNdjsonToSseTokens() {
        String body = "{\"messages\":[{\"role\":\"user\",\"content\":\"Stream please\"}]}";
        String result = client.post().uri("/api/chat/stream")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM).bodyValue(body)
                .exchange().expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody();
        assertThat(result).contains("Hello").contains("world");
    }

    @Test
    void embeddingsAreProxied() {
        client.post().uri("/api/embeddings").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"input\":\"Spring Boot microservices\"}")
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.model").isEqualTo("nomic-embed-text")
                .jsonPath("$.embedding[0]").isEqualTo(1.0);
    }

    @Test
    void modelsAndHealthReportOllamaUp() {
        client.get().uri("/api/models").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.models[0].name").isEqualTo("llama3.2");
        client.get().uri("/api/health").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.gateway").isEqualTo("up")
                .jsonPath("$.ollama").isEqualTo("up");
    }

    @Test
    void ragIngestThenQueryAnswersWithSources() {
        client.delete().uri("/api/rag").exchange().expectStatus().isOk();
        client.post().uri("/api/rag/ingest").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"source\":\"notes.md\",\"text\":\"The gateway caches identical chat requests for ten minutes.\"}")
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.chunksIngested").isEqualTo(1);
        client.post().uri("/api/rag/query").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"question\":\"How long are chat answers cached?\",\"topK\":2}")
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.answer").isEqualTo("Stubbed answer.")
                .jsonPath("$.sources[0].source").isEqualTo("notes.md")
                .jsonPath("$.sources[0].score").isEqualTo(1.0);
    }

    @Test
    void agentUsesLocalToolWithoutCallingTheModel() {
        client.post().uri("/api/agent").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"message\":\"calculate 6 * 7\"}")
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.intent").isEqualTo("TOOL")
                .jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("42"))
                .jsonPath("$.model").isEqualTo("none");
        ollama.verify(0, postRequestedFor(urlEqualTo("/api/chat")));
    }

    @Test
    void agentChatGoesThroughResponderModel() {
        client.post().uri("/api/agent").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"message\":\"Tell me a short joke\"}")
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.intent").isEqualTo("CHAT")
                .jsonPath("$.reply").isEqualTo("Stubbed answer.")
                .jsonPath("$.agentsUsed[1]").isEqualTo("responder");
    }

    @Test
    void voiceStatusDegradesGracefullyWhenDisabled() {
        client.get().uri("/api/voice/status").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.stt").isEqualTo(false)
                .jsonPath("$.tts").isEqualTo(false);
    }

    @Test
    void ollamaErrorBecomes502WithHint() {
        ollama.stubFor(post(urlEqualTo("/api/chat"))
                .withRequestBody(containing("boom"))
                .willReturn(serverError().withBody("model exploded")));
        client.post().uri("/api/chat").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"messages\":[{\"role\":\"user\",\"content\":\"boom now\"}]}")
                .exchange().expectStatus().isEqualTo(502)
                .expectBody().jsonPath("$.error").isEqualTo("Ollama returned an error");
    }

    @Test
    void validationRejectsEmptyMessages() {
        client.post().uri("/api/chat").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"messages\":[]}")
                .exchange().expectStatus().isBadRequest();
    }
}
