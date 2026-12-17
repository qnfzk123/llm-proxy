package com.portfolio.llm_proxy.provider;

public record LlmResult(
        String answer,
        int promptTokens,
        int completionTokens,
        long latencyMs
) {
}
