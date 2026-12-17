package com.portfolio.llm_proxy.provider;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;

@Component
public class GroqProvider implements LlmProvider{

    private final RestClient restClient;
    private final String apiKey;

    public GroqProvider(
            @Value("${llm.groq.api-key}") String apiKey,
            @Value("${llm.groq.base-url}") String baseUrl
    ){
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
    public boolean supports(String modelName){
        if (modelName == null){
            return false;
        }
        return modelName.startsWith("openai/gpt-oss-")
                || modelName.startsWith("qwen");

    }
    @Override
    public LlmResult generate(String modelName, String prompt){
        GroqRequest requestBody = new GroqRequest(
                modelName,
                List.of(new Message("user", prompt))
        );

        long startTime = System.currentTimeMillis();

        GroqResponse response = restClient.post()
                .uri("/chat/completions")
                .headers(headers -> headers.setBearerAuth(apiKey))
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody)
                .retrieve()
                .body(GroqResponse.class);

        long latencyMs = System.currentTimeMillis() - startTime;

        if (response == null || response.choices() == null || response.choices().isEmpty()){
            throw new IllegalStateException("Groq APU로부터 유효한 응답을 받지 못했습니다.");
        }

        String answer = response.choices().get(0).message().content();
        int promptTokens = response.usage() != null ? response.usage().promptTokens() : 0;
        int completionTokens = response.usage() != null ? response.usage().completionTokens() : 0;

        return  new LlmResult(answer, promptTokens, completionTokens,latencyMs);
    }

    private record  GroqRequest(String model, List<Message> messages){}
    private record  Message(String role, String content){}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record GroqResponse(List<Choice> choices, Usage usage){}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Choice(Message message) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Usage(
            @JsonProperty("prompt_tokens") int promptTokens,
            @JsonProperty("completion_tokens") int completionTokens
    ){}


}
