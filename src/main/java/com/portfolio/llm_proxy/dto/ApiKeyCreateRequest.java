package com.portfolio.llm_proxy.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * [신규 API 키 발급 요청 DTO]
 * - 클라이언트가 POST /api/keys 요청 시 보내는 JSON 본문(Body)을 매핑합니다.
 * - DB 엔티티(ApiKey)를 직접 노출하지 않고, 외부에서 입력받을 필드만 안전하게 제한합니다.
 */
@Getter
@NoArgsConstructor
public class ApiKeyCreateRequest {
    // API 키를 발급받을 사내 부서 또는 서비스 이름 (예: "백엔드개발팀")
    private String clientName;
    // 해당 부서에 할당할 월간 최대 허용 토큰 한도 (예: 1000000)
    private Long monthlyTokenLimit; // 월간 토큰 한도 (예: 1000000)

}
