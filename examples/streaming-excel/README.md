# streaming-excel

[`notes/02-streaming-excel-export.md`](../../notes/02-streaming-excel-export.md) 의 재현 예제.

같은 행을 **전부 모아서 쓰는 방식**과 **받는 즉시 흘려 쓰는 방식**으로 각각 `.xlsx` 로 내보내고 힙 사용량을 비교한다.

```bash
./mvnw test
```

## 테스트 둘

| 테스트 | 조건 | 보여주는 것 |
|---|---|---|
| `streaming_usesFarLessHeap_thanEager` | 5만 행 | 두 방식 모두 완주. 스트리밍이 힙을 **몇 배 덜 쓴다** |
| `streaming_completes_atSizeWhereEagerDies` | 20만 행 · `-Xmx1g` | **전체 적재 방식이 죽는 크기에서 스트리밍은 완주한다** |

두 번째가 요점이다. 첫 번째는 "더 낫다"를 보여주고, 두 번째는 **"되느냐 안 되느냐"가 갈리는 지점**을 보여준다.

## 실측

`-Xmx1g` 기준.

```
rows=50,000   eager=400~500MB   streaming=70~150MB   (2.8 ~ 6.0배)
rows=200,000  eager=OutOfMemoryError: Java heap space
              streaming=정상 완료
```

> 힙 증가분은 `Runtime.totalMemory() - freeMemory()` 로 잰 것이라 **GC 타이밍에 따라 실행마다 흔들린다.**
> 같은 코드를 세 번 돌린 실측값은 `2.8배` · `4.2배` · `6.0배` 였다. 그래서 테스트 단언도 `2배 미만` 이라는 느슨한 기준을 쓴다.
> 배수의 정확한 값이 아니라 **자릿수와 추세**를 보는 용도다. 정밀하게 재려면 JFR 이나 힙 덤프를 쓴다.

20만 행 OOM 은 추정이 아니라 **실제로 관측한 것**이다. 이 예제를 만들 때 처음에 `ROWS = 200_000` 으로 두 방식을 함께 돌렸다가 전체 적재 쪽에서 터졌고, 그래서 비교 테스트는 5만 행으로 낮추고 20만 행은 스트리밍 단독 완주 테스트로 분리했다.

## 두 방식의 차이

코드는 거의 같다. 다른 것은 **행을 모으느냐**와 **workbook 구현** 둘뿐이다.

| | `EagerExporter` | `StreamingExporter` |
|---|---|---|
| 행 수집 | `List` 에 전부 모은다 | 받는 즉시 쓰고 버린다 |
| Workbook | `XSSFWorkbook` — 시트 전체를 메모리에 | `SXSSFWorkbook(100)` — 윈도 밖은 임시 파일로 |
| 메모리 | 행 수에 **비례** | 윈도 크기만큼 **상수** |
| 뒤에서 앞 행 수정 | 가능 | **불가능** — 윈도 밖은 못 읽는다 |

마지막 행이 스트리밍의 대가다. 합계를 거슬러 채우거나 다 쓴 뒤 서식을 손보는 로직이 있으면 쓸 수 없다.

## 구성

```
src/main/java/dev/fieldnotes/excel/
  RowSource.java           행을 하나씩 흘린다 (DB 커서 흉내)
  EagerExporter.java       전부 모아서 XSSF 로
  StreamingExporter.java   흘리면서 SXSSF 로
src/test/java/dev/fieldnotes/excel/
  MemoryFootprintTest.java
```

`RowSource` 가 `List` 를 만들지 않는 것이 중요하다. 공급자가 전부 모아 버리면 writer 를 아무리 바꿔도 소용없다 — **세 겹 중 한 겹만 고치면 임계만 밀린다**는 것이 본문의 요지다.
