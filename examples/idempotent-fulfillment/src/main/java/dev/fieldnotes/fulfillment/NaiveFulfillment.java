package dev.fieldnotes.fulfillment;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 가드가 없는 쪽. 상태를 읽어 보고 조건문으로 거르는, 가장 흔한 형태다.
 *
 * <p>두 요청이 겹치면 둘 다 {@code READY} 를 읽는다. 첫 번째가 아직 커밋하지 않았기
 * 때문이다. 읽는 시점과 쓰는 시점 사이의 틈(TOCTOU)으로 재고가 두 번 깎인다.
 */
public class NaiveFulfillment {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    /** 처리가 느려지는 구간을 흉내 낸다. 테스트에서 두 요청의 실행 창을 겹치게 만드는 데 쓴다. */
    private final Runnable slowStep;

    public NaiveFulfillment(JdbcTemplate jdbc, TransactionTemplate tx, Runnable slowStep) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.slowStep = slowStep;
    }

    public void complete(String orderId) {
        tx.executeWithoutResult(status -> {
            String state = jdbc.queryForObject(
                    "select status from fulfillment_order where order_id = ?", String.class, orderId);

            if (!"READY".equals(state)) {
                return;                      // 이미 처리됐다고 "판단"한다 — 겹치면 통과한다
            }

            slowStep.run();                  // 외부 호출 등으로 길어지는 구간

            int quantity = jdbc.queryForObject(
                    "select quantity from fulfillment_order where order_id = ?", Integer.class, orderId);
            String sku = jdbc.queryForObject(
                    "select sku from fulfillment_order where order_id = ?", String.class, orderId);

            jdbc.update("update stock_item set on_hand = on_hand - ? where sku = ?", quantity, sku);
            jdbc.update("update fulfillment_order set status = 'SHIPPED' where order_id = ?", orderId);
        });
    }
}
