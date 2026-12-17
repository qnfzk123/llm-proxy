package com.portfolio.llm_proxy.service;

import com.portfolio.llm_proxy.domain.ApiKey;
import com.portfolio.llm_proxy.repository.ApiKeyRepository;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor // final이 붙은 필드의 생성자를 자동 생성해 스프링이 의존성을 주입함
@Transactional(readOnly = true) // 기본적으로 조회 성능 최적화를 위해 읽기 전용 트랜잭션 적용
public class ApiKeyService {
    // ApiKeyService 클래스가 DB 작업을 대신해 줄 ApiKeyRepository 객체를 안전하게 주입받아 사용하기 위해 선언하는 코드입니다.
    private final ApiKeyRepository apiKeyRepository;

    /**
     * 1. 신규 API 키 방급
     * 쓰기(INSERT) 작업이므로 메서드 레벨에 @Transactional 을 붙여 읽기 전용 해제
     */
    @Transactional
    public ApiKey issueApiKey(String clientName, Long monthlyTokenLimit) {
        // 1단계: 고유한 API 키 문자열 생성
        // "sk-corp-" 접두사 뒤에 중복되지 않는 32자리 랜덤 문자열(UUID, 하이픈 제거)을 붙입니다.
        String generatedKey = "sk-corp-" + UUID.randomUUID().toString().replace("-","");

        // 2단계: 메모리에 ApiKey 객체(엔티티) 생성
        // 빌더 패턴을 사용해 방금 만든 키 값, 부서명, 월간 토큰 한도를 채워 넣습니다.
        // (사용량 0, 활성 상태 true, 생성일시는 ApiKey 생성자에서 자동으로 세팅됩니다.)
        ApiKey apiKey = ApiKey.builder()
                .keyValue(generatedKey)
                .clientName(clientName)
                .monthlyTokenLimit(monthlyTokenLimit)
                .build();

        // 3단계: DB에 영구 저장 후 결과 반환
        // 리포지토리의 save()를 호출하면 JPA가 DB(api_keys 테이블)에 INSERT 쿼리를 날리고,
        // 자동 발급된 PK(id)가 채워진 완성된 ApiKey 객체를 돌려줍니다.
        return apiKeyRepository.save(apiKey);
    }

    // [오버로딩] 토큰 차감(consumeTokens) 등 사전 예상치 없이 기본 유효성만 검증할 때 호출
    public ApiKey validateApiKey(String keyValue) {
        return validateApiKey(keyValue, 0);
    }

    /**
     *  2. API 키 유효성 및 한도 검증 (LLM 요청 들어올 때마다 실행)
     */
    public ApiKey validateApiKey(String keyValue, int estimatedTokens) {

        // 1단계: DB에서 전달받은 keyValue와 일치하는 키 찾아오기
        // - findByKeyValue()는 결과가 없을 수도 있으므로 Optional<ApiKey>로 감싸서 반환합니다.
        // - .orElseThrow(...): 데이터가 있으면 ApiKey를 꺼내주고, 없으면 즉시 예외를 던져 중단시킵니다.
         ApiKey apiKey  = apiKeyRepository.findByKeyValue(keyValue)
                 .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 API 키 입니다."));

        // 2단계: 관리자가 정지시킨(비활성화) 키인지 검사
        // - apiKey.getActive()가 false라면(!true) 즉시 예외를 던집니다(throw).
        // - 주의: throw를 안 적으면 에러가 안 터지고 그냥 통과되는 치명적 버그가 생깁니다!
         if(!Boolean.TRUE.equals(apiKey.getActive())){
            throw new IllegalStateException("비활성화된 API 키입니다.");
         }

//        // 3단계: 현재 누적 사용량 + 이번 요청 예상 토큰이 월간 한도를 넘으면 첫 요청이라도 즉시 차단!
//        boolean exceeded = (estimatedTokens > 0)
//                ? apiKey.willExceedLimit(estimatedTokens)
//                : apiKey.isLimitExceeded();
//        if (exceeded) {
//            throw new IllegalStateException(
//                    String.format("월간 토큰 한도를 초과합니다. (현재: %d, 예상 추가: %d, 한도: %d)",
//                            apiKey.getCurrentMonthUsedTokens(), estimatedTokens, apiKey.getMonthlyTokenLimit())
//            );
//        }


        // 4단계: 이번 달 허용된 토큰 한도를 다 썼는지 검사
        // - 엔티티 내부의 isLimitExceeded() 메서드를 호출해 캡슐화된 비즈니스 규칙으로 판단합니다.
         if(apiKey.isLimitExceeded()){
             throw new IllegalStateException("월간 토큰 한도를 초과했습니다.");
         }

         return apiKey;

    }

    /**
     *  3. 사용 토큰 누적 (Dirty checking 동작 구간)
     */
    @Transactional
    public void consumeTokens(String keyValue, Long usedTokens){

        // 1단계: 먼저 정상적인 키인지 검증함과 동시에 DB에서 엔티티를 조회해 옵니다.
        // - 이때 조회된 apiKey 객체는 JPA의 '영속성 컨텍스트(감시 영역)' 안에 들어갑니다.
        ApiKey apiKey = validateApiKey(keyValue);

        // 2단계: 엔티티 내부 메서드를 호출해 사용 토큰 수를 더해줍니다.
        // - Setter(setCurrentMonthUsedTokens)를 쓰지 않고 객체 스스로 자기 값을 바꾸게 합니다.
        apiKey.addUsedTokens(usedTokens);

        // 3단계: [JPA의 마법 - 변경 감지(Dirty Checking)]
        // - 여기서 apiKeyRepository.save(apiKey)를 한 번 더 부를 필요가 없습니다!
        // - 메서드가 끝나고 @Transactional이 종료될 때, JPA가 "처음 조회했을 때의 토큰 값"과
        //   "지금 바뀐 토큰 값"을 비교해서 달라진 걸 감지하고 자동으로 UPDATE 쿼리를 날려줍니다.
    }

}
