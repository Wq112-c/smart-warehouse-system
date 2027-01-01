package com.sky.service.impl;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.context.SaTokenContext;
import cn.dev33.satoken.spring.SaTokenContextForSpring;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import com.alibaba.druid.pool.DruidDataSource;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.cache.HomeStatisticsCache;
import com.sky.config.GlobalExceptionHandler;
import com.sky.config.SaTokenWebConfig;
import com.sky.controller.WarehouSestaff.StockController;
import com.sky.entity.Stock;
import com.sky.mapper.StockMapper;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DuplicateKeyException;
import com.sky.cache.CacheInvalidationService;
import com.sky.cache.CatalogCache;
import com.sky.cache.CacheStore;
import com.sky.mapper.CacheInvalidationMapper.Scope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 只连接独立 MySQL 8 的 p102_stock_test（物料、库存、流水及四张权限表，已应用 P1-02）。
 * stock_probe 仅在测试库内写入数据和创建故障触发器，另需读取 performance_schema 的两张锁表。
 */
@EnabledIfEnvironmentVariable(named = "P102_MYSQL_PORT", matches = "[0-9]{4,5}")
@SpringJUnitConfig(ManualStockIntegrationTest.Config.class)
@WebAppConfiguration
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ManualStockIntegrationTest {
    @Configuration
    @EnableWebMvc
    @EnableTransactionManagement
    @MapperScan(basePackageClasses = StockMapper.class)
    @Import({SaTokenWebConfig.class, StpInterfaceImpl.class, GlobalExceptionHandler.class, StockController.class,
            StockServiceImpl.class, MaterialServiceImpl.class, HomeStatisticsCache.class,
            CatalogCache.class, CacheInvalidationService.class})
    static class Config {
        @Bean(destroyMethod = "close")
        DruidDataSource dataSource() {
            int port = Integer.parseInt(System.getenv("P102_MYSQL_PORT"));
            if (port == 3306 || port < 1024 || port > 65535) throw new IllegalArgumentException("测试端口无效");
            DruidDataSource ds = new DruidDataSource();
            ds.setUrl("jdbc:mysql://127.0.0.1:" + port + "/p102_stock_test?serverTimezone=Asia/Shanghai"
                    + "&characterEncoding=utf-8&useSSL=false&allowPublicKeyRetrieval=true");
            ds.setUsername("stock_probe");
            ds.setPassword(System.getenv("P102_MYSQL_PASSWORD"));
            ds.setMaxActive(26);
            ds.setMaxWait(10000);
            return ds;
        }

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource ds) throws Exception {
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(ds);
            factory.setConfiguration(new MybatisConfiguration());
            factory.setMapperLocations(new ClassPathResource("mapper/StockMapper.xml"));
            return factory.getObject();
        }

        @Bean DataSourceTransactionManager transactions(DataSource ds) { return new DataSourceTransactionManager(ds); }
        @Bean
        CacheStore redis() { return mock(CacheStore.class); }
    }

    @Autowired private WebApplicationContext context;
    @Autowired private DataSource ds;
    @Autowired private StockMapper stock;
    @Autowired private StpInterfaceImpl permissions;
    @Autowired private CacheStore redis;
    private final ObjectMapper json = new ObjectMapper();
    private final long base = ThreadLocalRandom.current().nextLong(1000000L, 900000000L);
    private long goods = base + 10;
    private JdbcTemplate db;
    private MockMvc mvc;
    private StpInterface oldPermissions;
    private SaTokenContext oldContext;
    private String operator, other, visitor;

    @BeforeAll
    void setup() {
        db = new JdbcTemplate(ds);
        assertThat(db.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("p102_stock_test");
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        db.update("INSERT INTO sys_role(id,role_name) VALUES (?, '仓库员'), (?, '普通用户')", base, base + 1);
        String[] keys = {"stock:in", "stock:out", "stock:record"};
        for (int i = 0; i < keys.length; i++) {
            if (count("permission WHERE perm_key=?", keys[i]) == 0) {
                db.update("INSERT INTO permission(id,perm_key) VALUES (?,?)", base + i, keys[i]);
            }
            db.update("INSERT INTO role_perm(id,role_id,perm_id) SELECT ?,?,id FROM permission WHERE perm_key=?",
                    base + i, base, keys[i]);
        }
        db.update("INSERT INTO user_role(id,user_id,role_id) VALUES (?,?,?),(?,?,?),(?,?,?)",
                base, base, base, base + 1, base + 1, base, base + 2, base + 2, base + 1);
        oldContext = SaManager.getSaTokenContext();
        oldPermissions = SaManager.getStpInterface();
        SaManager.setSaTokenContext(new SaTokenContextForSpring());
        SaManager.setStpInterface(permissions);
        operator = StpUtil.createLoginSession(base);
        other = StpUtil.createLoginSession(base + 1);
        visitor = StpUtil.createLoginSession(base + 2);
    }

    @AfterAll
    void restore() {
        try {
            for (String token : new String[]{operator, other, visitor}) {
                if (token != null) StpUtil.logoutByTokenValue(token);
            }
        } finally {
            if (oldPermissions != null) SaManager.setStpInterface(oldPermissions);
            if (oldContext != null) SaManager.setSaTokenContext(oldContext);
        }
    }

    @BeforeEach
    void seed() {
        goods += 3;
        db.update("INSERT INTO material(id,material_name,status,safe_qty) VALUES (?,'A',1,5),(?,'B',1,1)", goods, goods + 1);
        clearInvocations(redis);
    }

    private int count(String filter, Object... args) {
        return db.queryForObject("SELECT COUNT(*) FROM " + filter, Integer.class, args);
    }

    private void opening(int num) {
        db.update("INSERT INTO stock(goods_id,quantity,create_time,update_time) VALUES (?,?,NOW(),NOW())", goods, num);
    }

    private JsonNode send(MockHttpServletRequestBuilder req, String token) throws Exception {
        if (token != null) req.header(StpUtil.getTokenName(), token);
        return json.readTree(mvc.perform(req).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
    }

    private JsonNode move(String dir, String key, long id, int qty, String token) throws Exception {
        String body = json.createObjectNode().put("goodsId", Long.toString(id)).put("quantity", qty)
                .put("requestId", key).put("remark", "test").toString();
        return send(post("/stock/" + dir).contentType("application/json").content(body), token);
    }

    private JsonNode ok(String dir, String key, int qty) throws Exception {
        JsonNode result = move(dir, key, goods, qty, operator);
        assertThat(result.path("code").asInt(-1)).as(result.toString()).isEqualTo(1);
        if ("out".equals(dir)) assertThat(result.path("data").asText()).isEqualTo("出库成功");
        else assertThat(result.path("data").isNull() || result.path("data").isMissingNode()).isTrue();
        return result;
    }

    private void denied(JsonNode result, String message) {
        assertThat(result.path("code").asInt(-1)).as(result.toString()).isZero();
        assertThat(result.path("msg").asText()).contains(message);
    }

    private void balance(int quantity, int version) {
        assertThat(count("stock WHERE goods_id=?", goods)).isEqualTo(1);
        assertThat(count("stock WHERE goods_id=? AND quantity=? AND version=?", goods, quantity, version)).isEqualTo(1);
    }

    private void ledger(String key, int before, int after) {
        assertThat(count("stock_record WHERE business_source='MANUAL' AND business_no=? AND line_no=1", key)).isEqualTo(1);
        assertThat(count("stock_record WHERE business_no=? AND goods_id=? AND operator=? AND type=? AND num=?"
                + " AND stock_before=? AND stock_after=?", key, goods, Long.toString(base), after > before ? 1 : 2,
                Math.abs(after-before), before, after)).isEqualTo(1);
    }

    @Test
    void sequentialRetryMatchesOriginalResponseAndIndependentKeyWorks() throws Exception {
        String prefix = count("stock_record WHERE business_no IN ('ABC123','ABC456')") == 0 ? "" : base + "-";
        String first = prefix + "ABC123", next = prefix + "ABC456", start = base + "-open";
        JsonNode inbound = ok("in", start, 20);
        assertThat(ok("in", start, 20)).isEqualTo(inbound);
        balance(20, 0);
        ledger(start, 0, 20);
        JsonNode initial = ok("out", first, 3);
        balance(17, 1);
        // 第一次响应丢失，客户端不依赖返回数据，用完全相同的单号和请求体重发。
        assertThat(ok("out", first, 3)).isEqualTo(initial);
        balance(17, 1);
        ledger(first, 20, 17);
        assertThat(count("stock_record WHERE goods_id=? AND type=2", goods)).isEqualTo(1);
        ok("out", next, 3);
        balance(14, 2);
        ledger(next, 17, 14);
        assertThat(ok("out", first, 3)).isEqualTo(initial);
        balance(14, 2);
        JsonNode history = send(get("/stock/record/" + goods), operator);
        assertThat(history.path("data").size()).isEqualTo(3);
        verify(redis, timeout(3000).times(3)).version(eq(Scope.HOME), anyString());
        System.out.println("Stock acceptance: " + first + " / " + next + ", 20 -> 17 -> 17 -> 14, version=2");
    }

    @Test
    void keyConflictAndPermissionChecksCannotBeBypassed() throws Exception {
        opening(20);
        String key = base + "-conflict";
        ok("out", key, 3);
        denied(move("out", key, goods, 4, operator), "标识冲突");
        denied(move("out", key, goods + 1, 3, operator), "标识冲突");
        denied(move("in", key, goods, 3, operator), "标识冲突");
        denied(move("out", key, goods, 3, other), "标识冲突");
        String changed = json.createObjectNode().put("goodsId", goods).put("quantity", 3)
                .put("requestId", key).put("remark", "changed").toString();
        denied(send(post("/stock/out").contentType("application/json").content(changed), operator), "标识冲突");
        denied(move("out", key, goods, 3, visitor), "权限");
        denied(move("out", key, goods, 3, null), "登录");
        db.update("UPDATE user_role SET role_id=? WHERE user_id=?", base + 1, base);
        try {
            denied(move("out", key, goods, 3, operator), "权限");
        } finally {
            db.update("UPDATE user_role SET role_id=? WHERE user_id=?", base, base);
        }
        balance(17, 1);
        ledger(key, 20, 17);
        assertThatThrownBy(() -> db.update("INSERT INTO stock_record(goods_id,type,num,stock_before,stock_after,"
                + "operator,create_time,business_source,business_no,line_no) VALUES (?,1,3,17,20,'test',NOW(),'MANUAL',?,1)",
                goods, key)).isInstanceOf(DuplicateKeyException.class);
        verify(redis, timeout(3000).times(1)).version(eq(Scope.HOME), anyString());
    }

    @Test
    void invalidInputAndShortageLeaveNoPendingRecord() throws Exception {
        opening(2);
        String key = base + "-short";
        denied(move("in", key, goods + 2, 1, operator), "物料不存在");
        denied(move("out", key, goods, 3, operator), "库存不足");
        denied(move("in", key, goods, Integer.MAX_VALUE, operator), "超出范围");
        balance(2, 0);
        assertThat(count("stock_record WHERE business_no=?", key)).isZero();
        verifyNoInteractions(redis);
        ok("in", base + "-supply", 1);
        ok("out", key, 3);
        balance(0, 2);
        ledger(key, 3, 0);
    }

    @Test
    void ledgerWriteFailureAfterRealStockChangeRollsBackThenAllowsRetry() throws Exception {
        opening(20);
        String key = base + "-fail";
        String trigger = "fail_finish_" + base;
        // 只有库存已写为 17、版本已递增时才令流水更新失败。仅在独立测试库注入故障。
        db.execute("CREATE TRIGGER " + trigger + " BEFORE UPDATE ON stock_record FOR EACH ROW BEGIN "
                + "IF NEW.business_no='" + key + "' AND NEW.stock_after=17 AND EXISTS "
                + "(SELECT 1 FROM stock WHERE goods_id=NEW.goods_id AND quantity=17 AND version=1) "
                + "THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='test ledger failure'; END IF; END");
        try {
            denied(move("out", key, goods, 3, operator), "库存操作未完成");
            balance(20, 0);
            assertThat(count("stock_record WHERE business_no=?", key)).isZero();
            verifyNoInteractions(redis);
        } finally {
            db.execute("DROP TRIGGER " + trigger);
        }
        ok("out", key, 3);
        balance(17, 1);
        ledger(key, 20, 17);
        System.out.println("Stock rollback: failed after quantity=17, restored 20/v0 + 0 records, retry 17/v1 + 1 record");
    }

    @Test
    void staleVersionCannotOverwriteCommittedMovement() throws Exception {
        opening(20);
        Stock stale = stock.select(goods);
        String key = base + "-version";
        ok("out", key, 3);
        stale.setQuantity(11);
        assertThat(stock.updateStockWithVersion(stale)).isZero();
        balance(17, 1);
        ledger(key, 20, 17);
    }

    @ParameterizedTest
    @ValueSource(strings = {"in", "out"})
    void twentyConcurrentRequestsChangeStockOnce(String dir) throws Exception {
        opening(20);
        String key = base + "-race-" + dir;
        int after = "in".equals(dir) ? 23 : 17;
        int clients = 20;
        ExecutorService pool = Executors.newFixedThreadPool(clients);
        CyclicBarrier start = new CyclicBarrier(clients);
        List<Future<JsonNode>> replies = new ArrayList<>();
        try (Connection gate = ds.getConnection(); Statement stmt = gate.createStatement()) {
            gate.setAutoCommit(false);
            stmt.executeQuery("SELECT id FROM stock WHERE goods_id=" + goods + " FOR UPDATE").close();
            try {
                for (int i = 0; i < clients; i++) {
                    replies.add(pool.submit(() -> {
                        start.await(8, TimeUnit.SECONDS);
                        return move(dir, key, goods, 3, operator);
                    }));
                }
                // 观察到一个请求等待库存行，其余 19 个等待同一流水键，才能放行。
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
                int waiting = 0;
                while (waiting < clients - 1 && System.nanoTime() < deadline) {
                    waiting = waiters("stock_record");
                    if (waiting < clients - 1) Thread.sleep(20);
                }
                assertThat(waiting).isEqualTo(clients - 1);
                assertThat(waiters("stock")).isEqualTo(1);
            } finally {
                gate.rollback();
            }
            JsonNode original = replies.get(0).get(12, TimeUnit.SECONDS);
            assertThat(original.path("code").asInt(-1)).as(original.toString()).isEqualTo(1);
            for (Future<JsonNode> reply : replies) assertThat(reply.get(12, TimeUnit.SECONDS)).isEqualTo(original);
            balance(after, 1);
            ledger(key, 20, after);
            assertThat(count("stock_record WHERE goods_id=?", goods)).isEqualTo(1);
            verify(redis, timeout(3000).times(1)).version(eq(Scope.HOME), anyString());
            System.out.println("Stock race " + dir + ": 1 stock waiter + 19 ledger waiters, 20 equal successes, "
                    + "20 -> " + after + ", version=1, records=1");
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    private int waiters(String table) {
        return db.queryForObject("SELECT COUNT(DISTINCT w.REQUESTING_THREAD_ID)"
                + " FROM performance_schema.data_lock_waits w JOIN performance_schema.data_locks l"
                + " ON l.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID"
                + " WHERE l.OBJECT_SCHEMA=DATABASE() AND l.OBJECT_NAME=?", Integer.class, table);
    }
}
