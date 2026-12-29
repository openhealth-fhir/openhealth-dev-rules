# 라이브러리와 클라이언트 규격

## Kotlin

[설계·명명·파일 규칙](kotlin.md)을 따르고 운영 코드와 테스트를 함께 검토한다.
신규·변경 Kotlin 테스트는 항상 [Kotest](testing.md)로 작성한다. JUnit Platform은 JVM 실행 기반으로 사용한다.

- `openhealth-domain`의 공개 패키지는 `us.myong.openhealth.domain`이다. model, service, port, error만 둔다. 모델은 외부 프레임워크 및 서비스에 의존하지 않는다. 여러 앱이 공유하는 타입에는 업무별 패키지를 추가하지 않는다.
- `openhealth-infrastructure-*`는 기술 또는 공급자별 구현을 제공한다. 외부 입출력과 형식 변환은 이 계층의 책임이다. 애플리케이션과 EMR 구현을 역참조하지 않는다. 이미 사용 중인 공개 타입의 패키지, 직렬화 값과 서비스 식별자는 유지한다.
- `openhealth-infrastructure`는 어댑터 조립과 통합 검증을 담당한다. 별도로 배포하는 어댑터를 자동으로 런타임 의존성에 추가하지 않는다. `repositories.lock`에는 소비자가 받을 수 있는 커밋만 기록한다.
- Kotlin/JVM, JDK, ktlint, Kotest, 라이브러리 버전은 `gradle/libs.versions.toml`에 고정한다. 하위 모듈은 루트의 버전과 그룹을 사용한다. Kotlin 라이브러리는 explicit API를 유지한다.
- 각 독립 Gradle 루트에서 `./gradlew checkOpenHealthArchitecture`를 실행한다. `check`에도 포함된다. 경로와 패키지 선언, 공유 도메인 파일 위치 및 금지된 import를 검사한다. 완전한 타입 분석이나 통합 시험은 별도로 수행한다.

## 클라이언트

각 저장소에서 `python3 scripts/check-architecture.py`를 실행한다. 이 검사는 명시적인 import와 소스 경로를 검사하며 앱 컴파일을 대체하지 않는다.

| 저장소 | 규칙 |
| --- | --- |
| openhealth-web | EMR 네트워크 전송은 clinicRpc.ts를 통해 생성한다. 생성 메시지를 EMR 경계 밖에서 직접 사용하지 않는다. |
| openhealth-macos-app, openhealth-macos-emr | FHIRKit은 UI 및 앱 타깃과 독립적이다. ChartKit의 기존 인쇄 및 그래픽 의존성은 보존한다. |
| openhealth-swift-imaging-viewer | ViewerKit은 영상 라이브러리에 의존할 수 있다. 앱 및 UI 코드는 실행 타깃에 둔다. |
| openhealth-lib-imaging | Rust 처리 모듈이 C FFI 어댑터를 역참조하지 않는다. |

## 계약

`openhealth-grpc/proto`가 두 v1 패키지의 원본이다. `openhealth-app-api`는 직접 컴파일한다. `openhealth/openhealth-app-emr`는 독립 빌드용 사본을 유지하며 원본이 있으면 비교한다. 웹과 macOS EMR은 생성물을 저장하고 재생성 결과와 비교한다. FHIR R4 JSON, DICOM 및 Rust FFI는 별도 계약이다.

계약 변경 시 `openhealth-grpc`에서 `npm test`와 `npm run check:consumers`를 실행한다. 호환성 기준 파일은 검토 없이 갱신하지 않는다. 사용자 데이터, 원본 문서, 토큰을 테스트에 사용하지 않는다.

## 통합 검증

웹의 기본 개발 프록시와 두 macOS 앱의 FHIR 예시는 로컬 API 8087 포트를 사용한다. FHIR는 /api/fhir, EMR은 /api/emr/v1/, 영상은 /dicom-web 경로를 유지한다. 개별 프록시를 지정할 때는 토큰 수신 권한을 확인한다.
macOS에서는 openhealth-app-api에서 `OPENHEALTH_SWIFT_PROBES=1 ./gradlew check bootJar`를 실행한다. 임시 포트의 API와 모의 PACS를 두고 웹의 실제 생성 클라이언트, FHIRKit 두 구현, 사용자 정의 측정의 레거시 응답을 검증한다.
