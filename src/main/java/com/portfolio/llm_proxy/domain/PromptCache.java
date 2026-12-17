package com.portfolio.llm_proxy.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "prompt_cache", indexes = {
        @Index(name = "idx_prompt_cache_key", columnList = "cacheKey", unique = true)
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PromptCache {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String cacheKey; // SHA-256(modelName + ":" + normalizedPrompt)

    @Column(nullable = false, length = 50)
    private String modelName;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String prompt;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String responseText;

    @Column(nullable = false)
    private Long hitCount;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    @Builder
    public PromptCache(String cacheKey, String modelName, String prompt, String responseText, LocalDateTime expiresAt) {
        this.cacheKey = cacheKey;
        this.modelName = modelName;
        this.prompt = prompt;
        this.responseText = responseText;
        this.hitCount = 0L;
        this.createdAt = LocalDateTime.now();
        this.expiresAt = expiresAt;
    }

    public boolean isExpired() {
        return LocalDateTime.now().isAfter(this.expiresAt);
    }

    public void increaseHitCount() {
        this.hitCount++;
    }

    public void refresh(String newResponseText, LocalDateTime newExpiresAt) {
        this.responseText = newResponseText;
        this.expiresAt = newExpiresAt;
        this.createdAt = LocalDateTime.now();
    }
}

