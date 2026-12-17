package com.portfolio.llm_proxy.repository;

import com.portfolio.llm_proxy.domain.ApiKey;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ApiKeyRepository extends JpaRepository<ApiKey, Long> {

    // 실행 시 JPA가 아래 SQL을 자동을 생성해 실행합니다.
    // SELECT * FROM api_keys WHERE key_value = ?
    //1건만 찾을 때 (findByKeyValue): 없으면 null이 되니 Optional<T> 사용
    Optional<ApiKey> findByKeyValue(String keyValue);
}
