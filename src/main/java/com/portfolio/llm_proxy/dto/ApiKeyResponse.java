package com.portfolio.llm_proxy.dto;

import com.portfolio.llm_proxy.domain.ApiKey;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * [API 키 조회 및 발급 응답 DTO]
 * - 엔티티(ApiKey)를 그대로 반환할 때 발생하는 보안 노출 및 순환 참조 위험을 방지합니다.
 * - 클라이언트에게 보여줄 데이터 스펙만 명확히 정의합니다.
 */
@Getter
@Builder
public class ApiKeyResponse {
    private Long id;                      // 발급된 키 고유 번호
    private String keyValue;              // 실제 호출 시 헤더에 담아 보낼 인증 키 (sk-corp-...)
    private String clientName;            // 발급받은 부서명
    private Long monthlyTokenLimit;       // 월간 최대 허용 토큰 한도
    private Long currentMonthUsedTokens;  // 현재까지 사용한 누적 토큰 수
    private boolean active;               // 키 활성화 여부 (true: 사용 가능, false: 정지됨)
    private LocalDateTime createdAt;      // 키 발급 일시

    /**
     * [정적 팩토리 메서드: Entity -> DTO 변환기]
     * - 컨트롤러가 변환 로직을 일일이 알 필요 없이 ApiKeyResponse.from(apiKey) 한 줄로 깔끔하게 변환하도록 캡슐화
     */
    public static ApiKeyResponse from(ApiKey apiKey){
        return ApiKeyResponse.builder()
                .id(apiKey.getId())
                .keyValue(apiKey.getKeyValue())
                .clientName(apiKey.getClientName())
                .monthlyTokenLimit(apiKey.getMonthlyTokenLimit())
                .currentMonthUsedTokens(apiKey.getCurrentMonthUsedTokens())
                .active(apiKey.getActive())
                .createdAt(apiKey.getCreatedAt())
                .build();

    }
}
