package com.arengineering.llmgateway.agent;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Zero-cost intent routing. Rules run first; the small LLM is only consulted
 * when no rule matches and the message looks like a task, not small talk.
 */
public final class RuleRouter {
    private static final Pattern TOOL = Pattern.compile(
        "\\b(time|date|calculate|how much is|note|remember)\\b|[0-9]\\s*[-+*/x]\\s*[0-9]");
    private static final Pattern PLAN = Pattern.compile(
        "\\b(plan|steps|organize|how (do|to))\\b");
    private RuleRouter() {}
    public static Intent route(String message) {
        String m = message.toLowerCase(Locale.ROOT);
        if (TOOL.matcher(m).find()) return Intent.TOOL;
        if (PLAN.matcher(m).find() && m.length() > 40) return Intent.PLAN;
        return Intent.CHAT;
    }
    /** True when rules are unsure and a tiny classification call is worth its cost. */
    public static boolean ambiguous(String message) {
        return route(message) == Intent.CHAT && message.length() > 160;
    }
}
