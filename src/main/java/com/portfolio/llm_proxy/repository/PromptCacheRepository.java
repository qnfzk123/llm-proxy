package com.portfolio.llm_proxy.repository;

import com.portfolio.llm_proxy.domain.PromptCache;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PromptCacheRepository extends JpaRepository<PromptCache, Long> {

    Optional<PromptCache> findByCacheKey(String cacheKey);
}
