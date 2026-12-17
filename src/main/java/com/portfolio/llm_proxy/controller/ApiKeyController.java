package com.portfolio.llm_proxy.controller;

import com.portfolio.llm_proxy.domain.ApiKey;
import com.portfolio.llm_proxy.dto.ApiKeyCreateRequest;
import com.portfolio.llm_proxy.dto.ApiKeyResponse;
import com.portfolio.llm_proxy.service.ApiKeyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * [API 키 관리 REST 컨트롤러]
 * - 역할: 외부 클라이언트(Postman, 사내 서비스 등)의 HTTP 요청을 받아 검증 후 Service 계층으로 위임하고,
 *         처리 결과를 표준 HTTP 상태 코드와 JSON 응답(DTO)으로 반환합니다.
 * - 원칙: 컨트롤러는 비즈니스 로직이나 DB 접근을 직접 수행하지 않고 오직 '요청/응답 통역'만 담당합니다.
 */
@RestController // @Controller + @ResponseBody 결합: 뷰(HTML)가 아닌 순수 데이터(JSON)를 응답 본문에 담아 반환
@RequestMapping("/api/keys") // 이 클래스 내부의 모든 API 경로 앞에 공통 URL(/api/keys)을 자동 부여
@RequiredArgsConstructor // final이 붙은 apiKeyService 필드의 생성자를 자동 생성하여 안전하게 의존성 주입
public class ApiKeyController {

    private final ApiKeyService apiKeyService;

    /**
     * =========================================================================
     * 1. 신규 API 키 발급 엔드포인트
     * - HTTP Method & URL : POST /api/keys
     * - Request Body (JSON): { "clientName": "백엔드개발팀", "monthlyTokenLimit": 1000000 }
     * - Response           : 201 Created + 발급된 API 키 정보(ApiKeyResponse)
     * =========================================================================
     */
    @PostMapping // HTTP POST 요청 매핑 (새로운 리소스 생성 시 사용하는 RESTful 표준 메서드)
    public ResponseEntity<ApiKeyResponse> createApiKey(
            @RequestBody ApiKeyCreateRequest request // 클라이언트가 보낸 JSON 본문을 읽어 자바 DTO 객체로 자동 변환(역직렬화)
    ) {
        // 1단계: 실제 키 생성 및 DB 저장 로직은 Service 계층에 위임
        ApiKey createdKey = apiKeyService.issueApiKey(
                request.getClientName(),
                request.getMonthlyTokenLimit()
        );

        // 2단계: 엔티티(ApiKey)를 그대로 노출하지 않고 응답 전용 DTO(ApiKeyResponse)로 안전하게 변환
        ApiKeyResponse response = ApiKeyResponse.from(createdKey);

        // 3단계: 리소스 생성 성공을 명확히 알리는 HTTP 201(Created) 상태 코드와 함께 응답 본문 반환
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * =========================================================================
     * 2. API 키 유효성 및 잔여 토큰 사용량 조회 엔드포인트
     * - HTTP Method & URL : GET /api/keys/{keyValue}
     * - Path Variable      : URL 경로에 포함된 실제 API 키 문자열 (예: sk-corp-xxxx...)
     * - Response           : 200 OK + 키 상태 및 월간 누적 사용량(ApiKeyResponse)
     * =========================================================================
     */
    @GetMapping("/{keyValue}") // HTTP GET 요청 매핑 (데이터 변경 없이 단순 조회 시 사용)
    public ResponseEntity<ApiKeyResponse> getApiKeyInfo(
            @PathVariable String keyValue // URL 경로 중 {keyValue} 자리에 들어온 값을 String 변수로 추출
    ) {
        // 1단계: 키 존재 여부, 활성화 상태, 한도 초과 여부를 검증하며 ApiKey 엔티티 조회
        ApiKey apiKey = apiKeyService.validateApiKey(keyValue);

        // 2단계: 조회된 엔티티를 응답 DTO로 변환
        ApiKeyResponse response = ApiKeyResponse.from(apiKey);

        // 2단계: 조회된 엔티티를 응답 DTO로 변환 후 HTTP 200(OK) 상태 코드와 함께 반환
        return ResponseEntity.ok(response);
    }
}
