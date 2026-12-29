# OpenHealth 서버 모듈 및 패키지 규격

## 기준과 적용 범위

[계층과 명명](kotlin.md), [트랜잭션과 외부 통신](io.md), [Kotest 작성법](testing.md)을 함께 적용한다.
API가 실행과 조립을 담당하고, 업무별로 application과 presentation을 배치한다. 코어는 도메인과 저장소 계약을 소유하고 기술별 라이브러리는 계약을 구현한다. 조회는 읽기 전용 트랜잭션으로, 명령은 업무 단위 트랜잭션으로 구분한다.

| 역할 | 서버 모듈 | 책임 |
| --- | --- | --- |
| 실행 및 조립 | openhealth-api | 유일한 Boot 실행 모듈, MVC, 유스케이스와 조립 |
| 도메인 | openhealth-core | 도메인 규칙과 저장소 포트. 공통 모델은 형제 openhealth-domain 사용 |
| DB 조회 | openhealth-infrastructure-jpa | emr_chart 읽기 전용 엔티티와 조회 구현 |
| 명령 저장 | openhealth-core-infrastructure-jdbc | 형제 openhealth-infrastructure-jdbc, EMR 이벤트와 예약 제약, 트랜잭션 |
| 공통 저장 | openhealth-infrastructure | 이벤트 암호화, 외부 저장소 포트, 파일 저장과 롤백 처리 |
| S3 연동 | openhealth-infrastructure-s3 | S3 호환 SDK, 개체 조건부 생성·조회·롤백 삭제 |
| 페이지 캐시 | openhealth-infrastructure-cache | Caffeine L1, 선택적 Redis L2 |
| 인증 | openhealth-spring-security | HTTP 필터, gRPC 인증과 승인, 인증 주체 변환 |
| AI 조회 | openhealth-api-ai | 환자별 작업·검토 상태의 읽기 전용 API |
| AI 연계 | openhealth-adapter-ai | 기존 openhealth-infrastructure-ai의 저장소와 JDBC 모듈 조립 |
| 임상 HTTP | openhealth-api-fhir | R4 리소스와 트랜잭션, 레거시 요약·통계·이력·코드 조회 |
| 사용자 정의 측정 | openhealth-api-measurements | 회원별 측정 항목 관리와 값 기록·조회 |
| 영상 연계 | openhealth-api-dicom | DICOMweb 조회·전송, 신뢰된 PACS용 WebClient |
| API 공통 | openhealth-api-kernel | 인증 주체, 페이지 처리, 이력 조회 도우미 |
| 업무 API | openhealth-api-records, openhealth-api-imaging, openhealth-api-care, openhealth-api-personal | 기록·영상·진료·개인 업무별 명령과 조회 |
| 이벤트 저장 | openhealth-infrastructure-events | 이벤트 기록과 아웃박스 관리 |
| 메시지 전달 | openhealth-infrastructure-kafka, openhealth-infrastructure-redis, openhealth-infrastructure-pgmq | 전송 경로별 발행·수신과 재처리 |
| 조회 투영 | openhealth-infrastructure-mongodb | 암호화된 이벤트의 조회용 투영 |
| 웹과 공유하는 전송 계약 | openhealth-contracts | 원본 clinic.proto, emr.proto에서 Java 메시지와 gRPC 스텁 생성 |

독립적인 실행·저장·연동 책임이 생길 때 모듈을 분리한다. 빈 모듈이나 사용하지 않는 인프라 의존성은 추가하지 않는다.

## 의존 방향

[서버 구조도](structure.md)에서 모듈 사이의 직접 의존과 파일별 컴파일 소유권을 구분해 확인한다.

- api는 실행 구성 요소를 조립한다. [서버 검사 파일](../gradle/openhealth-server.gradle.kts)의 `boundaries`가 모듈별 직접 의존 목록이다.
- api-kernel은 core와 contracts에 의존한다. api-records, api-imaging, api-care, api-personal은 core, contracts, api-kernel에 의존한다. 업무 모듈끼리 직접 참조하지 않는다.
- spring-security, infrastructure-cache → core. infrastructure-jpa, infrastructure-s3 → infrastructure. adapter-ai는 형제 AI 라이브러리만 연결한다.
- api-fhir, api-measurements, api-dicom, api-ai → core. 각 기능 모듈은 다른 기능 모듈이나 실행 모듈을 참조하지 않는다. FHIR 파싱과 응답 변환은 openhealth-infrastructure-fhir-api를 사용한다.
- core-infrastructure-jdbc → core, contracts, infrastructure
- core → openhealth-domain. Spring, SQL, HTTP, gRPC, 생성 메시지 의존성을 금지한다.
- contracts에는 생성 코드만 둔다. API와 JDBC 모듈은 같은 계약 아티팩트를 쓴다.
- 공통 플러그인과 도구 체인은 루트에서 관리하고 실행 JAR은 API에서만 생성한다.
- 기존 EMR의 패키지와 JSON 동작을 보존한다. 공유 EMR의 ClinicalRules는 api-kernel, EventStore는 core-infrastructure-jdbc, EventPayload와 EventSink는 infrastructure, EmrSecurity는 spring-security에서만 컴파일한다. 나머지 EMR 소스는 API에서 컴파일한다. 원본과 복사본을 동시에 관리하지 않는다.

