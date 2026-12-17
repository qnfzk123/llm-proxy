package com.portfolio.llm_proxy.controller;

import com.portfolio.llm_proxy.domain.ApiKey;
import com.portfolio.llm_proxy.domain.UsageLog;
import com.portfolio.llm_proxy.repository.ApiKeyRepository;
import com.portfolio.llm_proxy.repository.UsageLogRepository;
import com.portfolio.llm_proxy.service.SseEmitters;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@RestController // 이 클래스의 모든 메서드 반환값을 JSON(또는 이벤트 스트림) 응답으로 직렬화
@RequestMapping("/api/admin") // 관리자 전용 대시보드 API 공통 경로 prefix
@RequiredArgsConstructor // final 필드에 대한 생성자 의존성 주입(DI) 자동 생성
public class AdminController {

    private final ApiKeyRepository apiKeyRepository;
    private final UsageLogRepository usageLogRepository;
    private final SseEmitters sseEmitters;

    // 1. 대시보드 초기 로딩 및 전체 통계 조회 API (GET /api/admin/stats)
    @GetMapping("/stats")
    public ResponseEntity<Object> getDashboardStats(
            @RequestParam(defaultValue = "all") String range,
            @RequestParam(required = false) String clientName
    ) {
        // DB에서 전체 사용 로그와 발급된 API 키 목록 조회
        List<UsageLog> allLogs = usageLogRepository.findAll();
        List<ApiKey> keys = apiKeyRepository.findAll();

        // 기간 및 부서 필터 적용
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime cutoff = switch (range) {
            case "1h" -> now.minusHours(1);
            case "24h" -> now.minusHours(24);
            case "7d" -> now.minusDays(7);
            default -> null;
        };

        List<UsageLog> filteredLogs = allLogs.stream()
                .filter(log -> cutoff == null || (log.getCreatedAt() != null && !log.getCreatedAt().isBefore(cutoff)))
                .filter(log -> clientName == null || clientName.isBlank() || "ALL".equalsIgnoreCase(clientName)
                        || clientName.equals(log.getClientName()))
                .toList();

        // [KPI 1] 총 누적 비용(USD): 금융/과금 오차를 막기 위해 BigDecimal로 정밀 합산
        BigDecimal totalCost = filteredLogs.stream()
                .map(UsageLog::getCalculatedCostUsd)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // [KPI 2] 총 처리 토큰 수 합산
        long totalTokens = filteredLogs.stream()
                .mapToLong(UsageLog::getTotalTokens)
                .sum();

        // [KPI 3] 평균 응답 지연시간(ms) 계산 (로그가 0건이면 0.0 반환)
        double avgLatency = filteredLogs.stream()
                .mapToLong(UsageLog::getLatencyMs)
                .average()
                .orElse(0.0);

        // [KPI 4] 현재 활성 상태(active == true)인 API 키 개수 카운트
        long activeKeys = keys.stream()
                .filter(key -> Boolean.TRUE.equals(key.getActive()))
                .count();

        // [차트 1] 부서(clientName)별 누적 비용 그룹화 집계
        Map<String, BigDecimal> costByClient = filteredLogs.stream()
                .collect(Collectors.groupingBy(
                        UsageLog::getClientName,
                        Collectors.reducing(BigDecimal.ZERO, UsageLog::getCalculatedCostUsd, BigDecimal::add)
                ));

        // [차트 2] AI 모델(modelName)별 호출 건수 그룹화 집계
        Map<String, Long> countByModel = filteredLogs.stream()
                .collect(Collectors.groupingBy(
                        UsageLog::getModelName,
                        Collectors.counting()
                ));

        // [신규] AI Studio 스타일 시계열(Time-Series) 집계 (Prompt vs Completion 토큰 + 평균 지연시간)
        DateTimeFormatter bucketFormatter = switch (range) {
            case "1h" -> DateTimeFormatter.ofPattern("HH:mm");
            case "24h" -> DateTimeFormatter.ofPattern("MM-dd HH:00");
            default -> DateTimeFormatter.ofPattern("MM-dd");
        };

        Map<String, List<UsageLog>> groupedByTime = filteredLogs.stream()
                .filter(log -> log.getCreatedAt() != null)
                .sorted(Comparator.comparing(UsageLog::getCreatedAt))
                .collect(Collectors.groupingBy(
                        log -> log.getCreatedAt().format(bucketFormatter),
                        LinkedHashMap::new,
                        Collectors.toList()
                ));

        List<Object> timeSeries = new ArrayList<>();
        for (Map.Entry<String, List<UsageLog>> entry : groupedByTime.entrySet()) {
            List<UsageLog> bucket = entry.getValue();
            long promptSum = bucket.stream().mapToLong(UsageLog::getPromptTokens).sum();
            long completionSum = bucket.stream().mapToLong(UsageLog::getCompletionTokens).sum();
            long reqCount = bucket.size();
            long bucketAvgLatency = Math.round(bucket.stream().mapToLong(UsageLog::getLatencyMs).average().orElse(0.0));

            Map<String, Object> point = new LinkedHashMap<>();
            point.put("label", entry.getKey());
            point.put("promptTokens", promptSum);
            point.put("completionTokens", completionSum);
            point.put("requests", reqCount);
            point.put("avgLatencyMs", bucketAvgLatency);
            timeSeries.add(point);
        }

        // [Live Tail 초기 목록] 최신순 정렬 후 최근 20건 추출 (Java 16+ toList() 사용)
        List<UsageLog> sortedLogs = filteredLogs.stream()
                .sorted(Comparator.comparing(UsageLog::getCreatedAt).reversed())
                .limit(20)
                .toList();

        // 프론트엔드 테이블 컬럼 형식에 맞춰 JSON 키 순서를 유지(LinkedHashMap)하며 변환
        List<Object> recentLogs = new ArrayList<>();
        for (UsageLog log : sortedLogs) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("time", log.getCreatedAt().toString());
            item.put("status", "SUCCESS");
            item.put("clientName", log.getClientName());
            item.put("model", log.getModelName());
            item.put("tokens", log.getTotalTokens());
            item.put("costUsd", log.getCalculatedCostUsd());
            item.put("latencyMs", log.getLatencyMs());
            recentLogs.add(item);
        }

