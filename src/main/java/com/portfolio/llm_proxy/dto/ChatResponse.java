package com.portfolio.llm_proxy.dto;

import com.portfolio.llm_proxy.domain.UsageLog;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@Builder
public class ChatResponse {
    private String modelName;          // 실제 사용된 모델명
    private String answer;             // AI 모델의 응답 텍스트
    private Integer promptTokens;      // 질문 토큰 수
    private Integer completionTokens;  // 답변 토큰 수
    private Integer totalTokens;       // 총 사용 토큰 수
    private BigDecimal costUsd;        // 이번 호출로 정산된 비용 (USD)
    private Long latencyMs;            // 응답 소요 시간 (ms)

    public static ChatResponse of(String answer, UsageLog usageLog){
        return ChatResponse.builder()
                .modelName(usageLog.getModelName())
                .answer(answer)
                .promptTokens(usageLog.getPromptTokens())
                .completionTokens(usageLog.getPromptTokens())
                .totalTokens(usageLog.getTotalTokens())
                .costUsd(usageLog.getCalculatedCostUsd())
                .latencyMs(usageLog.getLatencyMs())
                .build();
    }
}
