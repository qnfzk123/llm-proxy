package com.portfolio.llm_proxy.provider;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;

@Component
public class GeminiProvider implements LlmProvider {

    private final RestClient restClient;
    private final String apiKey;

    public GeminiProvider(
            @Value("${llm.gemini.api-key}") String apiKey,
            @Value("${llm.gemini.base-url}") String baseUrl

    ) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(30));

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
        this.apiKey = apiKey;
    }

    @Override
    public boolean supports(String modelName) {
        if (modelName == null){
            return false;
        }
        return  modelName.startsWith("gemini-");
    }

    @Override
    public LlmResult generate(String modelName, String prompt) {
        GeminiRequest requestBody = new GeminiRequest(
                List.of(new Content(List.of(new Part(prompt))))
        );

        long startTime = System.currentTimeMillis();

        GeminiResponse response = restClient.post()
                .uri("/models/{model}:generateContent", modelName)
                .header("x-goog-api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody)
                .retrieve()
                .body(GeminiResponse.class);

        long latencyMs = System.currentTimeMillis() - startTime;

        if (response == null || response.candidates() == null || response.candidates().isEmpty()) {
            throw new IllegalStateException("Gemini API로부터 유효한 응답을 받지 못했습니다.");
        }

        String answer = response.candidates().get(0).content().parts().get(0).text();
        int promptTokens = response.usageMetadata() != null ? response.usageMetadata().promptTokenCount() : 0;
        int completionTokens = response.usageMetadata() != null ? response.usageMetadata().candidatesTokenCount() : 0;

        return new LlmResult(answer, promptTokens, completionTokens, latencyMs);
    }

    // --- Gemini 네이티브 요청/응답 DTO ---
    private record GeminiRequest(List<Content> contents) {}
    private record Content(List<Part> parts) {}
    private record Part(String text) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record GeminiResponse(List<Candidate> candidates, UsageMetadata usageMetadata) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Candidate(Content content) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record UsageMetadata(int promptTokenCount, int candidatesTokenCount) {}
}