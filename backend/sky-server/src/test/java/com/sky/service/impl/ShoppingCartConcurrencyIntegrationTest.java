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
import com.sky.config.GlobalExceptionHandler;
import com.sky.config.SaTokenWebConfig;
import com.sky.controller.shoppingCart.ShoppingCartController;
import com.sky.mapper.ShoppingCartMapper;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 只连接独立 MySQL 8 的 p103_cart_test（物料、购物车及四张权限表，已应用 P1-03）。
 * cart_probe 仅在测试库内写入模拟数据，另需读取 performance_schema 的两张锁表。
 */
@EnabledIfEnvironmentVariable(named = "P103_MYSQL_PORT", matches = "[0-9]{4,5}")
@SpringJUnitConfig(ShoppingCartConcurrencyIntegrationTest.Config.class)
@WebAppConfiguration
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ShoppingCartConcurrencyIntegrationTest {
    @Configuration
    @EnableWebMvc
    @EnableTransactionManagement
    @MapperScan(basePackageClasses = ShoppingCartMapper.class)
    @Import({SaTokenWebConfig.class, StpInterfaceImpl.class, GlobalExceptionHandler.class, ShoppingCartController.class,
            ShoppingCartServiceImpl.class})
    static class Config {
        @Bean(destroyMethod = "close")
        DruidDataSource dataSource() {
            int port = Integer.parseInt(System.getenv("P103_MYSQL_PORT"));
            if (port == 3306 || port < 1024 || port > 65535) throw new IllegalArgumentException("测试端口无效");
            DruidDataSource ds = new DruidDataSource();
            ds.setUrl("jdbc:mysql://127.0.0.1:" + port + "/p103_cart_test?serverTimezone=Asia/Shanghai"
                    + "&characterEncoding=utf-8&useSSL=false&allowPublicKeyRetrieval=true");
            ds.setUsername("cart_probe");
            ds.setPassword(System.getenv("P103_MYSQL_PASSWORD"));
            ds.setMaxActive(112);
            ds.setMaxWait(25000);
            return ds;
        }

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource ds) throws Exception {
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(ds);
            factory.setConfiguration(new MybatisConfiguration());
            return factory.getObject();
        }

        @Bean DataSourceTransactionManager transactions(DataSource ds) { return new DataSourceTransactionManager(ds); }
    }

    @Autowired private WebApplicationContext context;
    @Autowired private DataSource ds;
    @Autowired private StpInterfaceImpl permissions;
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
        assertThat(db.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("p103_cart_test");
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        db.update("INSERT INTO sys_role(id,role_name) VALUES (?, '采购用户'), (?, '访客')", base, base + 1);
        if (count("permission WHERE perm_key='cart:manage'") == 0) {
            db.update("INSERT INTO permission(id,perm_key) VALUES (?,'cart:manage')", base);
        }
        db.update("INSERT INTO role_perm(id,role_id,perm_id) SELECT ?,?,id FROM permission WHERE perm_key='cart:manage'",
                base, base);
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
        db.update("INSERT INTO material(id,material_name,status,unit_price) VALUES (?,'A',1,6.50),(?,'B',1,0)",
                goods, goods + 1);
    }

    private int count(String filter, Object... args) {
        return db.queryForObject("SELECT COUNT(*) FROM " + filter, Integer.class, args);
    }

    private JsonNode send(MockHttpServletRequestBuilder req, String token) throws Exception {
        if (token != null) req.header(StpUtil.getTokenName(), token);
        return json.readTree(mvc.perform(req).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
    }

    private JsonNode add(String token, long material, int num) throws Exception {
        String body = json.createObjectNode().put("materialId", Long.toString(material)).put("num", num)
                .put("price", "0.01").toString();
        return send(post("/cart/add").contentType("application/json").content(body), token);
    }

    private JsonNode update(String token, long id, int num, int version) throws Exception {
        String body = json.createObjectNode().put("cartId", Long.toString(id)).put("num", num)
                .put("version", version).toString();
        return send(post("/cart/updateNum").contentType("application/json").content(body), token);
    }

    private JsonNode ok(JsonNode result) {
        assertThat(result.path("code").asInt(-1)).as(result.toString()).isEqualTo(1);
        return result.path("data");
    }

    private void denied(JsonNode result, String message) {
        assertThat(result.path("code").asInt(-1)).as(result.toString()).isZero();
        assertThat(result.path("msg").asText()).contains(message);
    }

    private JsonNode current() throws Exception {
        for (JsonNode item : ok(send(get("/cart/list"), operator))) {
            if (item.path("materialId").asLong() == goods) return item;
        }
        throw new AssertionError("列表未返回当前物料");
    }

    private void checkRow(long owner, long material, int num, int version) {
        assertThat(db.queryForList("SELECT CONCAT(num,'/',version) FROM shopping_cart WHERE user_id=? AND material_id=?",
                String.class, owner, material)).containsExactly(num + "/" + version);
    }

    @ParameterizedTest
    @CsvSource({"0,2", "2,2", "0,100"})
    void incrementsAreAtomic(int initial, int clients) throws Exception {
        if (initial > 0) ok(add(operator, goods, initial));
        for (JsonNode result : race(clients, i -> add(operator, goods, 1))) ok(result);
        int version = initial == 0 ? clients - 1 : clients;
        checkRow(base, goods, initial + clients, version);
        assertThat(current().path("version").asInt(-1)).isEqualTo(version);
        System.out.printf("Cart +1 x %d: initial=%d, one row, num=%d, version=%d%n",
                clients, initial, initial + clients, version);
    }

    @Test
    void usersAndMaterialsAreIsolated() throws Exception {
        List<JsonNode> replies = race(4, i -> {
            if (i == 0) return add(operator, goods, 2);
            if (i == 1) return add(other, goods, 3);
            if (i == 2) return add(operator, goods + 1, 7);
            return add(operator, goods, 9);
        });
        for (JsonNode result : replies) ok(result);
        checkRow(base, goods, 11, 1);
        checkRow(base + 1, goods, 3, 0);
        checkRow(base, goods + 1, 7, 0);
        long ownId = current().path("id").asLong();
        JsonNode otherItems = ok(send(get("/cart/list"), other));
        boolean found = false;
        for (JsonNode item : otherItems) {
            assertThat(item.path("id").asLong()).isNotEqualTo(ownId);
            assertThat(item.path("materialId").asLong()).isNotEqualTo(goods + 1);
            if (item.path("materialId").asLong() == goods) {
                assertThat(item.path("num").asInt()).isEqualTo(3);
                found = true;
            }
        }
        assertThat(found).isTrue();
        System.out.println("Cart isolation: four concurrent requests, A/X=11, A/Y=7, B/X=3");
    }

    @Test
    void onlyOneWriterCanUseTheSameVersion() throws Exception {
        ok(add(operator, goods, 2));
        JsonNode snapshot = current();
        long id = snapshot.path("id").asLong();
        assertThat(snapshot.path("version").asInt(-1)).isZero();
        List<JsonNode> results = race(2, i -> update(operator, id, 7 + i, 0));
        int winner = results.get(0).path("code").asInt() == 1 ? 0 : 1;
        assertThat(ok(results.get(winner)).asInt()).isEqualTo(1);
        denied(results.get(1 - winner), "刷新购物车");
        checkRow(base, goods, 7 + winner, 1);
        System.out.println("Cart CAS: 2 writers, one success, one conflict, num=" + (7 + winner) + ", version=1");
        assertThat(ok(update(operator, id, 11, 1)).asInt()).isEqualTo(2);
        checkRow(base, goods, 11, 2);
    }

    @Test
    void incrementRacingWithAbsoluteEditNeverDisappears() throws Exception {
        ok(add(operator, goods, 2));
        long id = current().path("id").asLong();
        List<JsonNode> results = race(2, i -> i == 0 ? add(operator, goods, 1) : update(operator, id, 7, 0));
        ok(results.get(0));
        if (results.get(1).path("code").asInt() == 1) {
            // 先改为 7，再加 1。
            assertThat(ok(results.get(1)).asInt()).isEqualTo(1);
            checkRow(base, goods, 8, 2);
        } else {
            // 先加 1，旧版覆盖请求必须失败。
            denied(results.get(1), "刷新购物车");
            checkRow(base, goods, 3, 1);
        }
        System.out.println("Cart mixed race: " + current().path("num") + " units, version=" + current().path("version"));
    }

    @ParameterizedTest
    @CsvSource({"1,8.00", "0,6.50"})
    void addUsesCommittedMaterialStateWhileAnEditIsInFlight(int status, String price) throws Exception {
        ExecutorService worker = Executors.newSingleThreadExecutor();
        try (Connection editor = ds.getConnection(); Statement stmt = editor.createStatement()) {
            editor.setAutoCommit(false);
            try {
                stmt.executeUpdate("UPDATE material SET status=" + status + ",unit_price=" + price + " WHERE id=" + goods);
                Future<JsonNode> result = worker.submit(() -> add(operator, goods, 1));
                // 确认加购已在等待物料编辑事务，随后才提交调价或停用。
                awaitWaiters("material", 1);
                editor.commit();
                JsonNode response = result.get(10, TimeUnit.SECONDS);
                if (status == 1) {
                    ok(response);
                    checkRow(base, goods, 1, 0);
                    assertThat(count("shopping_cart WHERE material_id=? AND price=8.00", goods)).isOne();
                } else {
                    denied(response, "停用");
                    assertThat(count("shopping_cart WHERE material_id=?", goods)).isZero();
                }
                System.out.println("Cart material edit: status=" + status + ", price=" + price + ", code=" + response.path("code"));
            } finally {
                editor.rollback();
            }
        } finally {
            worker.shutdownNow();
            worker.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void addInvalidatesOldEditsAndKeepsFirstReferencePrice() throws Exception {
        ok(add(operator, goods, 2));
        JsonNode old = current();
        long id = old.path("id").asLong();
        db.update("UPDATE shopping_cart SET create_time='2000-01-01',update_time='2000-01-01' WHERE id=?", id);
        db.update("UPDATE material SET unit_price=8 WHERE id=?", goods);
        ok(add(operator, goods, 1));
        denied(update(operator, id, 9, old.path("version").asInt(-1)), "刷新购物车");
        checkRow(base, goods, 3, 1);
        assertThat(count("shopping_cart WHERE id=? AND price=6.50 AND create_time='2000-01-01' "
                + "AND update_time>create_time", id)).isOne();
        assertThat(current().path("price").asDouble()).isEqualTo(8.0);
    }

    @Test
    void overflowIsRejectedEvenWhenTwoAddsCompeteForTheLastUnit() throws Exception {
        ok(add(operator, goods, Integer.MAX_VALUE - 1));
        List<JsonNode> results = race(2, i -> add(operator, goods, 1));
        int winner = results.get(0).path("code").asInt() == 1 ? 0 : 1;
        ok(results.get(winner));
        denied(results.get(1 - winner), "超出上限");
        checkRow(base, goods, Integer.MAX_VALUE, 1);
        long id = current().path("id").asLong();
        db.update("UPDATE shopping_cart SET update_time='2000-01-01' WHERE id=?", id);
        denied(add(operator, goods, Integer.MAX_VALUE), "超出上限");
        assertThat(count("shopping_cart WHERE id=? AND update_time='2000-01-01'", id)).isOne();
        checkRow(base, goods, Integer.MAX_VALUE, 1);
        System.out.println("Cart limit: one last unit accepted, overflow denied, num=2147483647, version=1");
    }

    @Test
    void invalidInputsAndUnavailableMaterialsCannotMutateCart() throws Exception {
        denied(add(operator, goods, 0), "正整数");
        denied(add(operator, goods, -1), "正整数");
        denied(add(operator, goods + 2, 1), "不存在");
        for (String bad : new String[]{"1.5", "2147483648"}) {
            String body = "{\"materialId\":" + goods + ",\"num\":" + bad + "}";
            JsonNode response = send(post("/cart/add").contentType("application/json").content(body), operator);
            denied(response, "格式");
            if ("2147483648".equals(bad)) {
                assertThat(response.path("msg").asText()).contains("2147483647");
            }
        }
        assertThat(count("shopping_cart WHERE material_id=?", goods)).isZero();
        ok(add(operator, goods, 2));
        long id = current().path("id").asLong();
        denied(update(operator, id, 0, 0), "正整数");
        denied(update(operator, id, 5, -1), "版本");
        for (String extra : new String[]{"", ",\"version\":0.9"}) {
            String body = "{\"cartId\":" + id + ",\"num\":6" + extra + "}";
            denied(send(post("/cart/updateNum").contentType("application/json").content(body), operator),
                    extra.isEmpty() ? "版本" : "格式");
        }
        db.update("UPDATE material SET status=0 WHERE id=?", goods);
        denied(add(operator, goods, 1), "停用");
        denied(update(operator, id, 8, 0), "刷新购物车");
        db.update("UPDATE material SET status=1,unit_price=NULL WHERE id=?", goods);
        denied(add(operator, goods, 1), "单价");
        denied(update(operator, id, 8, 0), "刷新购物车");
        db.update("UPDATE material SET unit_price=-1 WHERE id=?", goods);
        denied(add(operator, goods, 1), "单价");
        checkRow(base, goods, 2, 0);
    }

    @Test
    void loginPermissionAndOwnershipAreEnforced() throws Exception {
        denied(add(null, goods, 1), "登录");
        denied(add(visitor, goods, 1), "权限");
        ok(add(operator, goods, 2));
        long id = current().path("id").asLong();
        denied(update(other, id, 99, 0), "刷新购物车");
        denied(update(visitor, id, 99, 0), "权限");
        checkRow(base, goods, 2, 0);
        assertThat(count("shopping_cart WHERE material_id=?", goods)).isOne();
    }

    private void awaitWaiters(String table, int clients) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(25);
        int waiting = 0;
        while (waiting < clients && System.nanoTime() < deadline) {
            waiting = db.queryForObject("SELECT COUNT(DISTINCT w.REQUESTING_THREAD_ID)"
                    + " FROM performance_schema.data_lock_waits w JOIN performance_schema.data_locks l"
                    + " ON l.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID"
                    + " WHERE l.OBJECT_SCHEMA=DATABASE() AND l.OBJECT_NAME=?", Integer.class, table);
            if (waiting < clients) Thread.sleep(40);
        }
        assertThat(waiting).as("真实 MySQL 等锁连接数").isEqualTo(clients);
        System.out.println("Cart concurrent MySQL waiters=" + waiting + ", table=" + table);
    }

    private interface Request {
        JsonNode run(int index) throws Exception;
    }

    private List<JsonNode> race(int clients, Request request) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(clients);
        CyclicBarrier start = new CyclicBarrier(clients);
        List<Future<JsonNode>> replies = new ArrayList<>();
        try (Connection gate = ds.getConnection(); Statement stmt = gate.createStatement()) {
            gate.setAutoCommit(false);
            // 先锁住目标行或空键所在间隙，确认所有请求同时到达 MySQL 写入点再放行。
            stmt.executeQuery("SELECT id FROM shopping_cart FORCE INDEX(uk_cart_user_material) WHERE user_id IN ("
                    + base + "," + (base + 1) + ") AND material_id IN (" + goods + "," + (goods + 1)
                    + ") FOR UPDATE").close();
            try {
                for (int i = 0; i < clients; i++) {
                    int index = i;
                    replies.add(pool.submit(() -> {
                        start.await(15, TimeUnit.SECONDS);
                        return request.run(index);
                    }));
                }
                awaitWaiters("shopping_cart", clients);
            } finally {
                gate.rollback();
            }
            List<JsonNode> results = new ArrayList<>();
            for (Future<JsonNode> reply : replies) results.add(reply.get(25, TimeUnit.SECONDS));
            return results;
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(10, TimeUnit.SECONDS);
        }
    }
}
