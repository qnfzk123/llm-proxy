package com.portfolio.llm_proxy.provider;

public interface LlmProvider {
    boolean supports(String modelName);
    LlmResult generate(String modelName, String prompt);
}
