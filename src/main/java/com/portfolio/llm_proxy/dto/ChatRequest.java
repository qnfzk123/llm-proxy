package com.portfolio.llm_proxy.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class ChatRequest {
    private String modelName;  // 호출할 AI 모델명 (예: "gpt-4o", "gemini-2.5-flash")
    private String prompt;  // 사용자 질문 내용
}
