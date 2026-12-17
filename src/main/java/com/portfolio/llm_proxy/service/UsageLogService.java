package com.portfolio.llm_proxy.service;

import com.portfolio.llm_proxy.domain.ApiKey;
import com.portfolio.llm_proxy.domain.UsageLog;
import com.portfolio.llm_proxy.repository.UsageLogRepository;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service // 스프링이 이 클래스를 비즈니스 로직(비용 계산 및 사용량 로그 기록) 담당 빈으로 관리
@RequiredArgsConstructor // final 필드의 생성자를 자동 생성하여 안전하게 의존성 주입(생성자 주입)
@Transactional(readOnly = true) // 기본적으로 읽기 전용 트랜잭션 적용 (조회 성능 최적화)
public class UsageLogService {

    private final UsageLogRepository usageLogRepository;
    private final ApiKeyService apiKeyService;

    // LLM 업계 표준 과금 기준 단위(100만 토큰당 가격)를 상수로 선언
    // - 매직 넘버 방지(가독성) + 호출될 때마다 객체가 새로 생성되는 메모리 낭비 차단
    private static final BigDecimal ONE_MILLION = new BigDecimal("1000000");

    /**
     * 1. 모델별 토큰 단가 기반 비용 계산
     */
    public static BigDecimal calculateCost(String modelName, int promptTokens, int completionTokens) {

        // 1단계: 모델별 [입력(Prompt) 단가, 출력(Completion) 단가] 매핑 (100만 토큰당 USD 기준)
        // - AI가 답변을 생성할 때 연산 자원을 더 많이 쓰므로 출력 단가가 입력보다 비싸게 책정됨
        BigDecimal[] rates = switch (modelName){
            // Google Gemini 모델 공식 단가
            case "gemini-3.5-flash-lite" -> new BigDecimal[]{new BigDecimal("0.10"), new BigDecimal("0.40")};
            case "gemini-2.5-pro" -> new BigDecimal[]{new BigDecimal("1.25"), new BigDecimal("10.00")};
            case "gemini-2.5-flash" -> new BigDecimal[]{new BigDecimal("0.30"), new BigDecimal("2.50")};

            // Groq (openai/gpt-oss) 모델 단가
            case "openai/gpt-oss-20b" -> new BigDecimal[]{new BigDecimal("0.17"), new BigDecimal("0.36")};
            case "openai/gpt-oss-120b" -> new BigDecimal[]{new BigDecimal("0.33"), new BigDecimal("0.71")};
            case "qwen/qwen3.8-27b" -> new BigDecimal[]{new BigDecimal("0.80"), new BigDecimal("4.00")};

            // 사전에 등록되지 않은 신규/기타 모델이 들어올 경우를 대비한 기본 단가 방어 로직
            default -> new BigDecimal[]{new BigDecimal("0.50"), new BigDecimal("2.00")};
        };

        BigDecimal promptRate = rates[0];       // 질문(입력) 100만 토큰당 단가
        BigDecimal completionRate = rates[1];   // 답변(출력) 100만 토큰당 단가

        // 2단계: 질문(입력) 토큰 비용 계산 = (사용한 입력 토큰 / 1,000,000) * 입력 단가
        // - BigDecimal 나눗셈은 무한소수(1/3 등) 발생 시 ArithmeticException이 터지므로
        //   반드시 중간 계산 정밀도(scale = 8)와 반올림 방식(RoundingMode.HALF_UP)을 명시해야 함
        BigDecimal promptCost = BigDecimal.valueOf(promptTokens)
                .divide(ONE_MILLION, 8, RoundingMode.HALF_UP)
                .multiply(promptRate);

        // 3단계: 답변(출력) 토큰 비용 계산 = (사용한 출력 토큰 / 1,000,000) * 출력 단가
        BigDecimal completionCost = BigDecimal.valueOf(completionTokens)
                .divide(ONE_MILLION, 8 ,RoundingMode.HALF_UP)
                .multiply(completionRate);

        // 4단계: 입력 비용 + 출력 비용 합산 후, DB 컬럼 스펙(scale = 6)에 맞춰 소수점 6자리로 최종 반올림
        return promptCost.add(completionCost).setScale(6, RoundingMode.HALF_UP);
    }

    /**
     * 2. LLM 호출 내역(UsageLog) 저장 및 API 키 누적 사용량 동시 갱신
     * - 두 DB 작업(로그 INSERT + 키 사용량 update) 이 하나의 트랜잭션으로 묶여 원자성(All or Nothing) 보장
     */
    @Transactional // DB 쓰기(INSERT/UPDATE) 작업이므로 readOnly = true 해제
    public UsageLog recordUsage(String keyValue, String modelName, int promptTokens, int completionTokens , long latencyMs){

        // 1단계: API 키 유효성 검증 (존재 여부, 활성화 상태, 월간 한도 초과 여부 체크)
        ApiKey apiKey = apiKeyService.validateApiKey(keyValue);

        // 2단계: 위에서 만든 계산기로 이번 호출의 USD 비용 산출
        BigDecimal costUsd = calculateCost(modelName, promptTokens, completionTokens);
        long totalTokens = (long) promptTokens + completionTokens;

        // 3단계: API 키의 월간 누적 토큰 사용량 증가 (JPA Dirty Checking으로 트랜잭션 종료 시 자동 UPDATE)
        apiKeyService.consumeTokens(keyValue, totalTokens);

        // 4단계: 사용 내역 영수증(UsageLog 엔티티) 생성 및 DB 저장(INSERT)
        UsageLog usagelog = UsageLog.builder()
                .clientName(apiKey.getClientName())
                .modelName(modelName)
                .promptTokens(promptTokens)
                .completionTokens(completionTokens)
                .calculatedCostUsd(costUsd)
                .latencyMs(latencyMs)
                .build();

        return usageLogRepository.save(usagelog);

    }
}
