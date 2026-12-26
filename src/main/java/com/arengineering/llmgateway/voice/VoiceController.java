package com.arengineering.llmgateway.voice;

import com.arengineering.llmgateway.agent.Agents;
import org.springframework.http.*;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import java.util.Base64;
import java.util.Map;

@RestController
@RequestMapping("/api/voice")
public class VoiceController {
    private final VoiceServices.SpeechToText stt;
    private final VoiceServices.TextToSpeech tts;
    private final Agents.Orchestrator orchestrator;
    public VoiceController(VoiceServices.SpeechToText stt, VoiceServices.TextToSpeech tts,
                           Agents.Orchestrator orchestrator) {
        this.stt = stt; this.tts = tts; this.orchestrator = orchestrator;
    }

    public record VoiceReply(String transcript, String reply, String intent,
                             java.util.List<String> agentsUsed, String audioBase64) {}
    public record TtsRequest(String text) {}

    @GetMapping("/status")
    public Map<String, Boolean> status() {
        return Map.of("stt", stt.available(), "tts", tts.available());
    }

    /** Audio in -> agents -> text reply, plus spoken reply when Piper is configured. */
    @PostMapping(value = "/chat", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Mono<VoiceReply> chat(@RequestPart("file") FilePart file) {
        if (!stt.available())
            return Mono.error(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Voice disabled: set VOICE_ENABLED=true and run whisper-server, or use POST /api/agent with text"));
        return file.content().reduce(new java.io.ByteArrayOutputStream(), (out, buf) -> {
                byte[] bytes = new byte[buf.readableByteCount()]; buf.read(bytes); out.writeBytes(bytes); return out;
            }).map(java.io.ByteArrayOutputStream::toByteArray)
            .flatMap(stt::transcribe)
            .flatMap(transcript -> orchestrator.handle(transcript)
                .flatMap(result -> speak(result.reply())
                    .map(audio -> new VoiceReply(transcript, result.reply(), result.intent().name(),
                            result.agentsUsed(), audio))));
    }

    @PostMapping(value = "/tts", produces = "audio/wav")
    public Mono<ResponseEntity<byte[]>> tts(@RequestBody TtsRequest request) {
        if (!tts.available())
            return Mono.error(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "TTS disabled: set VOICE_ENABLED=true and PIPER_MODEL"));
        return tts.synthesize(request.text())
            .map(wav -> ResponseEntity.ok().contentType(MediaType.parseMediaType("audio/wav")).body(wav));
    }

    /** TTS failure must never lose the text answer. */
    private Mono<String> speak(String reply) {
        if (!tts.available()) return Mono.just("");
        return tts.synthesize(reply)
            .map(wav -> Base64.getEncoder().encodeToString(wav))
            .onErrorReturn("");
    }
}
