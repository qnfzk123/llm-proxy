package com.portfolio.llm_proxy.service;

import com.portfolio.llm_proxy.domain.PromptCache;
import com.portfolio.llm_proxy.repository.PromptCacheRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PromptCacheService {

    private static final long CACHE_TTL_HOURS = 24L;
    private final PromptCacheRepository promptCacheRepository;

    /**
     * 유효한 캐시가 있으면 hitCount를 증가시키고 응답 텍스트 반환
     */
    @Transactional
    public Optional<String> getCachedResponse(String modelName, String prompt) {
        String key = generateKey(modelName, prompt);
        Optional<PromptCache> found = promptCacheRepository.findByCacheKey(key);

        if (found.isEmpty() || found.get().isExpired()) {
            return Optional.empty();
        }

        PromptCache cache = found.get();
        cache.increaseHitCount();
        return Optional.of(cache.getResponseText());
    }

    /**
     * 외부 LLM 응답을 캐시에 저장 (만료된 기존 키가 있으면 갱신)
     */
    @Transactional
    public void saveResponse(String modelName, String prompt, String responseText) {
        String key = generateKey(modelName, prompt);
        LocalDateTime expiresAt = LocalDateTime.now().plusHours(CACHE_TTL_HOURS);

        promptCacheRepository.findByCacheKey(key).ifPresentOrElse(
                existing -> existing.refresh(responseText, expiresAt),
                () -> promptCacheRepository.save(
                        PromptCache.builder()
                                .cacheKey(key)
                                .modelName(modelName)
                                .prompt(prompt.trim())
                                .responseText(responseText)
                                .expiresAt(expiresAt)
                                .build()
                )
        );
    }

    private String generateKey(String modelName, String prompt) {
        String raw = modelName.trim().toLowerCase() + ":" + prompt.trim();
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 해시 생성 실패", e);
        }
    }
}
