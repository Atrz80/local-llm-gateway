package com.arengineering.llmgateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.time.Duration;

/** All knobs in one record; every field has a low-resource default. */
@ConfigurationProperties(prefix = "gateway")
public record GatewayProperties(Ollama ollama, Cache cache, RateLimit rateLimit,
                                Voice voice, Agents agents) {
    public GatewayProperties {
        if (voice == null) voice = new Voice(false, null, null, null, null);
        if (agents == null) agents = new Agents(0, 0);
    }

    public record Ollama(String baseUrl, String defaultModel, String embeddingModel,
                         String smallModel, String largeModel, String keepAlive,
                         int numCtx, int maxConcurrency) {
        public Ollama {
            if (smallModel == null || smallModel.isBlank()) smallModel = defaultModel;
            if (largeModel == null || largeModel.isBlank()) largeModel = defaultModel;
            if (keepAlive == null || keepAlive.isBlank()) keepAlive = "5m";
            if (numCtx <= 0) numCtx = 2048;
            if (maxConcurrency <= 0) maxConcurrency = 1;
        }
    }

    public record Cache(Duration ttl, int maxEntries) {}
    public record RateLimit(int requestsPerMinute) {}

    public record Voice(boolean enabled, String whisperUrl, String piperCommand,
                        String piperModel, String language) {
        public Voice {
            if (whisperUrl == null || whisperUrl.isBlank()) whisperUrl = "http://localhost:8081";
            if (piperCommand == null || piperCommand.isBlank()) piperCommand = "piper";
            if (piperModel == null) piperModel = "";
            if (language == null || language.isBlank()) language = "auto";
        }
    }

    public record Agents(int maxContextTokens, int maxReplyTokens) {
        public Agents {
            if (maxContextTokens <= 0) maxContextTokens = 1024;
            if (maxReplyTokens <= 0) maxReplyTokens = 256;
        }
    }
}
