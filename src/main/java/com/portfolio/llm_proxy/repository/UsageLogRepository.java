package com.portfolio.llm_proxy.repository;

import com.portfolio.llm_proxy.domain.UsageLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UsageLogRepository extends JpaRepository<UsageLog,Long> {
    // SELECT * FROM usage_logs WHERE client_name = ? ORDER BY created_at DESC
    //여러 건을 목록으로 찾을 때 (findByClientName...): 없으면 빈 배열([])이 오니 List<T> 그대로 사용
    List<UsageLog> findByClientNameOrderByCreatedAtDesc(String clientName);
}
