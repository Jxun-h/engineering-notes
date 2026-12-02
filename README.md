# Engineering Notes

> Field notes from building and operating a high-volume commerce order & fulfillment backend —
> what actually broke, why, and what the fix cost. Written as generalized engineering problems,
> with runnable minimal reproductions. Korean content, Java/Spring/MySQL stack.

커머스 주문·물류 백엔드를 만들고 운영하면서 **실제로 터진 문제**를 어떻게 진단하고 고쳤는지 정리한 글 모음입니다.
특정 회사의 코드나 데이터는 담지 않습니다 — 문제의 구조와 해법만 일반화해 새로 썼고, 예제 코드는 전부 이 저장소를 위해 새로 작성했습니다.

## 글

| # | 글 | 주제 | 예제 |
|---|---|---|---|
| 01 | [멱등성 없는 재시도가 재고를 두 번 깎는다](notes/01-idempotent-retry.md) | 동시성 · 멱등성 · TOCTOU | [idempotent-fulfillment](examples/idempotent-fulfillment) |
| 02 | [엑셀 한 번 내보내려다 서버가 죽는다](notes/02-streaming-excel-export.md) | 스트리밍 · 메모리 · fetch size | [streaming-excel](examples/streaming-excel) |
| 03 | [같은 번호가 두 건에 찍히는 이유](notes/03-serial-number-contention.md) | 동시성 · 채번 · 유니크 제약 | |
| 04 | _작성 예정_ — 타임아웃 계층과 커넥션 수명 | 외부 연동 · 커넥션 풀 | |
| 05 | _작성 예정_ — 화면과 배치가 같은 일을 하는 시스템 | 아키텍처 · 분산 스케줄러 | |

## 글의 틀

모든 글이 같은 순서를 따릅니다.

```
한 줄 요약 → 상황 → 증상 → 원인(메커니즘) → 해법 → 버린 대안 → 옮겨 쓸 때 걸리는 것 → 재현 → 일반화
```

"무엇을 했다"보다 **"왜 그 선택이었고 무엇을 포기했는가"** 에 분량을 씁니다.

## 다루는 스택

| 영역 | |
|---|---|
| 언어 · 런타임 | Java 17 / 21 |
| 프레임워크 | Spring Boot 2.x → 3.x (Jakarta 전환), MyBatis |
| 데이터 | MySQL, Oracle, 쿼리 튜닝 · 인덱스 설계 |
| 비동기 · 배치 | Quartz(클러스터), 스케줄러 설계, 콜백 오케스트레이션 |
| 연동 | 멀티 판매채널 API, ERP/WMS 전문, 재시도 · 타임아웃 설계 |
| 운영 | 장애 원인 분석, 성능 프로파일링, 레거시 버전 업그레이드 |

## 이 저장소의 원칙

- 회사 소스코드·스키마·고유 명칭·거래처명·운영 수치를 담지 않습니다.
- 예제 코드는 전부 이 저장소를 위해 새로 작성한 것입니다.
- 수치는 자릿수로만 적습니다 ("수십만 건", "수십 초").
- 커밋 전 [`scripts/check-forbidden.sh`](scripts/check-forbidden.sh) 가 금지 패턴을 기계적으로 검사합니다.
