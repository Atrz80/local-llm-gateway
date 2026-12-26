package com.arengineering.llmgateway.voice;

import com.arengineering.llmgateway.agent.Agents;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.HandlerMapping;
import org.springframework.web.reactive.handler.SimpleUrlHandlerMapping;
import org.springframework.web.reactive.socket.*;
import reactor.core.publisher.Mono;
import java.util.Map;

/**
 * WS /ws/voice: send one complete WAV utterance per binary message;
 * receive a JSON text frame {transcript, reply, intent}, then a binary
 * WAV frame with the spoken reply when Piper is configured.
 */
@Configuration
public class VoiceWebSocket {
    private final VoiceServices.SpeechToText stt;
    private final VoiceServices.TextToSpeech tts;
    private final Agents.Orchestrator orchestrator;
    private final ObjectMapper json;
    public VoiceWebSocket(VoiceServices.SpeechToText stt, VoiceServices.TextToSpeech tts,
                          Agents.Orchestrator orchestrator, ObjectMapper json) {
        this.stt = stt; this.tts = tts; this.orchestrator = orchestrator; this.json = json;
    }

    @Bean HandlerMapping voiceHandlerMapping() {
        SimpleUrlHandlerMapping mapping = new SimpleUrlHandlerMapping();
        mapping.setUrlMap(Map.of("/ws/voice", (WebSocketHandler) this::handle));
        mapping.setOrder(-1);
        return mapping;
    }

    private Mono<Void> handle(WebSocketSession session) {
        return session.receive()
            .filter(msg -> msg.getType() == WebSocketMessage.Type.BINARY)
            .concatMap(msg -> {
                byte[] wav = new byte[msg.getPayload().readableByteCount()];
                msg.getPayload().read(wav);
                return respond(session, wav);
            })
            .then();
    }

    private Mono<Void> respond(WebSocketSession session, byte[] wav) {
        if (!stt.available())
            return session.send(Mono.just(session.textMessage(
                "{\"error\":\"voice disabled; use POST /api/agent with text\"}")));
        return stt.transcribe(wav)
            .flatMap(transcript -> orchestrator.handle(transcript)
                .flatMap(result -> session.send(Mono.just(session.textMessage(toJson(transcript, result))))
                    .then(speak(session, result.reply()))))
            .onErrorResume(e -> session.send(Mono.just(session.textMessage(
                "{\"error\":\"transcription failed\"}"))));
    }

    private Mono<Void> speak(WebSocketSession session, String reply) {
        if (!tts.available()) return Mono.empty();
        return tts.synthesize(reply)
            .flatMap(wav -> session.send(Mono.just(session.binaryMessage(
                factory -> factory.wrap(wav)))))
            .onErrorResume(e -> Mono.empty());
    }

    private String toJson(String transcript, Agents.Result r) {
        try { return json.writeValueAsString(Map.of(
            "transcript", transcript, "reply", r.reply(), "intent", r.intent().name())); }
        catch (Exception e) { return "{}"; }
    }
}
