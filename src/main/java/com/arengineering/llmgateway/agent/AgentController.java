package com.arengineering.llmgateway.agent;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/agent")
public class AgentController {
    private final Agents.Orchestrator orchestrator;
    public AgentController(Agents.Orchestrator orchestrator) { this.orchestrator = orchestrator; }
    public record Request(@NotBlank String message) {}
    @PostMapping
    public Mono<Agents.Result> handle(@Valid @RequestBody Request request) {
        return orchestrator.handle(request.message());
    }
}
