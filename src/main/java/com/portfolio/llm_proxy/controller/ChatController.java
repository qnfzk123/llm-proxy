package com.portfolio.llm_proxy.controller;

import com.portfolio.llm_proxy.dto.ChatRequest;
import com.portfolio.llm_proxy.dto.ChatResponse;
import com.portfolio.llm_proxy.service.ChatProxyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private  final ChatProxyService chatProxyService;

    /**
     * LLM 프록시 채팅 요청 엔드포인트
     * - URL: POST http://localhost:8080/api/chat
     * - Header: X-API-KEY: sk-corp-...
     * - Body: { "model": "gpt-4o", "prompt": "스프링 트랜잭션 전파 속성을 설명해줘" }
     */
    @PostMapping
    public ResponseEntity<ChatResponse> chat(
            @RequestHeader("X-API-KEY") String apikey,
            @RequestBody ChatRequest request
    ){
       ChatResponse response = chatProxyService.chat(apikey,request);
       return ResponseEntity.ok(response);
    }
}
