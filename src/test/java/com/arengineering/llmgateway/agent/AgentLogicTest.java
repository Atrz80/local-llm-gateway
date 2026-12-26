package com.arengineering.llmgateway.agent;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AgentLogicTest {
    @Test void rulesRouteToolsWithoutAnLlm() {
        assertEquals(Intent.TOOL, RuleRouter.route("what time is it?"));
        assertEquals(Intent.TOOL, RuleRouter.route("calculate 12 * 7"));
        assertEquals(Intent.CHAT, RuleRouter.route("hello there"));
        assertFalse(RuleRouter.ambiguous("hello there"));
    }
    @Test void tokenBudgetTrims() {
        String text = "a".repeat(4000);
        assertEquals(1000, TokenBudget.estimate(text));
        assertEquals(400, TokenBudget.trim(text, 100).length());
        assertEquals(400, TokenBudget.trimTail(text, 100).length());
    }
    @Test void calculatorIsSafeAndCorrect() {
        var tool = new Tools.CalculatorTool();
        assertTrue(tool.supports("2 + 3 * 4"));
        assertEquals("2 + 3 * 4 = 14", tool.execute("2 + 3 * 4").block());
        assertEquals("(2 + 3) * 4 = 20", tool.execute("(2 + 3) * 4").block());
    }
    @Test void notesRoundTrip() {
        var tool = new Tools.NotesTool();
        assertEquals("Noted.", tool.execute("note: buy milk").block());
        assertTrue(tool.execute("list notes").block().contains("buy milk"));
    }
}
