# 테스트케이스 작성과 라이브러리 선택

**Kotlin 테스트는 항상 Kotest로 작성한다.** 단위·통합·회귀·계약 테스트에 모두 적용한다.
기존 테스트를 수정할 때도 해당 케이스를 Kotest Spec으로 옮기고 기존 단언과 검증 범위를 보존한다.
JUnit Platform은 JVM에서 Kotest를 발견하고 실행하는 기반이다. Jupiter의 `@Test`나 Assertions를 새로 사용하지 않는다.
[auth 사례](auth-reference.md)에 등장하는 도구는 대상 모듈에 필요한 것만 선택한다.

| 위치 | 도구 선택 | 실행과 주의점 |
| --- | --- | --- |
| 공유 Kotlin 라이브러리 | [공유 카탈로그](../gradle/libs.versions.toml)의 Kotest runner·assertions, JUnit Platform | 해당 루트에서 `./gradlew check`. KMP는 실제 대상 소스 집합과 실행한 플랫폼을 기록한다. |
| 서버 | [서버 카탈로그](../gradle/server.versions.toml)와 Kotest runner 및 같은 버전의 assertions | 서버 루트에서 `./gradlew verifyArchitecture`와 `./gradlew check bootJar`. 모듈 간 Kotest 버전을 임의로 맞추지 않는다. |
| DB·HTTP 어댑터 | 기존 Spring Test, 지원되는 경우 DataJpaTest·MockMvc, Ktor 클라이언트라면 MockEngine | 매핑과 HTTP 계약은 격리해 검사한다. 운영 DB 고유 제약·잠금·격리 수준은 동일 엔진의 격리 DB로 검증한다. |
| 협력 객체 | 작은 fake를 우선 사용한다. 기존 MockK 또는 Mockito-Kotlin이 있다면 한 테스트에서 한 방식을 쓴다. | 외부 효과의 횟수와 인자를 확인한다. 내부 메서드 순서에 결합하지 않는다. |
| 이 규약 저장소 | Python 표준 `unittest` | `python3 -m unittest discover -s tests`. 소비자 빌드 결과는 별도로 기록한다. |

## 작성 순서

1. 요구사항 하나를 관찰 가능한 문장으로 쓴다. 예를 들어 “소수 다섯째 자리가 5이면 올림하여 소수 네 자리로 기록한다.”
2. 대상 패키지와 같은 테스트 경로에 `<대상>Test.kt`를 만든다. DB·네트워크 설정이 필요한 검증은
   `<대상>IntegrationTest.kt`로 분리하고 해당 소스 집합이 실행되는지 확인한다.
3. 고정 시각과 합성 ID로 초기 조건을 만든다. 테스트마다 상태를 초기화하고 생성한 자원만 정리한다.
   실제 토큰·환자 데이터·운영 엔드포인트를 사용하지 않는다.
4. 하나의 행위를 실행한 뒤 결과와 관찰 가능한 부수 효과를 검증한다. 실패 시에는 오류 종류와
   남지 않아야 할 데이터도 확인한다. 비동기 검증에는 임의의 sleep 대신 제한 시간과 완료 조건을 둔다.
5. 결함 수정은 같은 입력이 수정 전 실패하고 수정 후 통과한 기록을 남긴다.
   재현이 불가능한 경우 이유와 대체 증거를 적고, 실행하지 않은 항목은 미검증으로 남긴다.

## Kotest 설정

공유 JVM 라이브러리는 `testImplementation(libs.bundles.kotest)`를 사용한다.
서버에서는 `libs.kotest`가 runner를 가리킨다. Kotest가 없는 서버 모듈은 아래 의존성을
해당 모듈의 빌드에 추가한다. 이미 제공되는 의존성과 루트의 `useJUnitPlatform()` 설정은 중복 선언하지 않는다.

```kotlin
dependencies {
    testImplementation(platform(libs.bootPlatform))
    testImplementation(kotlin("reflect"))
    testImplementation(libs.kotest)
    testImplementation("io.kotest:kotest-assertions-core:${libs.versions.kotest.get()}")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
```

기존 Jupiter 테스트가 남아 있다면 이전 중에도 실행 환경을 유지하고 이전 전후에 발견된 사례를 비교한다.
Spring 컨텍스트와 MockMvc가 필요한 경우 Kotest Spec에서 모듈이 지원하는 Spring 연동을 사용한다.
KMP 공통 테스트는 대상 플랫폼용 Kotest 설정을 확인한다. JVM runner만으로 다른 타깃 실행을 입증할 수 없다.

## 예시 · 측정값 반올림과 정밀도

`openhealth-app-api`의 `openhealth-core` 도메인을 대상으로 한다.
`describe`에 행위, `context`에 조건, `it`에 기대 결과를 쓴다. 한 파일에 Spec 하나를 둔다.

```kotlin
package us.myong.openhealth.core.measurements.domain

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

class MeasurementTypeTest : DescribeSpec({
    val now = Instant.EPOCH
    val type = MeasurementType(MeasurementTypeId(UUID(0L, 1L)), "길이", "cm", now)

    describe("측정값 기록") {
        context("소수 다섯째 자리에서 올림이 발생하면") {
            it("소수 네 자리까지 보존한다") {
                val result = type.measure(BigDecimal("1.23445"), now, now)

                result.value shouldBe BigDecimal("1.2345")
                result.value.scale() shouldBe 4
                result.type shouldBe type.id
            }

            it("반올림 후 전체 자릿수가 12를 넘으면 거절한다") {
                shouldThrow<IllegalArgumentException> {
                    type.measure(BigDecimal("99999999.99995"), now, now)
                }
            }
        }
    }
})
```

위 설정을 적용하고 `MeasurementTypeTest.kt`를 대상 모듈의 테스트 경로에 둔 뒤
`./gradlew :openhealth-core:test --tests '*MeasurementTypeTest'`로 두 사례가 모두 실행되는지 확인한다.

## 변경별로 추가할 사례

| 바뀐 경계 | 정상·경계 | 실패와 결과 확인 |
| --- | --- | --- |
| 도메인 | 허용 최솟값·최댓값, 경계 바로 안쪽 | 바로 바깥값과 금지된 전이, 원래 상태 보존 |
| 명령·조회 | 승인된 요청 한 번, 같은 요청 재전송, 빈 페이지 | 주체 불일치, 버전 충돌, 중간 저장 실패 후 행·이력·이벤트 수 |
| DB | 변환 왕복, 이전 스키마의 행, 동시 쓰기 | 유일성 위반, 롤백 후 새 연결 조회, 정렬 동률 |
| HTTP·외부 계약 | 기존 클라이언트, 누락 가능한 필드, 정상 응답 | 오류 코드·본문, 지연·응답 유실·잘못된 형식, 실제 호출 수 |
| 메시지 | 발행·처리·확인 순서 | 재전달, 순서 역전, 워커 중단·재시작 뒤 최종 상태 |

실행한 테스트 이름, 명령, 성공·실패·건너뜀 수와 관찰값을 [리뷰 기록지](review-report.md)에 남긴다.
