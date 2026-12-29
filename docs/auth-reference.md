# auth에서 확인한 설계 관행

참조 기준은 `auth`의 `master` 커밋 `78fd6d1495ebd38acdefd8c3a16c5bd22c5adbdf`다.
아래는 해당 시점의 소스와 빌드 설정을 읽은 결과다. OpenHealth에서 적용할 기준은
[설계와 코드](kotlin.md), [저장과 외부 통신](io.md), [테스트](testing.md)에 정리했다.

## 모듈 11개의 역할

`settings.gradle.kts`에 등록된 모듈과 각 `build.gradle.kts`의 직접 프로젝트 의존성을 대조했다.
화살표는 사용하는 모듈에서 의존 대상 모듈로 향한다. 독립 노드는 내부 프로젝트 의존성이 없다.

```mermaid
flowchart LR
    API["auth-api"] --> Core["auth-core"]
    API --> JPA["auth-core-infrastructure-jpa"]
    Batch["auth-batch"] --> JPA
    API --> Redis["…-redis"]
    API --> Kafka["…-kafka"]
    API --> Artist["…-artist"]
    API --> Admin["…-idus-admin"]
    API --> Pass["…-korea-pass"]
    JPA --> Core
    Redis --> Core
    Artist --> Core
    Admin --> Core
    Pass --> Core
    User["…-idus-user"] --> Core
    Adapter["auth-adapter"]
```

`…`는 `auth-core-infrastructure`를 줄인 표기다. Kafka 모듈은 공통 전송 설정을 제공하며
core에 대한 직접 프로젝트 의존성이 없다. `idus-user`는 등록돼 있지만 API의 직접 의존 목록에는 없다.

| 모듈 | 관찰한 책임 | OpenHealth에서의 판단 |
| --- | --- | --- |
| api | 실행과 조립, 업무별 HTTP 진입점, 명령과 조회 | 실행 모듈과 업무 모듈의 소유권은 [서버 규격](server.md)을 따른다. |
| core | 업무 모델, 검증, 서비스와 저장소 인터페이스, 일부 Spring 설정 | 공유 모델과 서버 전용 규칙을 나누고 코어에서 프레임워크를 제외한다. |
| jpa | 엔티티, 변환기, 저장소 구현, Liquibase 변경 이력 | EMR 조회와 명령 저장 경로를 구분한다. |
| redis, kafka | 캐시·잠금 설정, 발행·수신과 재시도 설정 | 저장 성공과 메시지 전달 여부를 별도로 검증한다. |
| artist, idus-admin, idus-user, korea-pass | 외부 시스템별 위임, 변환 또는 구성 | 공급자별 어댑터를 분리하고 필요한 구현만 조립한다. |
| adapter | API 소비자가 사용하는 인터페이스, WebClient 구현과 자동 설정 | 소비자 SDK와 서버가 호출하는 공급자 어댑터를 구분한다. |
| batch | 별도 실행 진입점과 만료 정리 작업 | 독립 실행이 필요할 때만 작업 모듈을 추가한다. |

## 패키지와 모듈의 대응

아래 트리는 각 모듈의 `src/main/kotlin/com/idus/auth` 아래에서 확인한 대표 경로다.
중괄호는 같은 위치의 형제 패키지를 뜻한다. 모듈 이름과 패키지는 일대일로 대응하지 않는다.

```text
auth-api
└── api/credential
    ├── presentation/http/{request,response}
    └── application
        ├── command/result
        └── query/result
auth-core
└── core/credential
    ├── domain
    └── infrastructure/{exception,external,repository,service,validator}
auth-core-infrastructure-jpa
└── core/credential/infrastructure/jpa
auth-core-infrastructure-artist
└── core/credential/infrastructure/external
auth-core-infrastructure-idus-admin
└── core/credential/infrastructure/external/{google,ldap}
auth-core-infrastructure-idus-user
└── core/credential/infrastructure
auth-core-infrastructure-korea-pass
└── core/identification/{application/config,domain,infrastructure}
auth-core-infrastructure-kafka
└── core/kernel/application/{config/kafka,event/kafka}
auth-core-infrastructure-redis
└── core/kernel/application/config/{lock,redis}
auth-adapter
└── adapter/{auth,authenticate,authorize,config,credential,identification,occupation}
auth-batch
└── batch/token/cleaner
```

예를 들어 `core.credential.infrastructure.external`에는 core, artist, idus-admin 모듈의 소스가 함께 있다.
반대로 `core.identification.domain` 패키지에도 공급자 모듈 소유의 타입이 있다.
패키지명만 보고 도메인 순수성이나 컴파일 소유권을 판단할 수 없다.

운영 Kotlin 파일 501개와 비어 있지 않은 테스트 파일 89개에서 선언한 패키지가 디렉터리와 일치했다.
`settings.gradle.kts`의 모듈 11개와 빌드 파일의 직접 프로젝트 의존 14개를 위 그림과 대조했다.
OpenHealth에 적용할 때는 [서버 구조도](structure.md)에서 해당 모듈의 실제 소스 집합을 확인한다.

