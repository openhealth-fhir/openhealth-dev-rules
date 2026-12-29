# OpenHealth 개발 규약

OpenHealth 모듈의 의존 방향과 계약 관리 기준, 각 저장소에서 독립적으로 실행할 검사 파일을 관리한다.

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

`checkOpenHealthArchitecture`는 루트와 자식 모듈의 Kotlin 소스 및 테스트 파일을
검사한다. 최상위 타입은 파일당 하나로 분리한다. 중첩 타입과 플랫폼별 함수는 유지한다.
정적 검사는 줄 시작의 선언과 명시적 import에 한정되므로 컴파일과 테스트도 실행한다.