        // 대시보드의 KPI 카드, 차트, 테이블 데이터를 한 번의 응답으로 묶어 반환
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalCostUsd", totalCost);
        result.put("totalTokens", totalTokens);
        result.put("totalRequests", filteredLogs.size());
        result.put("avgLatencyMs", Math.round(avgLatency));
        result.put("activeKeyCount", activeKeys);
        result.put("costByClient", costByClient);
        result.put("countByModel", countByModel);
        result.put("timeSeries", timeSeries);
        result.put("recentLogs", recentLogs);

        return ResponseEntity.ok(result);
    }

    // 2. 발급된 전체 가상 API 키 목록 조회 API (GET )
    @GetMapping("/keys")
    public ResponseEntity<List<ApiKey>> getAllKeys() {
        return ResponseEntity.ok(apiKeyRepository.findAll());
    }

    // 3. 특정 API 키 활성/정지 상태 토글 API (PATCH /api/admin/keys/{id}/toggle)
    @PatchMapping("/keys/{id}/toggle")
    @Transactional // JPA 변경 감지(Dirty Checking)로 메서드 종료 시 자동 UPDATE 쿼리 실행
    public ResponseEntity<Object> toggleKeyStatus(@PathVariable Long id) {
        ApiKey apiKey = apiKeyRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 API 키입니다."));

        // 현재 활성 상태(true)면 정지(deactivate), 정지 상태(false)면 재활성화(activate)
        if (Boolean.TRUE.equals(apiKey.getActive())) {
            apiKey.deactivate();
        } else {
            apiKey.activate();
        }

        return ResponseEntity.ok(Map.of(
                "id", apiKey.getId(),
                "active", apiKey.getActive()
        ));
    }

    // 4. 특정 API 키 월간 토큰 한도 수정 API (PATCH /api/admin/keys/{id}/limit)
    @PatchMapping("/keys/{id}/limit")
    @Transactional
    public ResponseEntity<Object> updateKeyLimit(@PathVariable Long id, @RequestBody Map<String, Long> body){
        ApiKey apiKey = apiKeyRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 API 키입니다."));

        Long newLimit = body.get("monthlyTokenLimit");
        apiKey.updateMonthlyTokenLimit(newLimit);

        return  ResponseEntity.ok(Map.of(
                "id", apiKey.getId(),
                "monthlyTokenLimit", apiKey.getMonthlyTokenLimit()
        ));

    }

    // 5. 특정 API 키 월간 누적 사용량 초기화 API (PATCH /api/admin/keys/{id}/reset)
    @PatchMapping("/keys/{id}/reset")
    @Transactional
    public  ResponseEntity<Object> resetKeyUsage(@PathVariable Long id){
        ApiKey apiKey = apiKeyRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 API 키입니다."));

        apiKey.resetUsedTokens();

        return ResponseEntity.ok(Map.of(
                "id", apiKey.getId(),
                "currentMonthUsedTokens", apiKey.getCurrentMonthUsedTokens()

        ));
    }

    // 4. 실시간 로그 스트리밍(SSE) 구독 엔드포인트 (GET /api/admin/stream)
    // TEXT_EVENT_STREAM_VALUE: 일반 JSON이 아닌 지속 연결형 이벤트 스트림임을 브라우저에 명시
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamLogs() {
        return sseEmitters.add();
    }
}