## 패키지와 유스케이스

기준 패키지는 `us.myong.openhealth`이다. 최상위 계층을 나눈 다음 업무명을 둔다.

| 경로 | 규칙 |
| --- | --- |
| core.<업무>.domain | 값 객체와 업무 상태 전이. 실패는 도메인 예외로 표현 |
| core.kernel.infrastructure.repository | 공유 저장소 계약 및 불변 이벤트 |
| core.kernel.infrastructure.jdbc | 포트 구현 및 DB 트랜잭션 조립 |
| api.<업무>.application.command | 쓰기 요청, 버전 비교, 중복 요청 처리, 이벤트 추가 |
| api.<업무>.application.query | 읽기 전용 조회, 권한에 따른 결과 투영 및 페이지 처리 |
| api.<업무>.application | 동일 업무의 명령과 조회에서 공유하는 투영과 변환 |
| api.kernel.presentation.http | 공통 gRPC-Web 프레임 처리 |
| api.kernel.application | 인증 주체, RPC 분류, 조회 커서, 트랜잭션 경계 |

기존 API 업무 경로에는 body, imaging, followup, reception, personal, integration이 있다. records와 care는 업무 모듈의 공통 동작을 담는다.
하나의 gRPC-Web HTTP 어댑터가 요청을 받아 서비스와 메서드를 명시적으로 분기한다. 각 업무는 Command와 Query를 구분한다.
기존 메시지 자체가 요청 및 결과 DTO 역할을 수행한다. 웹 전용 타입과 단위 변환은 API에서 끝낸다.
쓰기 전 권한을 확인하고, 요청 식별자와 작성자 및 명령이 모두 동일한 재시도에만 저장 결과를 반환한다. 외부 연계는 승인된 입력만 ClinicalFeeds로 전달한다.

## 임상 HTTP 경계

기능별 패키지는 api.fhir, api.measurements, api.dicom으로 구분한다. 각 presentation.http는 전송 형식과 HTTP 오류를 처리하고 application은 권한과 업무 흐름을 조합한다. 리소스 버전 및 환자 귀속, 측정 정밀도 등 불변식은 core에 둔다.
환자 등록 권한은 생성 요청 안에서만 유효하다. 조회는 발급자가 부여한 환자 범위를 사용한다. 측정 회원과 환자의 관계도 서명된 클레임에서 확인한다. PACS는 동일한 토큰 수신 대상으로 승인한 서버만 지정하고 별도로 환자별 권한을 검사해야 한다.

## 인프라 경계

Spring Security 타입은 spring-security 모듈에 둔다. 인가된 주체와 필요한 클레임만 ClinicalIdentity로 전달하고 업무별 환자 접근 검사는 해당 기능에서 수행한다. 인증 헤더는 별도로 승인한 PACS 전송에만 사용한다.
DB 쓰기와 JPA 조회는 같은 데이터 소스와 트랜잭션을 사용한다. 앱에서 스키마를 생성하지 않는다. 암호화된 이벤트의 외부 저장은 명시적으로 활성화한다. 개체 이름에 환자나 사용자 식별자를 넣지 않는다. DB 롤백이 확정된 경우에만 이번 요청이 생성한 개체를 삭제한다.
페이지 캐시는 임상 원문이나 인증 정보를 저장하지 않는다. 조회마다 접근 범위와 결과 지문을 다시 확인한다. AI 이력 조회는 별도 권한으로만 활성화하며 모델 호출이나 본문 공개를 허용하지 않는다.

서버 버전 카탈로그 원본은 gradle/server.versions.toml이다. scripts/consumers.py로 서버의 gradle/libs.versions.toml 및 아키텍처 검사 파일과 일치하는지 확인한다. 기존 EMR과 공유하는 protobuf 및 Kotest 버전을 함께 검증한다.

