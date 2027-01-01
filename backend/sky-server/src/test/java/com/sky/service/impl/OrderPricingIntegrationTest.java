package com.sky.service.impl;

import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import com.alibaba.druid.pool.DruidDataSource;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.incrementer.DefaultIdentifierGenerator;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.sky.cache.HomeStatisticsCache;
import com.sky.config.JacksonConfig;
import com.sky.config.MybatisPlusConfig;
import com.sky.controller.admin.AdminController;
import com.sky.controller.user.UserController;
import com.sky.dto.UserOrdersDTO;
import com.sky.entity.UserOrderDetail;
import com.sky.entity.UserOrderDetailItem;
import com.sky.entity.UserOrders;
import com.sky.exception.BaseException;
import com.sky.mapper.MaterialMapper;
import com.sky.service.ShoppingCartService;
import com.sky.service.UserOrdersService;
import com.sky.service.purchaseService;
import com.sky.vo.CartVO;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import com.sky.cache.CacheInvalidationService;
import com.sky.cache.CatalogCache;
import com.sky.cache.CacheStore;
import com.sky.mapper.CacheInvalidationMapper.Scope;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 仅在显式指定独立 MySQL 8 测试实例时运行。使用空的 p0_order_test 库、项目原表结构及 sql/p1-01-order-request.sql。
 * P0_MYSQL_PORT 与 P0_MYSQL_PASSWORD 指向本机临时实例的 price_probe 用户。
 * 用例真实提交并保留测试数据供核对，不加载项目开发库配置。
 */
@EnabledIfEnvironmentVariable(named = "P0_MYSQL_PORT", matches = "[0-9]{4,5}")
@SpringJUnitConfig(OrderPricingIntegrationTest.TestDb.class)
class OrderPricingIntegrationTest {
    // 仅在回滚用例中令两条真实 INSERT 的明细主键冲突。
    private static final ThreadLocal<Long> duplicateId = new ThreadLocal<>();

    @Configuration
    @EnableTransactionManagement(proxyTargetClass = true)
    @MapperScan(basePackageClasses = MaterialMapper.class)
    @Import({MybatisPlusConfig.class, UserOrdersServiceImpl.class, UserOrderDetailServiceImpl.class,
            ShoppingCartServiceImpl.class, MaterialServiceImpl.class, StockServiceImpl.class,
            UserController.class, AdminController.class, HomeStatisticsCache.class,
            CatalogCache.class, CacheInvalidationService.class})
    static class TestDb {
        @Bean(destroyMethod = "close")
        DruidDataSource dataSource() {
            int port = Integer.parseInt(System.getenv("P0_MYSQL_PORT"));
            if (port == 3306 || port < 1024 || port > 65535) {
                throw new IllegalArgumentException("请使用独立测试实例的端口");
            }
            DruidDataSource ds = new DruidDataSource();
            ds.setUrl("jdbc:mysql://127.0.0.1:" + port + "/p0_order_test?serverTimezone=Asia/Shanghai"
                    + "&useUnicode=true&characterEncoding=utf-8&useSSL=false&allowPublicKeyRetrieval=true");
            ds.setUsername("price_probe");
            ds.setPassword(System.getenv("P0_MYSQL_PASSWORD"));
            ds.setMaxWait(5000);
            return ds;
        }

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource ds, MybatisPlusInterceptor pagination) throws Exception {
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(ds);
            factory.setConfiguration(new MybatisConfiguration());
            factory.setPlugins(pagination);
            factory.setMapperLocations(new ClassPathResource("mapper/StockMapper.xml"));
            DefaultIdentifierGenerator normal = new DefaultIdentifierGenerator();
            factory.setGlobalConfig(GlobalConfigUtils.defaults().setIdentifierGenerator(row ->
                    row instanceof UserOrderDetail && duplicateId.get() != null
                            ? duplicateId.get() : normal.nextId(row)));
            return factory.getObject();
        }

