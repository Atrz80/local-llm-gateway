package com.arengineering.llmgateway.agent;

/** Cheap token estimate (~4 chars/token): good enough to cap context without a tokenizer dependency. */
public final class TokenBudget {
    private TokenBudget() {}
    public static int estimate(String text) { return text == null ? 0 : (text.length() + 3) / 4; }
    public static String trim(String text, int maxTokens) {
        if (text == null || estimate(text) <= maxTokens) return text == null ? "" : text;
        return text.substring(0, Math.max(0, maxTokens * 4));
    }
    /** Keeps the most recent context that fits the budget. */
    public static String trimTail(String text, int maxTokens) {
        if (text == null || estimate(text) <= maxTokens) return text == null ? "" : text;
        return text.substring(text.length() - maxTokens * 4);
    }
}