## 변경 절차

1. 계약 변경은 원본 protobuf와 웹 바인딩을 함께 검토한다. 기존 필드 번호와 경로를 유지한다.
2. 업무 불변식과 포트를 코어에 배치하고 구체적인 저장소 의존성은 인프라에 둔다.
3. 명령 또는 조회를 구현하고 명시적 라우팅 목록에 등록한다. 새 RPC를 기존 쓰기 분기의 기본값으로 처리하지 않는다.
4. Kotlin 테스트는 항상 Kotest로 작성한다. [체크리스트](checklists.md)로 파일별 선언과 실패 경로를 검토한다.
5. `./gradlew check bootJar`로 의존 규칙, 도메인 테스트, EMR 회귀 테스트, 웹 계약 전체 경로 및 실행 JAR을 검증한다.

## 업무 경계와 분산 트랜잭션

공통 실행 파일에서 openhealth.service로 역할을 고른다. records는 FHIR·측정·기존 EMR·신체 구성, imaging은 영상·판독·DICOM, care는 접수·추적 관리, personal은 환자 서비스를 담당한다. worker는 임상 HTTP 요청을 받지 않는다. 각 역할은 별도 프로세스로 배치할 수 있다. 기존 Kotlin 소스 경로는 유지하되 해당 업무 모듈 한 곳에서만 컴파일한다. openhealth-api-kernel에는 공통 인증 주체와 페이지 처리, 이벤트 이력 도우미를 둔다.

- infrastructure-events는 이벤트 기록과 같은 DB 트랜잭션에서 아웃박스를 생성한다. 같은 스트림에서는 앞 버전의 Kafka 확인을 먼저 받는다. 소비자는 구독 그룹과 이벤트 ID로 중복을 차단한다.
- infrastructure-kafka와 infrastructure-pgmq는 openhealth-grpc의 events.proto와 saga.proto를 함께 사용한다. Kafka 값은 바이너리, pgmq는 같은 바이트를 base64로 감싼 JSON이다. 환자 정보와 임상 본문은 메시지에 싣지 않는다.
- infrastructure-mongodb는 암호문을 투영한다. 쓰기 전 검증은 PostgreSQL을 읽고, 조회 시 누락되거나 지연된 투영은 원본 조회로 전환한다. 기존 자료는 명시적 재구축으로 채운다.
- openhealth-app-saga-api는 별도 서버다. 명령은 스트림 헤더 잠금 후 이벤트를 재생하고 조회는 읽기 전용 포트에서 상태와 이력을 반환한다. Kafka 트랜잭션은 응답과 오프셋을 묶는다. DB 커밋과 Kafka 발행 사이의 재전송은 참여자별 단계 기록으로 처리한다.
- 보상은 역순으로 수행한다. 처리 결과를 모르는 단계도 보상하고 이후 도착한 원래 명령의 재실행을 막는다. 보상 실패는 REVIEW로 남기며 담당자가 확인한 후 재시도한다. 업무별 보상 명령이 없는 임상 작업을 임의로 되돌리지 않는다.
- 서버 공통 카탈로그와 gradle/openhealth-saga.gradle.kts는 scripts/consumers.py로 대조한다. 사가 검증에는 다단계 정상·실패, 동시성, 동일 요청 재전송, DB 롤백, 보상 순서, 재생 후 조회 일치 여부를 포함한다.

### 전송 장애와 복구

- Kafka 발행 전에 짧은 DB 트랜잭션으로 작업을 선점한다. 전송 중 DB 잠금을 유지하지 않는다. 만료 후 재선점된 작업은 시도 번호로 이전 결과를 거른다.
- Redis Streams를 활성화하면 Kafka 전송 실패 시 같은 Protobuf 바이트를 proto 필드에 Base64로 기록한다. Redis 쓰기도 실패하면 활성화된 pgmq 큐로 전환한다. 사가 pgmq는 같은 PostgreSQL DB를 공유할 때만 사용한다.
- Redis 키마다 한 소비자 그룹을 둔다. 처리 트랜잭션 커밋과 필요한 응답 발행을 마친 뒤 ACK와 삭제를 함께 처리한다. 미확인 항목은 회수하고 재처리한다. 모든 전송 경로에서 같은 이벤트와 단계 식별자로 중복을 걸러야 한다.
- 도메인과 응용 계층은 Redis 클라이언트에 의존하지 않는다. 장애 검증은 소비자 종료, 선점 만료, 브로커 동시 장애, 중복 명령과 보상을 포함한다.
