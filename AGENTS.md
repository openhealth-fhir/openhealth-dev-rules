# OpenHealth 개발 규약 작업 지침

- [README](README.md)에서 변경 대상과 적용 범위를 먼저 확인한다. [auth 분석](docs/auth-reference.md)은 참조 자료다.
  서버는 [서버 규격](docs/server.md), 공유 모듈과 클라이언트는 [소비자 규격](docs/consumers.md)을 따른다.
- Kotlin 운영·테스트 코드에 [1파일 1소스와 DDD 계층 규칙](docs/kotlin.md)을 적용한다.
  [Kotlin 테스트는 항상 Kotest](docs/testing.md)로 작성한다. 신규·변경 사례에 다른 테스트 프레임워크를 섞지 않는다.
- 저장·통신을 변경하면 [트랜잭션과 외부 통신](docs/io.md)의 실패 경로를 검증한다.
  규칙을 변경하면 설명, 적용 예와 반례, 검사 범위, 체크리스트를 함께 갱신한다.
- 이 저장소의 검사는 [검증과 배포](README.md)를 따른다. 소비자 사본을 수정하는 `--apply`는 배포 작업에서만 사용한다.
  실행하지 않은 검사는 사유와 함께 미검증으로 남긴다.
- 작업 결과를 인계하거나 다른 에이전트의 변경을 검토할 때 [항목별 체크리스트](docs/checklists.md)와
  [피어·레드팀 절차](docs/review.md)를 적용한다. [기록지](docs/review-report.md)에 대상 SHA, 규칙별 근거,
  재현 가능한 결과와 남은 위험을 기록한다. 자체 확인을 독립 승인으로 표시하지 않는다.
