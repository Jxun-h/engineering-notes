package dev.fieldnotes.excel;

import java.util.Iterator;

/**
 * 행을 한 번에 하나씩 흘린다. DB 커서가 하는 일을 흉내 낸다.
 *
 * <p>핵심은 {@code List} 를 만들지 않는다는 것이다. 몇 행을 요청하든 이 객체가
 * 차지하는 메모리는 같다.
 */
public interface RowSource extends Iterable<Object[]> {

    static RowSource of(int rows) {
        return () -> new Iterator<Object[]>() {
            private int i = 0;

            public boolean hasNext() {
                return i < rows;
            }

            public Object[] next() {
                int n = i++;
                return new Object[] { n, "name-" + n, "2026-12-02", n * 1000L, "비고 " + n };
            }
        };
    }
}
