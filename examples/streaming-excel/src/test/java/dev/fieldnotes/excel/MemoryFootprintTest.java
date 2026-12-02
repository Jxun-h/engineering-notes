package dev.fieldnotes.excel;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 같은 행 수를 두 방식으로 내보내고 힙 증가분을 비교한다.
 *
 * <p>코드는 거의 같다. 다른 것은 workbook 구현과, 행을 모으느냐 흘리느냐뿐이다.
 */
class MemoryFootprintTest {

    /**
     * 5만 행. 양쪽 방식이 모두 완주하는 크기여야 비교가 된다.
     *
     * <p>20만 행 + {@code -Xmx1g} 에서는 전체 적재 방식이 OutOfMemoryError 로 죽는다.
     * 스트리밍 방식은 같은 조건에서 통과한다 — 그게 이 예제의 요지다.
     */
    private static final int ROWS = 50_000;

    @Test
    @DisplayName("스트리밍 방식은 전체 적재 방식보다 힙을 훨씬 덜 쓴다")
    void streaming_usesFarLessHeap_thanEager() throws Exception {
        long eager = heapDelta(() ->
                new EagerExporter().export(RowSource.of(ROWS), tmp("eager.xlsx")));
        long streaming = heapDelta(() ->
                new StreamingExporter(100).export(RowSource.of(ROWS), tmp("streaming.xlsx")));

        System.out.printf("%n  rows=%,d  eager=%.1fMB  streaming=%.1fMB  (%.1f배)%n%n",
                ROWS, eager / 1048576.0, streaming / 1048576.0,
                streaming == 0 ? Double.POSITIVE_INFINITY : (double) eager / streaming);

        assertTrue(streaming * 2 < eager,
                "스트리밍 방식이 전체 적재 방식의 절반 미만이어야 한다");
    }

    @Test
    @DisplayName("전체 적재 방식이 OOM 으로 죽는 크기에서도 스트리밍은 완주한다")
    void streaming_completes_atSizeWhereEagerDies() throws Exception {
        Path target = tmp("large.xlsx");

        // 20만 행 + -Xmx1g. 같은 조건에서 EagerExporter 는 OutOfMemoryError 로 죽는다.
        new StreamingExporter(100).export(RowSource.of(200_000), target);

        assertTrue(Files.size(target) > 0, "파일이 만들어져야 한다");
    }

    private Path tmp(String name) throws Exception {
        return Files.createTempDirectory("xlsx").resolve(name);
    }

    /** 실행 전후의 사용 힙 차이. GC 타이밍에 영향받으므로 배수 비교에만 쓴다. */
    private long heapDelta(ThrowingRunnable body) throws Exception {
        Runtime rt = Runtime.getRuntime();
        System.gc();
        Thread.sleep(100);
        long before = rt.totalMemory() - rt.freeMemory();
        body.run();
        long after = rt.totalMemory() - rt.freeMemory();
        return Math.max(1, after - before);
    }

    interface ThrowingRunnable { void run() throws Exception; }
}
