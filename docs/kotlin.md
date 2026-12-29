# Kotlin 설계와 코드 작성 규칙

적용 대상은 OpenHealth에서 직접 작성한 Kotlin 운영·테스트 코드다.
[참조 사례](auth-reference.md)에서 가져온 패턴을 아래 기준으로 적용하고 [체크리스트](checklists.md)로 검토한다.

## 모듈과 패키지

먼저 변경을 소유할 모듈을 정한다. 서버 모듈의 직접 의존 목록은
[서버 검사](../gradle/openhealth-server.gradle.kts)의 `boundaries`와 일치시킨다.
공유 라이브러리는 [소비자 규격](consumers.md)을 따른다.

```mermaid
flowchart LR
    Root["서버 실행·조립"] --> Feature["업무 API"]
    Root --> Jdbc["JDBC 구현"]
    Feature --> Core["서버 core · 규칙과 포트"]
    Jdbc --> Core
    Core --> Shared["공유 domain"]
    Jdbc --> Storage["저장소 공통 계약"]
    Root --> Infra["JPA 조회 / S3 구현"]
    Infra --> Storage
```

그림은 주요 컴파일 의존만 표시한다. [전체 모듈과 패키지 구조도](structure.md)에서 소스별 소유 모듈을 확인한다. 실행 시에는 조립 지점에서 포트에 구현을 주입한다.
예를 들어 명령이 JDBC를 통해 저장해도 코어는 JDBC 구현을 import하지 않는다.

| 변경하려는 것 | 소유 위치 (`us.myong.openhealth` 아래) | 경계에서 끝내야 하는 일 |
| --- | --- | --- |
| 여러 제품이 쓰는 값과 규칙 | `domain.model`, `domain.service`, `domain.port`, `domain.error` | 공개 타입과 불변식 유지. model은 다른 계층을 참조하지 않는다. |
| 서버 업무 전이와 저장 계약 | `core.<업무>.domain`, `core.kernel.infrastructure.repository` | 유효한 상태와 포트의 입력·결과·실패를 정의한다. |
| 업무 흐름 | `api.<업무>.application.command` 또는 `.query` | 권한, 트랜잭션, 호출 순서, 결과 투영을 책임진다. |
| HTTP와 RPC | `api.<업무>.presentation.http` 또는 공통 `api.kernel.presentation.http` | 요청 파싱, 전송 형식 검증, 오류 코드와 응답 변환을 마친다. |
| 저장과 연동 | `core.kernel.infrastructure.jdbc`, `infrastructure.jpa` 등 | SQL, 매핑, SDK, 시간 제한과 기술 예외를 격리한다. |

디렉터리는 소스 루트 아래에서 패키지를 그대로 따른다. 테스트는 대상 패키지를 대응시킨다.
서버의 업무별 컴파일 소유권과 기존 소스 경로가 다를 수 있으므로 [서버 규격](server.md)의 역할과
Gradle 소스 집합을 모두 확인한다. 공유 도메인에 서버 업무용 하위 패키지를 추가하지 않는다.

## DDD 경계

1. 표현 계층에서 누락된 필드와 잘못된 형식을 거른다. 인증 주체를 명시적으로 전달한다.
2. 응용 계층에서 대상 접근 권한을 확인한다. 명령은 하나의 업무 변경을 조율하고 조회는 결과만 투영한다.
3. 도메인이 생성과 전이 시점에 불변식을 강제한다. HTTP를 거치지 않고 호출해도 같은 위반을 거절해야 한다.
   여러 객체에 걸친 순수 규칙은 도메인 서비스에 둔다.
4. 인프라는 포트를 구현한다. 엔티티·SDK 응답·생성 메시지를 코어 타입에 노출하지 않는다.
   조회 결과에 추가 정보가 필요하면 응용 계층에서 조합한다.

예를 들어 측정 정밀도 변경은 HTTP 요청의 숫자 파싱, 회원의 기록 권한 확인, 도메인의 유효 자릿수 검증,
저장 시 소수점 보존으로 나누어 검토한다. 컨트롤러와 DB에만 검증이 있다면 배치 경로가 같은 규칙을 지키는지 알 수 없다.

## 명명

