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
| 04 | [타임아웃을 늘렸는데 왜 여전히 1분에 끊기나](notes/04-timeout-layers.md) | 외부 연동 · 타임아웃 · 커넥션 풀 | |
| 05 | [화면만 고쳤더니 밤에 배치가 되돌려 놨다](notes/05-dual-entry-points.md) | 아키텍처 · 레이어 경계 | |
| 06 | [아침에 데이터가 비어 있는데 왜 그런지 알 수 없다](notes/06-batch-must-leave-traces.md) | 배치 운영 · 관측 가능성 | |
| 07 | [암호화한 컬럼은 검색할 수 없다](notes/07-encrypted-columns-are-not-searchable.md) | 개인정보 · 설계 트레이드오프 | |
| 08 | [연동할 채널이 하나 늘 때마다 왜 처음부터인가](notes/08-channel-integration.md) | 외부 연동 · 경계 설계 · 공통화 |  |
| 09 | [긁어온 데이터에는 믿을 만한 키가 없다](notes/09-collected-data-has-no-stable-key.md) | 데이터 수집 · 멱등 적재 · 중복 배제 |  |
| 10 | [문구를 코드 밖으로 뺐더니 배포가 둘로 늘었다](notes/10-messages-outside-the-code.md) | 다국어 · 설정 분리 · 배포 결합 |  |
| 11 | [목록과 엑셀이 다른 숫자를 보여준다](notes/11-list-and-export-disagree.md) | 쿼리 중복 · 정합성 |  |
| 12 | [저장과 전송을 한 버튼에 묶으면](notes/12-save-and-send-in-one-button.md) | 트랜잭션 경계 · 상태 설계 |  |
| 13 | [한 칸만 바꿨는데 옆 칸이 같이 바뀐다](notes/13-partial-update-overwrites-everything.md) | 부분 수정 · null 의미 |  |
| 14 | [비밀번호가 바뀌면 배포를 해야 하는 시스템](notes/14-secrets-should-not-need-a-deploy.md) | 설정·비밀 관리 · 보안 |  |
| 15 | [리포트 쿼리는 왜 매주 고치게 되는가](notes/15-report-queries-keep-changing.md) | 집계 기준 · 스냅샷 |  |
| 16 | [버튼을 숨기는 것은 권한이 아니다](notes/16-permission-is-not-a-ui-concern.md) | 권한 · 데이터 접근 범위 |  |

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
