package com.arengineering.llmgateway.agent;
import reactor.core.publisher.Mono;
/** A safe, local capability. Add one by implementing this and registering a @Component. */
public interface Tool {
    String name();
    boolean supports(String message);
    Mono<String> execute(String message);
}
