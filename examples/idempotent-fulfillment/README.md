# idempotent-fulfillment

[`notes/01-idempotent-retry.md`](../../notes/01-idempotent-retry.md) 의 재현 예제.

재고 100개, 수량 3개짜리 주문 하나를 놓고 **완료 요청이 겹쳐 들어올 때** 재고가 어떻게 되는지 본다.

```bash
./mvnw test
```

## 테스트 세 개

| 테스트 | 보여주는 것 | 기대 재고 |
|---|---|---|
| `naive_deductsTwice_whenRequestsOverlap` | 상태 검사 `if` 만으로는 중복 차감이 막히지 않는다 | **94** (두 번 깎임) |
| `guarded_deductsOnce_whenDistinctRequestsOverlap` | 조건부 UPDATE 가 동시 중복을 한 번으로 만든다 | 97 |
| `guarded_isNoOp_whenSameRequestRetried` | 멱등키가 같은 요청의 재전송을 거절한다 | 97 |

첫 번째 테스트는 **버그를 재현하면서 통과한다.** 깨진 동작을 단언문으로 고정해 두면, 나중에 누가 가드를 걷어냈을 때 테스트가 알려 준다.

## 결정적으로 만든 방법

타이밍(`sleep`)에 기대면 테스트가 간헐적으로 실패한다. 대신 `CyclicBarrier` 로 두 요청이 **상태 검사와 차감 사이의 같은 지점**을 함께 통과하도록 묶었다. 실행 창이 겹치는 것이 보장되므로 결과가 매번 같다.

## 왜 Spring Boot 가 아닌가

보여주려는 건 프레임워크가 아니라 **DB 의 잠금과 제약이 동시성을 어떻게 결정하는가**다. `spring-jdbc` + H2 + JUnit 만으로 충분하고, 그만큼 읽을 코드가 적다.

## 구성

```
src/main/java/dev/fieldnotes/fulfillment/
  NaiveFulfillment.java      가드 없음 — 상태를 읽고 if 로 거른다
  GuardedFulfillment.java    멱등키(PK 제약) + 조건부 UPDATE + 차감 이력
src/main/resources/schema.sql
src/test/java/dev/fieldnotes/fulfillment/DoubleDeductionTest.java
```
