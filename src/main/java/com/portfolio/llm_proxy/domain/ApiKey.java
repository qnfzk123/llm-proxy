package com.portfolio.llm_proxy.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;

import java.time.LocalDateTime;

@Entity // DB 테이블과 1:1로 매핑되는 핵심 관리 대상이고 서버가 켜질 때 자동으로 CREATE TABLE 쿼리를 만들어 실행한다.
@Table(name = "api_key") // DB에 실제로 생성될 테이블 이름
@Getter // JPA 엔티티 클래스에는 @Getter만 달고, 데이터 변경은 명확한 비즈니스 메서드로 처리하는 한다.

//파라미터(매개변수)가 하나도 없는 '기본 생성자'를 자동으로 만들어주는 롬복(Lombok) 어노테이션 이고 모든 JPA 엔티티 클래스 상단에는 고민 없이 공식임
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ApiKey {
    // DB 테이블의 Primary Key (PK, 기본키)
    @Id
    // 기본키(PK, id) 번호 생성을 DB의 자동 증가(Auto-Increment) 기능에 완전히 맡기겠다는 설정
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    //@Column()
    //의미: 자바 변수를 DB 컬럼으로 만들 때 제약조건(Constraint)을 거는 어노테이션입니다. SQL로 치면 다음과 같습니다:
    //nullable = false ➔ NOT NULL (빈 값 절대 불가)
    //unique = true ➔ UNIQUE (중복된 API 키 값 생성 불가)
    //length = 100 ➔ VARCHAR(100) (글자 수 제한)

    @Column(nullable = false, unique = true, length = 100)
    private String keyValue; // 실제 프록시 요청 시 Header에 담길 키 값 (예: sk-corp-xxxx)

    @Column(nullable = false, length = 50)
    private String clientName; // 발급받은 팀/부서명 (예: "마케팅팀", "검색엔진팀")

    @Column(nullable = false)
    private Long monthlyTokenLimit; // 월간 최대 허용 토큰 수 (예: 1,000,000)

    @Column(nullable = false)
    private Long currentMonthUsedTokens; // 이번 달 누적 소모 토큰

    @Column(nullable = false)
    private Boolean active; // 키 활성화 여부 (차단 시 false)

    //엔티티가 생성되어 DB에 처음 저장(INSERT)될 때의 시간을 스프링이 자동으로 채워주는 Spring Data JPA의 어노테이션이다
    @CreatedDate // @CreatedDate == LocalDateTime.now()

    // (updatable = false) ==> 데이터가 한 번 DB에 저장(INSERT)된 후에는 어떤 상황에서도 이 컬럼이 수정(UPDATE)되지 못하도록 막기 위해서
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /// / @Builder 덕분에 이렇게 이름을 지정해서 안전하게 생성 가능!
    //생성자 파라미터 순서를 외울 필요 없이, 아래처럼 직관적으로 객체를 생성할 수 있게 해줍니다.
    /**ApiKey newKey = ApiKey.builder()
            .keyValue("sk-corp-mkt-001")
            .clientName("마케팅팀")
            .monthlyTokenLimit(1000000L)
            .build();*/
    @Builder
    public ApiKey(String keyValue, String clientName, Long monthlyTokenLimit) {
        this.keyValue = keyValue;
        this.clientName = clientName;
        this.monthlyTokenLimit = monthlyTokenLimit;
        this.currentMonthUsedTokens = 0L;
        this.active = true;
        this.createdAt = LocalDateTime.now();
    }

    ///비즈니스 메서드 (Setter를 대체하는 핵심 로직)
    // 비즈니스 메서드: 토큰 사용량 차감 및 누적
    public void addUsedTokens(Long tokens) {
        this.currentMonthUsedTokens += tokens;
    }

    // 비즈니스 메서드: 한도 초과 여부 체크
    public boolean isLimitExceeded() {
        return this.currentMonthUsedTokens >= this.monthlyTokenLimit;
    }

    // 비즈니스 메서드: 관리자 키 비활성화
    public void deactivate() {
        this.active = false;
    }

    // [추가] 비즈니스 메서드: 관리자 키 재활성화
    public void activate() {
        this.active = true;
    }
//    // 비즈니스 메서드: 이번 요청의 예상 토큰까지 더했을 때 한도를 초과하는지 사전 체크
//    public boolean willExceedLimit(int estimatedTokens){
//        return this.currentMonthUsedTokens + estimatedTokens > this.monthlyTokenLimit;
//    }
    // 비즈니스 메서드: 관리자 월간 토큰 한도 변경
    public void updateMonthlyTokenLimit(Long newLimit){
        if(newLimit == null || newLimit < 0) {
            throw new IllegalArgumentException("월간 토큰 한도는 0 이상이어야 합니다.");
        }
        this.monthlyTokenLimit = newLimit;
    }
    // 비즈니스 메서드: 관리자 월간 누적 사용량 초기화 (리셋)
    public void resetUsedTokens(){
        this.currentMonthUsedTokens = 0L;
    }
}
