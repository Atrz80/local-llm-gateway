package com.arengineering.llmgateway.voice;

import com.arengineering.llmgateway.config.GatewayProperties;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Local, free voice: whisper.cpp server for STT, Piper process for TTS.
 * Both optional; when absent the API degrades to text instead of failing.
 */
public final class VoiceServices {
    private VoiceServices() {}
    public interface SpeechToText { Mono<String> transcribe(byte[] wav); boolean available(); }
    public interface TextToSpeech { Mono<byte[]> synthesize(String text); boolean available(); }

    /** Talks to `whisper-server` (whisper.cpp) POST /inference, multipart. */
    @Service public static class WhisperCppStt implements SpeechToText {
        private final GatewayProperties props; private final WebClient client;
        public WhisperCppStt(GatewayProperties props) {
            this.props = props;
            this.client = WebClient.builder().baseUrl(props.voice().whisperUrl()).build();
        }
        public boolean available() { return props.voice().enabled(); }
        public Mono<String> transcribe(byte[] wav) {
            MultipartBodyBuilder body = new MultipartBodyBuilder();
            body.part("file", new ByteArrayResource(wav) {
                @Override public String getFilename() { return "audio.wav"; }
            }).contentType(MediaType.parseMediaType("audio/wav"));
            body.part("language", props.voice().language());
            body.part("response_format", "json");
            return client.post().uri("/inference")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(BodyInserters.fromMultipartData(body.build()))
                .retrieve().bodyToMono(JsonNode.class)
                .map(json -> json.path("text").asText("").trim())
                .timeout(Duration.ofSeconds(60));
        }
    }

    /** Runs Piper locally: text on stdin, WAV on stdout. One short-lived process per utterance. */
    @Service public static class PiperTts implements TextToSpeech {
        private final GatewayProperties props;
        public PiperTts(GatewayProperties props) { this.props = props; }
        public boolean available() { return props.voice().enabled() && !props.voice().piperModel().isBlank(); }
        public Mono<byte[]> synthesize(String text) {
            return Mono.fromCallable(() -> {
                Process p = new ProcessBuilder(props.voice().piperCommand(),
                        "--model", props.voice().piperModel(), "--output_file", "-")
                    .redirectErrorStream(false).start();
                try (OutputStream in = p.getOutputStream()) { in.write(text.getBytes(StandardCharsets.UTF_8)); }
                byte[] wav = p.getInputStream().readAllBytes();
                if (!p.waitFor(30, java.util.concurrent.TimeUnit.SECONDS) || p.exitValue() != 0)
                    throw new IllegalStateException("Piper failed; check PIPER_COMMAND and PIPER_MODEL");
                return wav;
            }).subscribeOn(Schedulers.boundedElastic());
        }
    }
}
