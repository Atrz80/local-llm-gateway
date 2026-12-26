package com.arengineering.llmgateway.agent;

import com.arengineering.llmgateway.config.GatewayProperties;
import com.arengineering.llmgateway.service.OllamaClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import java.util.List;

/**
 * Small single-purpose agents. Each is a plain Spring component with a token
 * budget; the orchestrator wires them. No agent framework: the whole flow is
 * readable in one file and adds zero dependencies.
 */
public final class Agents {
    private Agents() {}
    public record Result(String reply, Intent intent, List<String> agentsUsed, String model) {}

    /** Rules first; tiny-model classification only for long, ambiguous input. */
    @Component public static class RouterAgent {
        private final OllamaClient ollama; private final GatewayProperties props;
        public RouterAgent(OllamaClient ollama, GatewayProperties props) { this.ollama = ollama; this.props = props; }
        public Mono<Intent> route(String message) {
            if (!RuleRouter.ambiguous(message)) return Mono.just(RuleRouter.route(message));
            return ollama.complete(props.ollama().smallModel(),
                    "Classify as CHAT, TOOL or PLAN. Reply with one word.", TokenBudget.trim(message, 120), 4)
                .map(out -> { try { return Intent.valueOf(out.trim().toUpperCase()); }
                              catch (RuntimeException e) { return Intent.CHAT; } })
                .onErrorReturn(Intent.CHAT);
        }
    }

    /** Produces a short plan with the small model; never executes anything itself. */
    @Component public static class PlannerAgent {
        private final OllamaClient ollama; private final GatewayProperties props;
        public PlannerAgent(OllamaClient ollama, GatewayProperties props) { this.ollama = ollama; this.props = props; }
        public Mono<String> plan(String message) {
            return ollama.complete(props.ollama().smallModel(),
                "Write a numbered plan, max 5 short steps. No preamble.",
                TokenBudget.trim(message, props.agents().maxContextTokens() / 2), 160)
                .onErrorReturn("");
        }
    }

    /** Runs the first matching local tool. Deterministic and free. */
    @Component public static class ToolAgent {
        private final List<Tool> tools;
        public ToolAgent(List<Tool> tools) { this.tools = tools; }
        public Mono<String> run(String message) {
            return tools.stream().filter(t -> t.supports(message)).findFirst()
                .map(t -> t.execute(message))
                .orElseGet(() -> Mono.just("No local tool matches that request."));
        }
    }

    /**
     * Final answer. Small model by default; escalates to the large model only
     * for long input or plans, which is where quality actually pays for RAM.
     */
    @Component public static class ResponderAgent {
        private final OllamaClient ollama; private final GatewayProperties props;
        public ResponderAgent(OllamaClient ollama, GatewayProperties props) { this.ollama = ollama; this.props = props; }
        public String modelFor(String message, Intent intent) {
            boolean escalate = intent == Intent.PLAN || TokenBudget.estimate(message) > 400;
            return escalate ? props.ollama().largeModel() : props.ollama().smallModel();
        }
        public Mono<String> respond(String message, String context, Intent intent) {
            String system = "Answer briefly and directly." + (context.isBlank() ? "" : "\nContext:\n" + context);
            return ollama.complete(modelFor(message, intent), system,
                TokenBudget.trim(message, props.agents().maxContextTokens()), props.agents().maxReplyTokens());
        }
    }

    /** Router -> (tool | planner) -> responder, with a trace of who ran. */
    @Component public static class Orchestrator {
        private final RouterAgent router; private final PlannerAgent planner;
        private final ToolAgent tools; private final ResponderAgent responder;
        public Orchestrator(RouterAgent router, PlannerAgent planner, ToolAgent tools, ResponderAgent responder) {
            this.router = router; this.planner = planner; this.tools = tools; this.responder = responder;
        }
        public Mono<Result> handle(String message) {
            return router.route(message).flatMap(intent -> switch (intent) {
                case TOOL -> tools.run(message)
                    .map(reply -> new Result(reply, intent, List.of("router", "tool"), "none"));
                case PLAN -> planner.plan(message)
                    .flatMap(plan -> responder.respond(message, plan, intent)
                        .map(reply -> new Result(reply, intent, List.of("router", "planner", "responder"),
                                responder.modelFor(message, intent))));
                case CHAT -> responder.respond(message, "", intent)
                    .map(reply -> new Result(reply, intent, List.of("router", "responder"),
                            responder.modelFor(message, intent)));
            });
        }
    }
}