## 한 업무를 따라가는 방법

`com.idus.auth` 아래에서 모듈 역할 → 업무명 → 계층 → 세부 역할 순으로 찾는다.
아래 이름은 각 계층의 대표 사례다. 모든 타입이 하나의 호출에 참여하지는 않는다.

| 상대 패키지 | 대표 타입 | 읽을 때 확인할 것 |
| --- | --- | --- |
| `api.credential.presentation.http` | `CredentialCommandController`, `CredentialQueryController` | 하위 `request`와 `response`의 HTTP 계약 |
| `api.credential.application.command` | `ChangeCredentialSecretCommand` | `invoke`에서 변경 규칙과 이력·본체 저장을 조합하는 순서 |
| `api.credential.application.query` | `GetCredentialByArgumentQuery` | `fetch`의 읽기 전용 범위와 `result` 투영 |
| `core.credential.domain` | `Credential`, `CredentialSecretService`, `CredentialRepository` | 상태, 도메인 행위, 저장 계약의 분리 |
| `core.credential.infrastructure.jpa` | `CredentialAggregateRepository`, `CredentialDomainTranslator`, `CredentialEntityJpaRepository` | 포트 구현, 도메인과 엔티티의 양방향 변환, DB 접근 |
| `core.credential.infrastructure.external` | `CredentialSecretIdusArtistEmailDelegateService` | 공급자 선택과 외부 어댑터 위임 |
| `adapter.credential` | `CredentialAdapter`, `CredentialApiAdapter` | 소비자 계약, WebClient 요청과 Reactor 결과 |

`Get…Query`와 `Change…Command`처럼 동작이 드러나는 이름이 많다. 결과에는 `Result`와
`QueryResult`가 섞여 있고, 일부 패키지에 `presetation` 오탈자도 있다. 새 코드는
`presentation`으로 통일하고 기존 공개 이름을 바꿀 때는 소비자 호환성을 확인한다.

## 그대로 적용하면 놓치는 차이

### 한 파일에 몇 개의 선언이 있는가

11개 모듈에서 Git으로 추적하는 `src/main`과 `src/test`의 `.kt` 파일을 Kotlin 2.5.0 파서로 확인했다.
타입은 최상위 클래스·인터페이스·객체·타입 별칭을 뜻한다. 전체 선언 수에는 최상위 함수와 프로퍼티도 포함한다.

| 소스 | 파일 수 | 타입 1개 | 타입 복수 | 타입 없음 | 전체 선언이 정확히 1개 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 운영 | 501 | 495 | 5 | 1 | 492 |
| 테스트 | 90 | 88 | 1 | 1 | 82 |

`OccupationCommandController.kt`에는 요청·응답 타입이, `ChangeCredentialSecretCommandTest.kt`에는
통합 테스트가 함께 있다. 타입이 없는 운영 파일은 확장 함수 전용이고 테스트 파일 한 개는 비어 있다.
중첩 선언은 이 집계에 포함되지 않는다. 따라서 마지막 열도 [1파일 1소스](kotlin.md) 전체 준수 건수로 해석할 수 없다.

### 구현과 도구의 차이

- **트랜잭션**. 명령의 `@Transactional`과 조회의 `transaction(readOnly = true)`가 공존한다.
  `CredentialAggregateRepository`에는 클래스 기본값이 읽기 전용이면서 특정 `find…`가
  `REQUIRES_NEW`로 외부 자료를 받아 저장하는 경로도 있다. 이름만 보고 순수 조회로 판정할 수 없다.
  OpenHealth에서는 동기화를 별도 명령으로 분리한다.
- **외부 통신**. API 소비자 구현은 `Mono`를 반환하지만 일부 위임 구현은 `.block()`으로 대기한다.
  호출 스레드, 시간 제한, DB 잠금 보유 여부를 호출자까지 추적한다.
- **포맷**. `buildSrc/src/main/kotlin/idus-library.common-conventions.gradle.kts`는 Spotless의
  ktfmt Google 스타일, 본문·연속행 2칸, 미사용 import 제거를 설정한다. OpenHealth의 ktlint 및
  저장소별 편집기 설정을 유지한다.
- **시험 도구**. 공통 빌드는 JUnit Platform을 사용한다. `CredentialTest`의 Kotest
  DescribeSpec, `TokenAggregateRepositoryTest`의 FunSpec, `CredentialEntityJpaRepositoryTest`의
  DataJpaTest, Spring MVC 테스트용 공통 Spec과 MockMvc를 확인했다. MockK, Mockito-Kotlin,
  Fixture Monkey 사용례도 있다. 사내 테스트 기반 클래스와 의존성은 이식 대상에서 제외한다.
