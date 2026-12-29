# 서버 모듈과 패키지 구조도

파일을 추가할 때는 **소스 경로 → 컴파일하는 모듈 → 허용된 직접 의존성** 순으로 확인한다.
아래는 `openhealth-app-api`의 구조다. [auth 원본 구조](auth-reference.md)와
[공유 라이브러리 규격](consumers.md)은 별도로 관리한다.

## 모듈 의존 관계

모듈 이름 앞의 `openhealth-`는 생략했다. 실행 모듈 `api`는 나머지 23개 모듈 모두에 직접 의존한다.
이 23개 연결은 그림에서 생략했다. 아래 화살표는 **사용하는 모듈 → 직접 의존 대상**이다.
한 상자 안의 모듈은 각각 같은 대상을 참조한다. 상자 안에서 서로 의존한다는 뜻은 아니다.

```mermaid
flowchart LR
    Business["api-records<br/>api-imaging<br/>api-care<br/>api-personal"]
    Clinical["api-ai<br/>api-dicom<br/>api-fhir<br/>api-measurements"]
    Support["spring-security<br/>infrastructure-cache"]
    Kernel["api-kernel"]
    Core["core"]
    Contracts["contracts"]
    Jdbc["core-infrastructure-jdbc"]
    Persistence["infrastructure-jpa<br/>infrastructure-s3"]
    Storage["infrastructure"]
    Events["infrastructure-events"]
    Delivery["infrastructure-kafka<br/>infrastructure-redis<br/>infrastructure-pgmq"]
    Projection["infrastructure-mongodb"]
    AI["adapter-ai"]
    Business --> Kernel
    Business --> Core
    Business --> Contracts
    Kernel --> Core
    Kernel --> Contracts
    Clinical --> Core
    Support --> Core
    Jdbc --> Core
    Jdbc --> Contracts
    Jdbc --> Storage
    Persistence --> Storage
    Delivery --> Events
    Projection --> Events
    Projection --> Storage
    Events --> Contracts
    Events --> Storage
```

예를 들어 `api-care`의 직접 의존 대상은 `api-kernel`, `core`, `contracts` 세 개다.
`api-personal`의 테스트가 `api-imaging`을 사용해도 운영 의존 관계에는 포함하지 않는다.
`adapter-ai`는 서버 내부의 다른 모듈에 의존하지 않는다.

다른 Gradle 빌드에서 가져오는 의존성은 위 그림과 분리해 읽는다.

| 서버 모듈 | 별도 빌드 | 목적 |
| --- | --- | --- |
| `core` | `openhealth-domain` | 공유 모델과 업무 규칙 |
| `core-infrastructure-jdbc` | `openhealth-infrastructure-jdbc` | JDBC 저장 구현 |
| `api-fhir` | `openhealth-infrastructure-fhir-api` | FHIR 형식 변환 |
| `adapter-ai` | `openhealth-infrastructure-ai` | AI 저장소 연계 |

## 소스 경로와 컴파일 소유권

이 그림의 화살표는 **원본 소스 → 컴파일하는 모듈**이다. 패키지는 `us.myong.openhealth` 아래의 상대 이름이다.
기존 소스를 그대로 두고 Gradle의 `srcDir`과 `include`·`exclude`로 소유권을 나눈다.

```mermaid
flowchart LR
    subgraph Source["openhealth-api에 있는 소스"]
        Body["api.body"]
        Image["api.imaging"]
        Care["api.followup · api.reception"]
        Personal["api.personal"]
        Launcher["진입점 · api.integration · 이 폴더의 api.kernel"]
    end
    Body --> Records["api-records"]
    Image --> Imaging["api-imaging"]
    Care --> Operations["api-care"]
    Personal --> Patient["api-personal"]
    Launcher --> API["api"]
    subgraph EMR["openhealth-app-emr에 있는 소스"]
        Rules["ClinicalRules"]
        Payload["EventPayload · EventSink"]
        Store["EventStore"]
        Security["EmrSecurity"]
        Others["나머지 7개 파일"]
    end
    Rules --> Kernel["api-kernel"]
    Payload --> Storage["infrastructure"]
    Store --> JDBC["core-infrastructure-jdbc"]
    Security --> Auth["spring-security"]
    Others --> API
```

