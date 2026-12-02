package dev.fieldnotes.fulfillment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 재고 100개, 수량 3개짜리 주문 하나. 완료 요청이 겹쳐 들어올 때 재고가 어떻게 되는지 본다.
 *
 * <p>버그를 재현하는 테스트도 통과하도록 단언문을 썼다. 깨진 동작을 고정해 두면 나중에
 * 누가 가드를 걷어냈을 때 테스트가 알려 준다.
 */
class DoubleDeductionTest {

    private static final String ORDER_ID = "ORD-1";
    private static final String SKU = "SKU-1";
    private static final int INITIAL_ON_HAND = 100;
    private static final int ORDER_QUANTITY = 3;

    private JdbcTemplate jdbc;
    private TransactionTemplate tx;

    @BeforeEach
    void setUp() {
        DataSource dataSource = new SimpleDriverDataSource(
                new org.h2.Driver(),
                "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
                "sa", "");

        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(dataSource);

        jdbc = new JdbcTemplate(dataSource);
        tx = new TransactionTemplate(new DataSourceTransactionManager(dataSource));

        jdbc.update("insert into stock_item (sku, on_hand) values (?, ?)", SKU, INITIAL_ON_HAND);
        jdbc.update("insert into fulfillment_order (order_id, sku, quantity, status) values (?, ?, ?, 'READY')",
                ORDER_ID, SKU, ORDER_QUANTITY);
    }

    @Test
    @DisplayName("가드 없음: 요청이 겹치면 재고가 두 번 깎인다")
    void naive_deductsTwice_whenRequestsOverlap() throws Exception {
        CyclicBarrier overlap = new CyclicBarrier(2);
        NaiveFulfillment service = new NaiveFulfillment(jdbc, tx, awaitQuietly(overlap));

        runConcurrently(
                () -> service.complete(ORDER_ID),
                () -> service.complete(ORDER_ID));

        // 둘 다 상태 검사를 통과했다. 차감 문장은 행 잠금으로 직렬화되지만,
        // 두 번째 트랜잭션은 첫 번째가 깎은 값에서 또 깎는다.
        assertEquals(INITIAL_ON_HAND - ORDER_QUANTITY * 2, onHand(),
                "상태 검사 if 문만으로는 중복 차감이 막히지 않는다");
    }

    @Test
    @DisplayName("가드 있음: 서로 다른 요청이 겹쳐도 한 번만 깎인다")
    void guarded_deductsOnce_whenDistinctRequestsOverlap() throws Exception {
        CyclicBarrier overlap = new CyclicBarrier(2);
        GuardedFulfillment service = new GuardedFulfillment(jdbc, tx, awaitQuietly(overlap));

        runConcurrently(
                () -> service.complete(ORDER_ID, "REQ-A"),
                () -> service.complete(ORDER_ID, "REQ-B"));

        assertEquals(INITIAL_ON_HAND - ORDER_QUANTITY, onHand(),
                "조건부 UPDATE 가 동시 중복을 한 번으로 만든다");
        assertEquals("SHIPPED", status());
        // 두 요청 모두 이력에 남는다. 진 쪽은 deducted = 0 으로, 무엇이 무시됐는지도 추적된다.
        assertEquals(List.of(0, ORDER_QUANTITY), deductedAmountsAscending());
    }

    @Test
    @DisplayName("가드 있음: 같은 요청을 다시 보내면 아무 일도 일어나지 않는다")
    void guarded_isNoOp_whenSameRequestRetried() {
        GuardedFulfillment service = new GuardedFulfillment(jdbc, tx, () -> { });

        service.complete(ORDER_ID, "REQ-A");
        service.complete(ORDER_ID, "REQ-A");   // 클라이언트 재전송

        assertEquals(INITIAL_ON_HAND - ORDER_QUANTITY, onHand(),
                "멱등키가 같은 요청의 재전송을 거절한다");
        assertEquals(1, jdbc.queryForObject("select count(*) from fulfillment_log", Integer.class));
    }

    // --- helpers -------------------------------------------------------------

    private void runConcurrently(Runnable first, Runnable second) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> a = pool.submit(first);
            Future<?> b = pool.submit(second);
            a.get(10, TimeUnit.SECONDS);
            b.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }

    /** 두 요청이 같은 지점을 함께 통과하게 만든다. 타이밍에 기대지 않으므로 결과가 결정적이다. */
    private static Runnable awaitQuietly(CyclicBarrier barrier) {
        return () -> {
            try {
                barrier.await(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException("두 요청의 실행 창을 겹치지 못했다", e);
            }
        };
    }

    private int onHand() {
        return jdbc.queryForObject("select on_hand from stock_item where sku = ?", Integer.class, SKU);
    }

    private String status() {
        return jdbc.queryForObject("select status from fulfillment_order where order_id = ?", String.class, ORDER_ID);
    }

    private List<Integer> deductedAmountsAscending() {
        return jdbc.queryForList("select deducted from fulfillment_log order by deducted", Integer.class);
    }
}
