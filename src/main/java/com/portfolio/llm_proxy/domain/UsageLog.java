package com.portfolio.llm_proxy.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "usage_log", indexes = {
        @Index(name = "idx_usage_created_at", columnList = "createdAt"),
        @Index(name = "idx_usage_client_name", columnList = "clientName")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UsageLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id; // 기본키 아이디

    @Column(nullable = false, length = 50)
    private String clientName; // 사용한 부서명

    @Column(nullable = false, length = 50)
    private String modelName; // 호출 한 AI 모델명

    @Column(nullable = false)
    private Integer promptTokens; // 질문 토큰 수

    @Column(nullable = false)
    private  Integer completionTokens; // 답변 토큰 수

    @Column(nullable = false)
    private Integer totalTokens; // 총 토큰 수 (질문 토큰수 + 답변 토큰수 자동계산)

    @Column(nullable = false, precision = 10, scale = 6) //
    private BigDecimal calculatedCostUsd; // 달러 비용

    @Column(nullable = false)
    private Long latencyMs;  // 응답 소요 시간(ms)

    @Column(nullable = false)
    private LocalDateTime createdAt; // 호출 일시

    @Builder
    public UsageLog(String clientName, String modelName,Integer promptTokens,
                          Integer completionTokens,BigDecimal calculatedCostUsd,Long latencyMs){
        this.clientName = clientName;
        this.modelName = modelName;
        this.promptTokens = promptTokens;
        this.completionTokens = completionTokens;
        this.totalTokens = promptTokens + completionTokens;
        this.calculatedCostUsd = calculatedCostUsd;
        this.latencyMs = latencyMs;
        this.createdAt = LocalDateTime.now();
    }

}


