package com.portfolio.llm_proxy.service;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

// 1. 스프링 빈(Bean) 등록: 애플리케이션 전역에서 하나의 SseEmitters 인스턴스를 공유하여
//    모든 접속자의 SSE 연결 객체를 중앙에서 관리합니다.
@Component
public class SseEmitters {

    // 2. 멀티스레드 안전 리스트(Thread-Safe List) 사용:
    //    여러 관리자가 동시에 대시보드에 접속(add)하거나 로그를 전송(broadcastLog)하는 도중
    //    다른 사용자의 연결이 끊겨도(remove) ConcurrentModificationException이 발생하지 않도록 보호합니다.
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    // 3. 신규 클라이언트(관리자 브라우저) SSE 구독 등록 메서드
    public SseEmitter add() {
        // 연결 유지 시간(Timeout)을 30분(30 * 60 * 1000ms)으로 설정한 SseEmitter 객체 생성
        // (기본값이 너무 짧으면 연결이 자주 끊겨 브라우저가 불필요하게 재연결을 반복함)
        SseEmitter emitter = new SseEmitter(30 * 60 * 1000L);

        // 활성 연결 목록에 방금 생성한 emitter 등록
        this.emitters.add(emitter);

        // 4. 생명주기(Lifecycle) 콜백 등록 — 메모리 누수 방지 핵심 로직
        //    브라우저 탭 닫기, 네트워크 단절, 타임아웃 등으로 연결이 종료되면 리스트에서 즉시 제거합니다.
        emitter.onCompletion(() -> this.emitters.remove(emitter)); // 정상 완료 시 제거
        emitter.onTimeout(() -> this.emitters.remove(emitter));    // 30분 만료 시 제거
        emitter.onError((e) -> this.emitters.remove(emitter));     // 통신 에러 발생 시 제거

        // 5. 초기 더미(Dummy) 이벤트 전송:
        //    SSE 연결 직후 아무 데이터도 보내지 않으면 브라우저나 Nginx 같은 리버스 프록시에서
        //    연결이 제대로 맺어지지 않은 것으로 간주하거나 타임아웃 에러를 낼 수 있어 최초 연결 신호를 보냅니다.
        try {
            emitter.send(SseEmitter.event()
                    .name("connect")      // 이벤트 이름 (프론트엔드에서 구분용)
                    .data("connected"));  // 전송할 초기 데이터
        } catch (IOException e) {
            // 최초 전송 중 이미 연결이 끊긴 경우 리스트에서 정리
            this.emitters.remove(emitter);
        }

        // 컨트롤러가 브라우저로 반환할 수 있도록 emitter 객체 리턴
        return emitter;
    }

    // 6. 실시간 프록시 로그 전체 방송(Broadcast) 메서드:
    //    ChatProxyService에서 LLM 호출 및 DB 로그 저장이 끝난 직후 호출됩니다.
    public void broadcastLog(Map<String, Object> logData) {
        // 현재 대시보드에 접속해 있는 모든 관리자 브라우저를 순회
        for (SseEmitter emitter : emitters) {
            try {
                // "proxy-log"라는 이벤트 이름으로 로그 데이터(JSON 자동 직렬화)를 푸시
                // dashboard.html의 eventSource.addEventListener('proxy-log', ...)가 이 이벤트를 수신합니다.
                emitter.send(SseEmitter.event()
                        .name("proxy-log")
                        .data(logData));
            } catch (IOException e) {
                // 데이터 전송 시점에 브라우저가 이미 닫혀 있어 IOException이 나면
                // 죽은 연결로 판단하고 리스트에서 제거하여 이후 전송 시 불필요한 에러를 방지합니다.
                this.emitters.remove(emitter);
            }
        }
    }
}