| 대상 | 기준 | 예시 |
| --- | --- | --- |
| 모듈·패키지 | 모듈은 소문자와 하이픈, 패키지는 소문자 업무 용어 | `openhealth-api-measurements`, `api.measurements` |
| 도메인 | 단수 명사와 업무상 의미를 가진 값 타입 | `Measurement`, `MeasurementId`, `MeasurementUnit` |
| 명령·조회 | 단일 동작은 동사와 대상, 기존 업무 단위 클래스는 대상과 역할을 쓴다. | `RecordMeasurementCommand`, `MeasurementQuery` |
| 입출력 | 전송용 Request·Response와 응용 결과 Result를 구분한다. 기존 생성 계약은 재사용한다. | `RecordMeasurementRequest`, `RecordMeasurementResult` |
| 저장소·외부 | 포트에는 업무 역할, 구현에는 기술 또는 공급자를 드러낸다. | `MeasurementRepository`, `JdbcMeasurementRepository`, `MeasurementEntity` |
| 함수·값 | 함수와 변수는 lowerCamelCase, 조건은 긍정형, 상수는 UPPER_SNAKE_CASE | `findById`, `isActive`, `timeoutMillis`, `MAX_PAGE_SIZE` |
| 테스트 | 대상 타입과 시험 범위를 명시한다. | `MeasurementTest`, `JdbcMeasurementRepositoryIntegrationTest` |

새 조회 포트에서 `find…`는 부재를 허용하고 `require…`는 부재 시 명시한 오류를 반환하거나 던진다.
동일한 개념에 여러 약어를 섞지 않는다. 내부 리팩터링으로 직렬화 이름·enum 값·RPC 이름을 바꾸지 않는다.

## 한 파일에 한 선언

새 파일은 **파일명과 일치하는 독립 선언 하나**만 소유한다. 접근 제한자나 코드 길이는 예외 사유가 아니다.

- class, data/value/enum/annotation class, interface, fun interface, object, typealias를 각각 분리한다.
  이름을 가진 중첩 타입과 sealed 하위 타입도 별도 파일에 둔다. 이동할 때 공개 이름과 직렬화 식별자를 확인한다.
- 타입 본체의 생성자·프로퍼티·메서드·enum 항목 및 그 타입의 팩토리나 상수만 갖는 동반 객체는 소유 타입의 일부다.
  별도의 DTO나 enum을 동반 객체 안에 넣지 않는다.
- 최상위 함수·확장 함수·상수도 독립 선언이면 파일을 나눈다. 예를 들어 `toMeasurement.kt`에는
  `toMeasurement` 하나만 둔다. KMP의 expect와 actual은 각 소스 집합에서 따로 확인한다.
- 테스트 클래스, 통합 테스트, 재사용하는 fixture도 분리한다. 생성 소스는 원본 스키마와 생성 설정에서 검토한다.
  기존 공개 중첩 타입을 이동하면 호환성이 깨지는 경우 [예외 절차](review.md)를 따른다.

예를 들어 한 파일에 컨트롤러, 요청, 응답, 상태 enum을 넣었다면 다음과 같이 분리한다.

```text
api/measurements/presentation/http/
├── MeasurementController.kt
├── request/RecordMeasurementRequest.kt
└── response/RecordMeasurementResponse.kt
core/measurements/domain/
└── MeasurementStatus.kt
```

## 스타일과 변경 범위

- 저장소의 `.editorconfig`, 포매터와 버전 카탈로그를 우선한다. 예를 들어 공유 도메인은 4칸 들여쓰기와
  120자 한도를 사용한다. 다른 저장소의 포맷을 일괄 적용하지 않는다.
- 생성자로 의존성을 주입하고 `val`과 읽기 전용 컬렉션을 기본으로 한다. 외부에 가변 상태를 노출하지 않는다.
  공개 라이브러리는 가시성과 반환 타입을 명시한다. 부재와 오류를 구분하고 근거 없는 `!!`를 피한다.
- 와일드카드·미사용 import와 무관한 포맷 변경을 제거한다. 주석에는 불변식이나 호환성 제약의 이유를 남긴다.
  새 의존성은 기존 별칭과 중복 여부, 적용 모듈, 추가 이유를 검토한다.
- 예외를 빈 성공값으로 바꾸지 않는다. 로그에는 상관관계 ID, 결과 분류, 소요 시간만 필요한 범위에서 남긴다.
  토큰·개인 식별자·임상 본문은 예외 메시지와 테스트 산출물에서도 제외한다.
