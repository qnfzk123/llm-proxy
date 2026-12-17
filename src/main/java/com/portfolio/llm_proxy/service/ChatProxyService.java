package com.portfolio.llm_proxy.service;

import com.portfolio.llm_proxy.domain.ApiKey;
import com.portfolio.llm_proxy.domain.UsageLog;
import com.portfolio.llm_proxy.dto.ChatRequest;
import com.portfolio.llm_proxy.dto.ChatResponse;
import com.portfolio.llm_proxy.provider.LlmProviderRouter;
import com.portfolio.llm_proxy.provider.LlmResult;
import com.portfolio.llm_proxy.repository.ApiKeyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ChatProxyService {

    private final ApiKeyService apiKeyService;
    private final UsageLogService usageLogService;
    // [추가 1] 실시간 대시보드(Live Tail)로 로그를 쏴주기 위한 SSE 방송 컴포넌트 주입
    private final SseEmitters sseEmitters;
    private final ApiKeyRepository apiKeyRepository;
    private final LlmProviderRouter llmProviderRouter;
    private final PromptCacheService promptCacheService;

    /**
     * LLM 프록시 호출 및 사용량·비용 정산 실행
     */
    public ChatResponse chat(String apiKeyValue, ChatRequest request) {
        // 1단계: 외부 LLM 호출 전 API 키 유효성 및 한도 초과 여부 사전 검증 (과금 방어)
        //int promptTokens = Math.max(10, request.getPrompt().length() * 2);
        // int estimatedMinimumTotalTokens = promptTokens + 200;

        try {
            apiKeyService.validateApiKey(apiKeyValue);
        } catch (RuntimeException e) {
            // 차단된 요청도 실시간 관제(Live Tail)에 표시하기 위해 부서명 조회 후 BLOCKED 로그 방송
            String clientName = apiKeyRepository.findByKeyValue(apiKeyValue)
                    .map(ApiKey::getClientName)
                    .orElse("UNKNOWN");

            Map<String, Object> blockedLog = new LinkedHashMap<>();
            blockedLog.put("time", LocalDateTime.now().toString());
            blockedLog.put("status", "BLOCKED");
            blockedLog.put("clientName", clientName);
            blockedLog.put("model", request.getModelName());
            blockedLog.put("tokens", 0);
            blockedLog.put("costUsd", 0);
            blockedLog.put("latencyMs", 0);
            sseEmitters.broadcastLog(blockedLog);

            // 클라이언트에게는 기존처럼 차단 예외 반환
            throw e;

        }

        // [추가] 2단계: 프롬프트 응답 캐시 조회 (HIT 시 외부 API 호출 스킵 & 비용 $0)
        long cacheStart = System.currentTimeMillis();
        Optional<String> cachedAnswer = promptCacheService.getCachedResponse(
                request.getModelName(), request.getPrompt()
        );

        if (cachedAnswer.isPresent()) {
            long cacheLatencyMs = System.currentTimeMillis() - cacheStart;

            UsageLog cachedLog = usageLogService.recordUsage(
                    apiKeyValue,
                    request.getModelName(),
                    0,
                    0,
                    cacheLatencyMs
            );

            broadcastLiveLog(cachedLog, "CACHED");
            return ChatResponse.of(cachedAnswer.get(), cachedLog);
        }
            // 3단계: 실제 외부 LLM API 호출 및 응답·토큰·지연시간 수신
            //long startTime = System.currentTimeMillis();

            LlmResult llmresult = llmProviderRouter.route(request.getModelName(), request.getPrompt());

//            String mockAnswer = simulateLlmCall(request.getModelName(), request.getPrompt());
//
//            long endTime = System.currentTimeMillis();
//            long latencyMs = endTime - startTime;
        // [추가] 4단계: 응답 캐시 저장
        promptCacheService.saveResponse(request.getModelName(), request.getPrompt(), llmresult.answer());

        // 5단계: 실제 토큰 수와 지연시간으로 DB 정산 및 키 사용량 차감
        UsageLog savedLog = usageLogService.recordUsage(
                apiKeyValue,
                request.getModelName(),
                llmresult.promptTokens(),
                llmresult.completionTokens(),
                llmresult.latencyMs()

        );



//            //int promptTokens = Math.max(10, request.getPrompt().length() * 2);
//            int completionTokens = Math.max(20, mockAnswer.length() * 2);
//
//            // 4단계: 사용량 영수증(UsageLog) DB 저장 + 비용 계산 + API 키 월간 누적 토큰 차감
//            UsageLog savedLog = usageLogService.recordUsage(
//                    apiKeyValue,
//                    request.getModelName(),
//                    request.promptTokens,
//                    completionTokens,
//                    latencyMs
//            );

            // [추가 2] 4단계: DB 저장이 끝난 직후, 접속 중인 모든 관리자 대시보드에 실시간 로그 방송
//            Map<String, Object> liveLog = new LinkedHashMap<>();
//            liveLog.put("time", savedLog.getCreatedAt().toString());
//            liveLog.put("status", "SUCCESS");
//            liveLog.put("clientName", savedLog.getClientName());
//            liveLog.put("model", savedLog.getModelName());
//            liveLog.put("tokens", savedLog.getTotalTokens());
//            liveLog.put("costUsd", savedLog.getCalculatedCostUsd());
//            liveLog.put("latencyMs", savedLog.getLatencyMs());
//            sseEmitters.broadcastLog(liveLog);

            // 6단계: AI 답변과 정산 결과를 합쳐 응답 DTO 반환
            broadcastLiveLog(savedLog, "SUCCESS");
            return ChatResponse.of(llmresult.answer(), savedLog);
        }

    private void broadcastLiveLog(UsageLog log, String status) {
        Map<String, Object> liveLog = new LinkedHashMap<>();
        liveLog.put("time", log.getCreatedAt().toString());
        liveLog.put("status", status);
        liveLog.put("clientName", log.getClientName());
        liveLog.put("model", log.getModelName());
        liveLog.put("tokens", log.getTotalTokens());
        liveLog.put("costUsd", log.getCalculatedCostUsd());
        liveLog.put("latencyMs", log.getLatencyMs());
        sseEmitters.broadcastLog(liveLog);
    }


    /**
     * [Mock 시뮬레이터] 실제 외부 LLM 호출 대신 약간의 네트워크 지연(0.1~0.4초)과 가짜 답변 생성
     * - 추후 실제 Gemini / OpenAI API 연동 시 이 메서드 내부만 WebClient/RestClient 코드로 교체하면 됨
     */
//    private String simulateLlmCall(String model, String prompt) {
//        try {
//            // 실제 AI API 통신 지연 시간 시뮬레이션 (100ms ~ 400ms 랜덤 대기)
//            long simulatedDelay = ThreadLocalRandom.current().nextLong(100, 401);
//            Thread.sleep(simulatedDelay);
//        } catch (InterruptedException e){
//            Thread.currentThread().interrupt();
//            throw new IllegalStateException("LLM 응답 대기중 인터럽트가 발생했습니다.",e);
//        }
//        return String.format("[%s 시뮬레이션 응답] 질문하신 '%s'에 대한 AI 분석 결과입니다. 프록시 서버를 통해 정상 처리되었습니다.",
//                model, prompt);
//    }
}