| 패키지 또는 파일 | 소유 모듈 | 잘못 배치하기 쉬운 경우 |
| --- | --- | --- |
| `api.body`, `api.records` | `api-records` | 기존 body 코드를 records 아래로 복사하면 두 원본이 생긴다. |
| `api.imaging`, `api.personal` | 각각 `api-imaging`, `api-personal` | 같은 패키지에 있는 기존 파일과 새 파일의 물리적 모듈이 다를 수 있다. |
| `api.followup`, `api.reception`, `api.care` | `api-care` | reception 소스를 실행 모듈에도 포함하면 중복된다. |
| `api.kernel.application` | 공통 Caller·ChartPages·History는 `api-kernel`, Clinic은 `api` | 패키지 이름만으로 소유 모듈을 선택할 수 없다. |
| `api.kernel.presentation.http`, `api.integration` | `api` | 전송 어댑터와 조립 코드를 공통 kernel에 두면 업무 모듈을 역참조할 수 있다. |
| `api.fhir`, `api.measurements`, `api.dicom`, `api.ai` | 각각 같은 이름의 `api-*` 기능 모듈 | 런타임 서비스 역할이 같아도 독립된 컴파일 모듈이다. |
| `core.<업무>.domain`, `core.kernel.infrastructure.repository` | `core` | 저장 계약에서 JDBC 구현을 참조하지 않는다. |
| `core.kernel.infrastructure.jdbc` | `core-infrastructure-jdbc` | 패키지가 core로 시작해도 SQL 구현은 별도 모듈이다. |
| `infrastructure.storage`, `infrastructure.storage.s3` | 각각 `infrastructure`, `infrastructure-s3` | 공통 계약이 SDK 구현을 참조하지 않는다. |
| `infrastructure.ai`, `infrastructure.security` | 각각 `adapter-ai`, `spring-security` | 패키지 끝 이름만으로 모듈 이름을 추정하지 않는다. |
| `infrastructure.jpa`, `infrastructure.cache` | 각각 `infrastructure-jpa`, `infrastructure-cache` | 조회 구현과 캐시 구현의 직접 의존 대상이 다르다. |
| `infrastructure.events`, `infrastructure.kafka`, `infrastructure.redis`, `infrastructure.pgmq`, `infrastructure.mongodb` | 각각 같은 이름의 `infrastructure-*` 모듈 | MongoDB 투영은 events와 infrastructure 양쪽을 참조한다. |
| 생성 메시지와 스텁 | `contracts` | 직접 작성한 Kotlin 소스를 두지 않는다. |

예를 들어 접수 조회를 수정할 때는 `openhealth-api/src/main/kotlin/us/myong/openhealth/api/reception`에서
원본을 찾는다. 직접 의존성과 컴파일 오류는 `openhealth-api-care`에서 확인한다.
반대로 새 `api.care` 구현은 `openhealth-api-care` 자체의 소스 루트에 둔다.
`api`의 기존 제외 목록에 `api.care`는 없으므로 실행 모듈 폴더에 두면 양쪽이 같은 파일을 선택할 수 있다.

## 변경 검토와 재현

1. **M1** 서버의 `settings.gradle.kts`에서 `include`와 `includeBuild`를 구분한다.
   모듈별 `kotlin.sourceSets.main.kotlin.files`를 수집하고 원본 경로별로 묶는다.
   서버와 공유 EMR의 `src/main/kotlin` 원본을 기준으로 소유자가 0개 또는 2개 이상인 파일을 찾는다.
   생성 코드와 테스트 소스는 별도로 검토한다.
2. **M2** 각 파일에서 Kotlin 소스 루트 아래 디렉터리와 package 선언을 대조한다.
   공유 경로를 가져온 쪽의 include와 원래 모듈의 exclude를 함께 읽는다. 수정한 경로의 모듈까지 기록한다.
3. **M3** 서버 루트에서 `./gradlew verifyArchitecture`를 실행한다.
   [서버 정책](../gradle/openhealth-server.gradle.kts)의 `boundaries`와 실제 직접 프로젝트 의존성이 일치해야 한다.
   그림의 묶음을 개별 모듈로 펼치고 실행 모듈의 의존성을 합친 뒤 **출발지와 목적지 쌍**을 비교한다.
   수만 같고 대상이 다른 경우에도 실패다.

`verifyArchitecture`는 모듈과 직접 의존성, 운영 경로의 패키지와 일부 import를 검사한다.
소스 소유권의 누락·중복, 공유 EMR 원본, 그림과의 일치 여부는 위 절차에서 추가로 확인한다.

검증 기준은 서버 `2b72f8da4f5fe0f47131de65081bcb8b076f387e`와 공유 EMR 저장소
`6b4ea6fdda8217ae45152bfa702d9052dc302155`다. 당시 하위 모듈 24개와 직접 의존 관계 55개를 확인했다.
운영 Kotlin 원본 118개(서버 106개, EMR 12개)는 각각 한 모듈에만 포함됐다.
이 수치는 해당 리비전의 기록이다. 변경 후에는 새 목록으로 [검토 기록지](review-report.md)를 작성한다.