        @Bean
        DataSourceTransactionManager transactions(DataSource ds) {
            return new DataSourceTransactionManager(ds);
        }

        @Bean
        CacheStore redisTemplate() {
            return mock(CacheStore.class);
        }

        @Bean
        purchaseService purchases() {
            return mock(purchaseService.class);
        }
    }

    @Autowired private DataSource dataSource;
    @Autowired private UserOrdersService orders;
    @Autowired private ShoppingCartService cart;
    @Autowired private AdminController admin;
    @Autowired private UserController user;
    @Autowired private CacheStore redis;
    private JdbcTemplate db;
    private final StpLogic previous = StpUtil.getStpLogic();
    private final long buyer = ThreadLocalRandom.current().nextLong(1000000, 1000000000);
    private final ThreadLocal<Long> login = new ThreadLocal<>();
    private final long supplier = buyer;
    private final long first = 2 * buyer;
    private final long second = first + 1;

    @BeforeEach
    void seed() {
        db = new JdbcTemplate(dataSource);
        assertThat(db.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("p0_order_test");
        db.update("INSERT INTO `user`(id,consignee,phone,address) VALUES (?,'test','000','test')", buyer);
        db.update("INSERT INTO supplier(id,supplier_name,status) VALUES (?,'test',1)", supplier);
        db.update("INSERT INTO material(id,material_name,unit_price,status) VALUES (?, 'A', 8.00, 1), (?, 'B', 1.25, 1)",
                first, second);
        StpUtil.setStpLogic(new StpLogic("login") {
            @Override public long getLoginIdAsLong() { return login.get() == null ? buyer : login.get(); }
            @Override public String getLoginIdAsString() { return Long.toString(getLoginIdAsLong()); }
        });
        clearInvocations(redis);
    }

    @AfterEach
    void restore() {
        duplicateId.remove();
        StpUtil.setStpLogic(previous);
    }

    private UserOrderDetailItem line(long id, int quantity, String price) {
        UserOrderDetailItem item = new UserOrderDetailItem();
        item.setGoodsId(id);
        item.setNum(quantity);
        if (price != null) item.setPrice(new BigDecimal(price));
        return item;
    }

    private UserOrdersDTO request(UserOrderDetailItem... items) {
        UserOrdersDTO order = new UserOrdersDTO();
        order.setRequestId(UUID.randomUUID().toString());
        order.setSupplierId(supplier);
        order.setGoodsList(Arrays.asList(items));
        return order;
    }

    private BigDecimal amount(String sql, long id) {
        return db.queryForObject(sql, BigDecimal.class, id);
    }

    private void assertStored(long orderId, int lines, String total) {
        assertThat(amount("SELECT total_amount FROM user_orders WHERE id=?", orderId)).isEqualByComparingTo(total);
        assertThat(amount("SELECT SUM(subtotal) FROM user_order_detail WHERE order_id=?", orderId))
                .isEqualByComparingTo(total);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM user_order_detail WHERE order_id=? AND subtotal=price*num",
                Integer.class, orderId)).isEqualTo(lines);
    }

    private void assertNoOrder() {
        assertThat(db.queryForObject("SELECT COUNT(*) FROM user_order_request WHERE user_id=?", Integer.class, buyer)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM user_orders WHERE user_id=?", Integer.class, buyer)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM user_order_detail WHERE material_id IN (?,?)",
                Integer.class, first, second)).isZero();
        verifyNoInteractions(redis);
    }

    @Test
    void ignoresForgedJsonUnitPriceAndTotal() throws Exception {
        Jackson2ObjectMapperBuilder builder = Jackson2ObjectMapperBuilder.json();
        new JacksonConfig().jacksonCustomizer().customize(builder);
        String json = "{\"requestId\":\"forged-price\",\"supplierId\":" + supplier + ",\"totalAmount\":0.01,\"goodsList\":[{\"goodsId\":"
                + first + ",\"num\":10,\"price\":0.01}]}";
        UserOrdersDTO dto = builder.build().readValue(json, UserOrdersDTO.class);
        long id = Long.parseLong(user.createOrder(dto).getData());
        assertStored(id, 1, "80.00");
        assertThat(amount("SELECT price FROM user_order_detail WHERE order_id=?", id)).isEqualByComparingTo("8.00");
        verify(redis, timeout(3000).times(1)).version(eq(Scope.HOME), anyString());
    }

    @Test
    void oldCartAndLaterPriceChangesCannotRewriteTheSale() {
        db.update("UPDATE material SET unit_price=6.50 WHERE id=?", first);
        cart.addCart(first, 10, new BigDecimal("0.01"));
        CartVO original = cart.listCart().get(0);
        assertThat(original.getPrice()).isEqualByComparingTo("6.50");
        db.update("UPDATE material SET unit_price=8.00 WHERE id=?", first);
        assertThat(amount("SELECT price FROM shopping_cart WHERE id=?", original.getId())).isEqualByComparingTo("6.50");
        assertThat(cart.listCart().get(0).getPrice()).isEqualByComparingTo("8.00");
        long id = orders.createOrder(request(line(first, 10, original.getPrice().toString())));
        db.update("UPDATE material SET unit_price=9.00 WHERE id=?", first);
        assertStored(id, 1, "80.00");
        assertThat(user.getById(id).getData().getItemList().get(0).getPrice()).isEqualByComparingTo("8.00");
    }

    @Test
    void pricesMultipleMaterialsRepeatedLinesAndMissingClientPrice() {
        long id = orders.createOrder(request(line(second, 2, "0"), line(first, 4, null), line(second, 3, "9999")));
        assertStored(id, 3, "38.25");
        assertThat(amount("SELECT SUM(num) FROM user_order_detail WHERE order_id=? AND price=1.25", id))
                .isEqualByComparingTo("5");
    }

    @Test
    void zeroDatabasePriceIsValid() {
        db.update("UPDATE material SET unit_price=0 WHERE id=?", first);
        assertStored(orders.createOrder(request(line(first, 1, "8.00"))), 1, "0.00");
    }

    @Test
    void missingOrDisabledSupplierIsRejected() {
        UserOrdersDTO dto = request(line(first, 1, "8.00"));
        dto.setSupplierId(Long.MAX_VALUE);
        assertThatThrownBy(() -> orders.createOrder(dto)).isInstanceOf(BaseException.class).hasMessageContaining("供应商不存在");
        dto.setSupplierId(supplier);
        db.update("UPDATE supplier SET status=0 WHERE id=?", supplier);
        assertThatThrownBy(() -> orders.createOrder(dto)).isInstanceOf(BaseException.class).hasMessageContaining("供应商已停用");
        assertNoOrder();
    }

    @Test
    void missingDisabledOrUnpricedMaterialRejectsWholeOrder() {
        UserOrdersDTO missing = request(line(first, 2, "8"), line(Long.MAX_VALUE, 1, "1"));
        assertThatThrownBy(() -> orders.createOrder(missing)).isInstanceOf(BaseException.class).hasMessageContaining("不存在的物料");
        UserOrdersDTO dto = request(line(first, 2, "8"), line(second, 1, "1"));
        db.update("UPDATE material SET status=0 WHERE id=?", second);
        assertThatThrownBy(() -> orders.createOrder(dto)).isInstanceOf(BaseException.class).hasMessageContaining("停用");
        db.update("UPDATE material SET status=1,unit_price=NULL WHERE id=?", second);
        assertThatThrownBy(() -> orders.createOrder(dto)).isInstanceOf(BaseException.class).hasMessageContaining("单价无效");
        db.update("UPDATE material SET unit_price=-1 WHERE id=?", second);
        assertThatThrownBy(() -> orders.createOrder(dto)).isInstanceOf(BaseException.class).hasMessageContaining("单价无效");
        assertNoOrder();
    }

    @Test
    void rejectsOutOfRangeSubtotalAndTotalBeforeInserting() {
        UserOrdersDTO dto = request(line(first, 12500000, null));
        assertThatThrownBy(() -> orders.createOrder(dto)).isInstanceOf(BaseException.class).hasMessageContaining("小计超出");
        db.update("UPDATE material SET unit_price=99999999.99 WHERE id=?", first);
        dto.setGoodsList(Collections.nCopies(101, line(first, 1, null)));
        assertThatThrownBy(() -> orders.createOrder(dto)).isInstanceOf(BaseException.class).hasMessageContaining("总金额超出");
        assertNoOrder();
    }

    @Test
    void duplicateDetailKeyRollsBackRealHeaderAndBatch() {
        duplicateId.set(buyer);
        UserOrdersDTO dto = request(line(first, 1, null), line(second, 1, null));
        assertThatThrownBy(() -> orders.createOrder(dto))
                .hasRootCauseInstanceOf(SQLIntegrityConstraintViolationException.class);
        assertNoOrder();

        // 同一个请求标识可以在明细写入故障解除后重新提交。
        duplicateId.remove();
        long orderId = orders.createOrder(dto);
        assertStored(orderId, 2, "9.25");
        assertThat(orders.createOrder(dto)).isEqualTo(orderId);
    }

    @Test
    void concurrentPriceCommitIsVisibleToLockingRead() throws Exception {
        ExecutorService worker = Executors.newSingleThreadExecutor();
        try (Connection editor = dataSource.getConnection()) {
            editor.setAutoCommit(false);
            try (PreparedStatement update = editor.prepareStatement("UPDATE material SET unit_price=9.50 WHERE id=?")) {
                update.setLong(1, first);
                update.executeUpdate();
                Future<Long> result = worker.submit(() -> orders.createOrder(request(line(first, 2, "8.00"))));
                // 确认下单线程已被当前改价事务阻塞，再提交改价。
                long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(1500);
                boolean blocked = false;
                try (Statement check = editor.createStatement()) {
                    while (!blocked && System.nanoTime() < deadline) {
                        try (java.sql.ResultSet waiting = check.executeQuery(
                                "SELECT 1 FROM performance_schema.data_lock_waits w JOIN performance_schema.threads t"
                                + " ON t.THREAD_ID=w.BLOCKING_THREAD_ID WHERE t.PROCESSLIST_ID=CONNECTION_ID()")) {
                            blocked = waiting.next();
                        }
                        if (!blocked) Thread.sleep(20);
                    }
                }
                assertThat(blocked).isTrue();
                editor.commit();
                assertStored(result.get(5, TimeUnit.SECONDS), 1, "19.00");
            } finally {
                editor.rollback();
            }
        } finally {
            worker.shutdownNow();
            worker.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void timeoutAbortsOrderAndReleasesEarlierLocks(boolean blockSupplier) throws Exception {
        try (Connection editor = dataSource.getConnection()) {
            editor.setAutoCommit(false);
            try (Statement stmt = editor.createStatement()) {
                String target = blockSupplier ? "supplier WHERE id=" + supplier : "material WHERE id=" + first;
                stmt.executeQuery("SELECT id FROM " + target + " FOR UPDATE NOWAIT").close();
                UserOrdersDTO dto = request(line(first, 1, null));
                long start = System.nanoTime();
                assertThatThrownBy(() -> orders.createOrder(dto))
                        .isInstanceOf(BaseException.class).hasMessageContaining("正在更新");
                assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)).isBetween(1700L, 5000L);
                // 物料超时时，先前获得的供应商共享锁必须已释放。
                stmt.executeQuery("SELECT id FROM supplier WHERE id=" + supplier + " FOR UPDATE NOWAIT").close();
                assertNoOrder();
            } finally {
                editor.rollback();
            }
        }
    }

    @Test
    void twoBuyersCanOrderTheSameMaterials() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        long otherBuyer = buyer + 1000000000L;
        db.update("INSERT INTO `user`(id,consignee,phone,address) VALUES (?,'other','001','test')", otherBuyer);
        CyclicBarrier ready = new CyclicBarrier(2);
        try {
            Future<Long> a = pool.submit(() -> {
                ready.await(3, TimeUnit.SECONDS);
                return orders.createOrder(request(line(first, 1, null), line(second, 1, null)));
            });
            Future<Long> b = pool.submit(() -> {
                ready.await(3, TimeUnit.SECONDS);
                login.set(otherBuyer);
                try {
                    return orders.createOrder(request(line(second, 2, null), line(first, 2, null)));
                } finally {
                    login.remove();
                }
            });
            long idA = a.get(6, TimeUnit.SECONDS);
            long idB = b.get(6, TimeUnit.SECONDS);
            assertThat(idA).isNotEqualTo(idB);
            assertThat(orders.getById(idA).getUserId()).isEqualTo(buyer);
            assertThat(orders.getById(idB).getUserId()).isEqualTo(otherBuyer);
            assertStored(idA, 2, "9.25");
            assertStored(idB, 2, "18.50");
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    @Tag("regression")
    void checkoutPayAndAuditPreserveAmountsAndStockRecords() {
        cart.addCart(first, 1, null);
        cart.addCart(first, 2, BigDecimal.ZERO);
        cart.addCart(second, 1, null);
        List<CartVO> items = cart.listCart();
        assertThat(items).hasSize(2);
        CartVO selected = items.stream().filter(v -> v.getMaterialId() == first).findFirst().get();
        assertThat(selected.getNum()).isEqualTo(3);
        cart.updateNum(selected.getId(), 10, selected.getVersion());
        UserOrdersDTO dto = request(line(first, 10, "0.01"));
        long id = Long.parseLong(user.createOrder(dto).getData());
        assertThat(orders.getById(id).getStatus()).isEqualTo(UserOrders.STATUS_PENDING);
        cart.removeBatch(Collections.singletonList(selected.getId()));
        assertThat(cart.listCart()).extracting(CartVO::getMaterialId).containsExactly(second);
        cart.removeOne(cart.listCart().get(0).getId());
        assertThat(cart.listCart()).isEmpty();
        assertThat(user.orderOut(id).getCode()).isEqualTo(1);
        assertThat(orders.getById(id).getStatus()).isEqualTo(UserOrders.STATUS_PAID);
        assertThat(admin.auditPass(id).getCode()).isEqualTo(1);
        assertThat(orders.getById(id).getStatus()).isEqualTo(UserOrders.STATUS_INBOUND);
        assertThat(amount("SELECT quantity FROM stock WHERE goods_id=?", first)).isEqualByComparingTo("10");
        assertThat(admin.auditPass(id).getCode()).isZero();
        assertThat(admin.auditOut(id).getCode()).isEqualTo(1);
        assertThat(orders.getById(id).getStatus()).isEqualTo(UserOrders.STATUS_COMPLETED);
        assertThat(admin.auditOut(id).getCode()).isZero();
        assertThat(amount("SELECT quantity FROM stock WHERE goods_id=?", first)).isEqualByComparingTo("0");
        assertThat(db.queryForList("SELECT CONCAT(type, ':', stock_before, '->', stock_after)"
                + " FROM stock_record WHERE goods_id=? ORDER BY id", String.class, first))
                .containsExactly("1:0->10", "2:10->0");
        assertStored(id, 1, "80.00");
    }

    @Test
    @Tag("regression")
    void failedCheckoutDoesNotRemoveCartRows() {
        cart.addCart(first, 1, null);
        db.update("UPDATE material SET status=0 WHERE id=?", first);
        assertThatThrownBy(() -> orders.createOrder(request(line(first, 1, "8"))))
                .isInstanceOf(BaseException.class).hasMessageContaining("停用");
        assertNoOrder();
        assertThat(cart.listCart()).extracting(CartVO::getMaterialId).containsExactly(first);
    }
}
