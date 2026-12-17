package com.portfolio.llm_proxy.provider;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class LlmProviderRouter {
    private final List<LlmProvider> providers;

    public LlmResult route(String modelName, String prompt){
        if (modelName == null || modelName.isBlank()){
            throw  new IllegalArgumentException("호출할 AI 모델명(modelName)이 비어 있습니다.");
        }
        return providers.stream()
                .filter(provider -> provider.supports(modelName))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("지원하지 않는 AI 모델입니다: " + modelName))
                .generate(modelName, prompt);
    }
}
