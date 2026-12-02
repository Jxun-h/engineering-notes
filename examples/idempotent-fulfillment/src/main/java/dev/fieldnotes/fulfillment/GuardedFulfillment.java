package dev.fieldnotes.fulfillment;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 가드를 DB 제약으로 내린 쪽. 두 겹이고, 각 겹이 막는 대상이 다르다.
 *
 * <ol>
 *   <li><b>멱등키</b> — 같은 요청의 재전송. {@code fulfillment_log.request_id} PK 가 거절한다.</li>
 *   <li><b>조건부 UPDATE</b> — 서로 다른 요청의 중복 수행. 상태 전이를 WHERE 절로 옮기고
 *       영향 행 수를 검사한다. 읽기와 쓰기가 한 문장이라 틈이 없다.</li>
 * </ol>
 *
 * <p>두 겹이 모두 필요하다. 사용자가 버튼을 두 번 누르면 요청 키가 서로 달라 1겹에 걸리지
 * 않고, 클라이언트가 같은 요청을 재전송하면 2겹만으로는 "이미 전이됨"과 "정상 중복"을
 * 구분하지 못한다.
 *
 * <p>claim 은 본 작업과 <b>같은 트랜잭션</b> 안에 있다. 따로 커밋하면 본 작업이 실패했을 때
 * claim 만 남아 재시도가 영원히 막힌다.
 *
 * <p>PostgreSQL 로 옮길 때 주의: 트랜잭션 안에서 문장 하나가 실패하면 트랜잭션 전체가
 * abort 된다. 아래처럼 중복 예외를 잡아 계속 진행하려면 {@code SAVEPOINT} 가 필요하다.
 * MySQL·H2 는 문장 단위로 실패하고 트랜잭션은 살아 있다.
 */
public class GuardedFulfillment {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Runnable slowStep;

    public GuardedFulfillment(JdbcTemplate jdbc, TransactionTemplate tx, Runnable slowStep) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.slowStep = slowStep;
    }

    public void complete(String orderId, String requestId) {
        tx.executeWithoutResult(status -> {
            if (!claim(requestId, orderId)) {
                return;                      // 1겹: 이 요청은 이미 들어온 적이 있다
            }

            slowStep.run();

            int moved = jdbc.update(
                    "update fulfillment_order set status = 'SHIPPED' "
                            + "where order_id = ? and status = 'READY'", orderId);

            if (moved == 0) {
                return;                      // 2겹: 다른 요청이 이미 전이시켰다
            }
            // 여기 도달한 요청은 정확히 하나다.

            int quantity = jdbc.queryForObject(
                    "select quantity from fulfillment_order where order_id = ?", Integer.class, orderId);
            String sku = jdbc.queryForObject(
                    "select sku from fulfillment_order where order_id = ?", String.class, orderId);

            jdbc.update("update stock_item set on_hand = on_hand - ? where sku = ?", quantity, sku);

            // 3겹: 무엇을 얼마나 깎았는지 남긴다. 실사 차이를 주문 단위까지 되짚을 수 있다.
            jdbc.update("update fulfillment_log set deducted = ? where request_id = ?", quantity, requestId);
        });
    }

    /**
     * 삽입을 시도하고 중복이면 false. "조회해서 없으면 삽입"은 같은 TOCTOU 를 반복할 뿐이라
     * 쓰지 않는다 — 판정 주체는 애플리케이션이 아니라 DB 여야 한다.
     */
    private boolean claim(String requestId, String orderId) {
        try {
            jdbc.update("insert into fulfillment_log (request_id, order_id, deducted) values (?, ?, 0)",
                    requestId, orderId);
            return true;
        } catch (DuplicateKeyException alreadySeen) {
            return false;
        }
    }
}
