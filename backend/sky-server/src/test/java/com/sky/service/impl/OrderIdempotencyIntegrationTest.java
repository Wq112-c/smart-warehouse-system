package com.sky.service.impl;

import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import com.sky.controller.user.UserController;
import com.sky.dto.UserOrdersDTO;
import com.sky.entity.UserOrderDetailItem;
import com.sky.exception.BaseException;
import com.sky.service.ShoppingCartService;
import com.sky.service.UserOrdersService;
import com.sky.vo.CartVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import com.sky.cache.CacheStore;
import com.sky.mapper.CacheInvalidationMapper.Scope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 复用计价测试的独立 MySQL 8 数据源，测试库须先执行 sql/p1-01-order-request.sql。
 * price_probe 需要 performance_schema.data_locks 和 data_lock_waits 的 SELECT 权限。
 */
@EnabledIfEnvironmentVariable(named = "P0_MYSQL_PORT", matches = "[0-9]{4,5}")
@SpringJUnitConfig(OrderPricingIntegrationTest.TestDb.class)
class OrderIdempotencyIntegrationTest {
    @Autowired private DataSource ds;
    @Autowired private UserController user;
    @Autowired private UserOrdersService orders;
    @Autowired private ShoppingCartService cart;
    @Autowired private PlatformTransactionManager tx;
    @Autowired private CacheStore redis;
    private JdbcTemplate db;
    private final StpLogic original = StpUtil.getStpLogic();
    private final long buyer = ThreadLocalRandom.current().nextLong(3000000000L, 4000000000L);
    private final long other = buyer + 1000000000L;
    private final long supplier = buyer;
    private final long goods = buyer * 2;
    private final String key = UUID.randomUUID().toString();
    private long login = buyer;
    private boolean allowCart = true;

