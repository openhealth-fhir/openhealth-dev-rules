# OpenHealth 개발 규약

OpenHealth의 모듈 경계와 개발·검토 기준을 정의하고 소비자 저장소가 독립적으로 실행할 검사 파일을 관리한다.
Kotlin 코드는 **1파일 1소스**, Kotlin 테스트는 **항상 Kotest**를 적용한다.

## 작업별 안내

| 할 일 | 문서 | 확인할 결과 |
| --- | --- | --- |
| 설계 근거 확인 | [auth 모듈 구조와 구현 사례](docs/auth-reference.md) | 참조한 관행과 OpenHealth에서 달리 적용할 기준 |
| 패키지와 모듈 확인 | [서버 의존 관계와 소스 구조도](docs/structure.md) | 파일별 컴파일 소유권, 직접 의존 대상, 누락·중복 여부 |
| 구현 위치와 이름 결정 | [Kotlin 설계와 코드](docs/kotlin.md) | 모듈 의존 방향, DDD 책임, 파일 분리, 명명과 스타일 |
| 상태 변경·외부 연동 설계 | [트랜잭션, DB와 외부 통신](docs/io.md) | 커밋 경계, 장애 후 데이터와 중복 처리 |
| 테스트 작성 | [Kotest 설정과 예제](docs/testing.md) | 정상·경계·실패 사례와 실행 증거 |
| 에이전트 결과 검토 | [분야별 체크리스트](docs/checklists.md) → [피어·레드팀 절차](docs/review.md) → [기록지](docs/review-report.md) | 같은 리비전의 규칙별 판정, 결함과 재검증 결과 |

## 적용 대상

- [서버 모듈과 패키지](docs/server.md)는 Spring Boot 실행 모듈, 도메인, 저장소, 명령과 조회를 분리하는 기준이다.
- [라이브러리와 클라이언트](docs/consumers.md)는 공유 도메인, 인프라 어댑터, 웹, Swift, Rust의 호환성 기준이다.
- Protobuf 원본과 생성 도구는 형제 Git 저장소 `openhealth-grpc`에 둔다. 필드 번호나 RPC 이름을 변경할 때는 그 저장소의 호환성 검사부터 실행한다.

## 검증과 배포

Python 3.10 이상에서 다음을 실행한다. 기본 모드는 파일을 쓰지 않는다.

```sh
python3 -m unittest discover -s tests
python3 scripts/libraries.py
python3 scripts/consumers.py
```

`libraries.txt`는 관리 대상 Kotlin 저장소 목록이다. 일부만 내려받은 경우 `python3 scripts/libraries.py openhealth-domain`처럼 대상 이름을 지정한다.
두 스크립트는 기본적으로 이 저장소의 상위 폴더를 찾는다. 다른 작업공간은 `--workspace`로 지정한다.
변경 사항을 먼저 검토한 뒤 `--apply`를 붙여 배포한다. 소비자 파일은 각 저장소에서 변경 내역을 검토하고 별도로 버전을 관리한다. 이미 수정 중인 파일은 먼저 조율한다.

검사 파일과 버전 카탈로그의 원본은 이 저장소에 있다. 소비자에 복사한 파일은 독립 체크아웃과 오프라인 빌드를 위한 것이다. 런타임에 규약 저장소를 조회하지 않는다.
규약 변경 시 여기서 검증하고 해당 소비자에서도 빌드와 테스트를 실행한다. CI에서 사용할 때는 검증할 커밋을 고정한다.

## 추가 어댑터와 검사 범위

Goodoc과 Ddocdoc은 독립 배포하는 선택 모듈이다. 체크아웃이 있으면 자동 검사하며,
다른 작업공간에서는 `--workspace`와 저장소 이름을 함께 지정한다.
라이브러리 버전 카탈로그는 JVM, KMP, CLI, JPA에서 공유한다. 같은 라이브러리의
서로 다른 버전은 별칭을 구분한다. 기존 버전과 정확히 일치하는 좌표만 변환한다.

| 검사 | 자동 확인 범위 | 별도로 검토할 항목 |
| --- | --- | --- |
| [라이브러리 검사](gradle/openhealth-library.gradle.kts) `checkOpenHealthArchitecture` | 지정된 Kotlin 소스·테스트 경로의 패키지, 명시적 import, 줄 시작의 복수 타입 선언 | 중첩·별칭·독립 함수·상수, 파일명, 경로 밖 소스 |
| [서버 검사](gradle/openhealth-server.gradle.kts) `verifyArchitecture` | 서버 모듈의 직접 의존, 운영 코드의 패키지와 일부 금지 import·조회 쓰기 패턴 | 1파일 1소스, 테스트 코드와 실행 여부, 실제 트랜잭션·호출 경로 |
| 배포 대조 스크립트 | 검사 파일·카탈로그 일치 및 대상별 정적 검사 | 소비자 컴파일·테스트, 계약 호환성, 실패 후 상태 |

체크리스트의 판정은 [리뷰 절차](docs/review.md)에 따라 남긴다. 정적 검사 통과만으로 수동 검토 항목을 승인하지 않는다.
