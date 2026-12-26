package com.arengineering.llmgateway.agent;

import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;

/** Built-in local tools: no network, no shell, no cost. */
public final class Tools {
    private Tools() {}

    @Component public static class TimeTool implements Tool {
        public String name() { return "time"; }
        public boolean supports(String m) { return m.toLowerCase(Locale.ROOT).matches(".*\\b(time|date)\\b.*"); }
        public Mono<String> execute(String m) {
            return Mono.just(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
        }
    }

    @Component public static class CalculatorTool implements Tool {
        public String name() { return "calculator"; }
        public boolean supports(String m) { return m.matches(".*[0-9]\\s*[-+*/x()]\\s*[0-9].*"); }
        public Mono<String> execute(String m) {
            String expr = m.replaceAll("[^0-9+\\-*/(). ]", " ").trim();
            try { return Mono.just(expr + " = " + trim(Calc.eval(expr))); }
            catch (RuntimeException e) { return Mono.just("I could not parse that calculation."); }
        }
        private static String trim(double v) { return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v); }
    }

    @Component public static class NotesTool implements Tool {
        private final ConcurrentLinkedQueue<String> notes = new ConcurrentLinkedQueue<>();
        public String name() { return "notes"; }
        public boolean supports(String m) { return m.toLowerCase(Locale.ROOT).matches(".*\\b(note|remember|notes)\\b.*"); }
        public Mono<String> execute(String m) {
            String lower = m.toLowerCase(Locale.ROOT);
            if (lower.contains("list") || lower.contains("show"))
                return Mono.just(notes.isEmpty() ? "No notes yet." : String.join("\n- ", notes));
            notes.add(m); if (notes.size() > 100) notes.poll();
            return Mono.just("Noted.");
        }
        public List<String> all() { return List.copyOf(notes); }
    }

    /** Recursive-descent arithmetic parser: numbers, + - * / and parentheses only. */
    static final class Calc {
        private final String s; private int i;
        private Calc(String s) { this.s = s; }
        static double eval(String s) { Calc c = new Calc(s); double v = c.expr(); c.ws(); if (c.i < c.s.length()) throw new IllegalArgumentException(); return v; }
        private double expr() { double v = term(); while (eat('+') || eat('-')) { boolean plus = s.charAt(i - 1) == '+'; double r = term(); v = plus ? v + r : v - r; } return v; }
        private double term() { double v = factor(); while (eat('*') || eat('/')) { boolean mul = s.charAt(i - 1) == '*'; double r = factor(); v = mul ? v * r : v / r; } return v; }
        private double factor() {
            if (eat('(')) { double v = expr(); if (!eat(')')) throw new IllegalArgumentException(); return v; }
            if (eat('-')) return -factor();
            ws(); int start = i;
            while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
            if (start == i) throw new IllegalArgumentException();
            return Double.parseDouble(s.substring(start, i));
        }
        private boolean eat(char c) { ws(); if (i < s.length() && s.charAt(i) == c) { i++; return true; } return false; }
        private void ws() { while (i < s.length() && s.charAt(i) == ' ') i++; }
    }
}