    @BeforeEach
    void seed() {
        db = new JdbcTemplate(ds);
        assertThat(db.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("p0_order_test");
        db.update("INSERT INTO `user`(id,consignee,phone,address) VALUES (?,'a','000','test'),(?,'b','001','test')",
                buyer, other);
        db.update("INSERT INTO supplier(id,supplier_name,status) VALUES (?,'test',1)", supplier);
        db.update("INSERT INTO material(id,material_name,unit_price,status) VALUES (?,'A',8,1),(?,'B',1.25,1)",
                goods, goods + 1);
        StpUtil.setStpLogic(new StpLogic("login") {
            @Override public long getLoginIdAsLong() { return login; }
            @Override public void checkPermission(String permission) {
                assertThat(permission).isEqualTo("cart:manage");
                if (!allowCart) throw new BaseException("无购物车权限");
            }
        });
        clearInvocations(redis);
    }

    @AfterEach
    void restore() {
        StpUtil.setStpLogic(original);
    }

    private UserOrderDetailItem line(long materialId, int num, Long cartId) {
        UserOrderDetailItem item = new UserOrderDetailItem();
        item.setGoodsId(materialId);
        item.setNum(num);
        item.setCartId(cartId);
        item.setPrice(new BigDecimal("0.01"));
        return item;
    }

    private UserOrdersDTO request(Long cartId) {
        UserOrdersDTO dto = new UserOrdersDTO();
        dto.setUserId(other); // 客户端伪造用户 ID
        dto.setSupplierId(supplier);
        dto.setRequestId(key);
        dto.setGoodsList(Collections.singletonList(line(goods, 3, cartId)));
        return dto;
    }

    private int count(String condition, Object... args) {
        return db.queryForObject("SELECT COUNT(*) FROM " + condition, Integer.class, args);
    }

    private void assertSingle(long id) {
        assertThat(count("user_orders WHERE user_id=?", buyer)).isEqualTo(1);
        assertThat(count("user_orders WHERE user_id=? AND id=? AND total_amount=24", buyer, id)).isEqualTo(1);
        assertThat(count("user_order_detail WHERE order_id=?", id)).isEqualTo(1);
        assertThat(count("user_order_detail WHERE order_id=? AND material_id=? AND price=8 AND num=3 AND subtotal=24",
                id, goods)).isEqualTo(1);
        assertThat(count("user_order_request WHERE user_id=? AND request_id=? AND order_id=?", buyer, key, id)).isEqualTo(1);
        verify(redis, timeout(3000).times(1)).version(eq(Scope.HOME), anyString());
    }

    private void assertRolledBack() {
        assertThat(count("user_order_request WHERE user_id=?", buyer)).isZero();
        assertThat(count("user_orders WHERE user_id=?", buyer)).isZero();
        assertThat(count("user_order_detail WHERE material_id IN (?,?)", goods, goods + 1)).isZero();
        verifyNoInteractions(redis);
    }

    @Test
    void lostResponseReturnsOriginalEvenAfterPriceOrStatusChanges() {
        user.createOrder(request(null)); // 丢弃首次成功响应。
        long saved = db.queryForObject("SELECT id FROM user_orders WHERE user_id=?", Long.class, buyer);
        db.update("UPDATE material SET unit_price=19, status=0 WHERE id=?", goods);
        db.update("UPDATE supplier SET status=0 WHERE id=?", supplier);
        UserOrdersDTO retry = request(null);
        retry.getGoodsList().get(0).setPrice(new BigDecimal("999"));
        assertThat(user.createOrder(retry).getData()).isEqualTo(String.valueOf(saved));
        assertThat(orders.createOrder(retry)).isEqualTo(saved);
        assertSingle(saved);
    }

    @Test
    void sameGoodsWithAnotherKeyAreANewPurchase() {
        long first = orders.createOrder(request(null));
        UserOrdersDTO next = request(null);
        next.setRequestId(UUID.randomUUID().toString());
        long second = orders.createOrder(next);
        assertThat(second).isNotEqualTo(first);
        assertThat(orders.createOrder(request(null))).isEqualTo(first);
        assertThat(orders.createOrder(next)).isEqualTo(second);
        assertThat(count("user_orders WHERE user_id=?", buyer)).isEqualTo(2);
        assertThat(count("user_order_detail WHERE material_id=?", goods)).isEqualTo(2);
    }

    @Test
    void sameKeyAndGoodsAreIndependentAcrossAccounts() {
        long a = orders.createOrder(request(null));
        login = other;
        UserOrdersDTO second = request(null);
        second.setUserId(buyer);
        long b = orders.createOrder(second);
        assertThat(b).isNotEqualTo(a);
        assertThat(orders.createOrder(second)).isEqualTo(b);
        assertThat(orders.getById(b).getUserId()).isEqualTo(other);
        login = buyer;
        assertThat(orders.createOrder(request(null))).isEqualTo(a);
        assertThat(orders.getById(a).getUserId()).isEqualTo(buyer);
        assertThat(count("user_order_request WHERE request_id=?", key)).isEqualTo(2);
    }

    @Test
    void databaseRejectsDuplicatePairAndChangedContentsDoNotReuseOrder() {
        long id = orders.createOrder(request(null));
        assertThatThrownBy(() -> db.update("INSERT INTO user_order_request(user_id,request_id,request_hash)"
                + " VALUES (?,?,UNHEX(SHA2('another',256)))", buyer, key)).isInstanceOf(DuplicateKeyException.class);
        UserOrdersDTO different = request(null);
        different.getGoodsList().get(0).setNum(4);
        assertThatThrownBy(() -> orders.createOrder(different)).isInstanceOf(BaseException.class)
                .hasMessageContaining("其他订单内容");
        assertSingle(id);
    }

    @Test
    void failedPurchaseCanRetryWithSameKey() {
        db.update("UPDATE supplier SET status=0 WHERE id=?", supplier);
        assertThatThrownBy(() -> orders.createOrder(request(null))).hasMessageContaining("停用");
        assertRolledBack();
        db.update("UPDATE supplier SET status=1 WHERE id=?", supplier);
        assertSingle(orders.createOrder(request(null)));
    }

    @Test
    void replayPreservesNewAndUnselectedCartRows() {
        cart.addCart(goods, 3, null);
        long oldId = cart.listCart().get(0).getId();
        cart.addCart(goods + 1, 1, null);
        long id = orders.createOrder(request(oldId));
        assertThat(cart.listCart()).extracting(CartVO::getMaterialId).containsExactly(goods + 1);
        cart.addCart(goods, 3, null);
        assertThat(orders.createOrder(request(oldId))).isEqualTo(id);
        assertThat(count("shopping_cart WHERE user_id=? AND material_id=? AND num=3 AND id<>?", buyer, goods, oldId)).isEqualTo(1);
        assertThat(cart.listCart()).hasSize(2);
        assertSingle(id);
    }

    @Test
    void multiLineCheckoutCanReplayInAnotherOrder() {
        cart.addCart(goods, 3, null);
        cart.addCart(goods + 1, 2, null);
        UserOrdersDTO dto = request(null);
        dto.setGoodsList(new java.util.ArrayList<>());
        for (CartVO row : cart.listCart()) {
            dto.getGoodsList().add(line(row.getMaterialId(), row.getNum(), row.getId()));
        }
        long id = orders.createOrder(dto);
        assertThat(cart.listCart()).isEmpty();
        Collections.reverse(dto.getGoodsList());
        assertThat(orders.createOrder(dto)).isEqualTo(id);
        assertThat(count("user_orders WHERE user_id=? AND total_amount=26.50", buyer)).isEqualTo(1);
        assertThat(count("user_order_detail WHERE order_id=?", id)).isEqualTo(2);
        assertThat(count("user_order_request WHERE user_id=? AND order_id=?", buyer, id)).isEqualTo(1);
    }

    @Test
    void staleOrForeignCartCannotPartiallyDeleteOrSaveAnOrder() {
        cart.addCart(goods, 3, null);
        long selected = cart.listCart().get(0).getId();
        cart.addCart(goods + 1, 1, null);
        long changed = cart.listCart().stream().filter(c -> c.getMaterialId() == goods + 1).findFirst().get().getId();
        cart.addCart(goods + 1, 1, null);
        UserOrdersDTO dto = request(selected);
        dto.setGoodsList(Arrays.asList(line(goods, 3, selected), line(goods + 1, 1, changed)));
        assertThatThrownBy(() -> orders.createOrder(dto)).hasMessageContaining("购物车已变化");
        assertThat(cart.listCart()).extracting(CartVO::getNum).containsExactlyInAnyOrder(3, 2);
        login = other;
        cart.addCart(goods, 3, null);
        long foreign = cart.listCart().get(0).getId();
        login = buyer;
        assertThatThrownBy(() -> orders.createOrder(request(foreign))).hasMessageContaining("购物车已变化");
        assertThat(count("shopping_cart WHERE user_id=? AND id=?", other, foreign)).isEqualTo(1);
        allowCart = false;
        assertThatThrownBy(() -> orders.createOrder(request(selected))).hasMessageContaining("无购物车权限");
        assertRolledBack();
    }

    // 在 performance_schema 中确认真实锁等待，避免仅靠线程启动时间推断发生了并发。
    private void awaitLocks(String... tables) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            if (db.queryForList("SELECT DISTINCT l.OBJECT_NAME FROM performance_schema.data_lock_waits w"
                    + " JOIN performance_schema.data_locks l ON l.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID"
                    + " WHERE l.OBJECT_SCHEMA=DATABASE()", String.class).containsAll(Arrays.asList(tables))) return;
            Thread.sleep(20);
        }
        fail("未观察到预期的锁等待 " + Arrays.toString(tables));
    }

    @RepeatedTest(3)
    void concurrentCheckoutReturnsOneCommittedOrder() throws Exception {
        cart.addCart(goods, 3, null);
        long cartId = cart.listCart().get(0).getId();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try (Connection gate = ds.getConnection(); Statement stmt = gate.createStatement()) {
            gate.setAutoCommit(false);
            stmt.executeQuery("SELECT id FROM shopping_cart WHERE id=" + cartId + " FOR UPDATE").close();
            Future<Long> a = pool.submit(() -> orders.createOrder(request(cartId)));
            Future<Long> b = pool.submit(() -> orders.createOrder(request(cartId)));
            try {
                awaitLocks("shopping_cart", "user_order_request");
                assertThat(count("user_orders WHERE user_id=?", buyer)).isZero();
            } finally {
                gate.rollback();
            }
            long first = a.get(6, TimeUnit.SECONDS);
            long second = b.get(6, TimeUnit.SECONDS);
            assertThat(second).isEqualTo(first);
            assertThat(cart.listCart()).isEmpty();
            assertSingle(first);
            System.out.println("Order race: cart and request waits, IDs=" + first + "/" + second + ", rows=1/1/1");
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void waiterCreatesOrderIfFirstTransactionRollsBack() throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        CountDownLatch inserted = new CountDownLatch(1), release = new CountDownLatch(1);
        try {
            Future<Long> first = pool.submit(() -> new TransactionTemplate(tx).execute(status -> {
                long id = orders.createOrder(request(null));
                inserted.countDown();
                try {
                    if (!release.await(8, TimeUnit.SECONDS)) throw new IllegalStateException("等待回滚超时");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
                status.setRollbackOnly();
                return id;
            }));
            assertThat(inserted.await(5, TimeUnit.SECONDS)).isTrue();
            // 等待者发起相同请求。独立观察线程确认它被唯一键阻塞后再回滚首个事务。
            CompletableFuture<Void> witness = CompletableFuture.runAsync(() -> {
                try {
                    awaitLocks("user_order_request");
                } catch (Exception ex) {
                    throw new CompletionException(ex);
                } finally {
                    release.countDown();
                }
            });
            long stored = orders.createOrder(request(null));
            witness.get(6, TimeUnit.SECONDS);
            long rolledBack = first.get(6, TimeUnit.SECONDS);
            assertThat(stored).isNotEqualTo(rolledBack);
            assertThat(orders.getById(rolledBack)).isNull();
            assertThat(orders.createOrder(request(null))).isEqualTo(stored);
            assertSingle(stored);
            System.out.println("Order rollback race: rolled back=" + rolledBack + ", committed=" + stored);
        } finally {
            release.countDown();
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        }
    }
}
