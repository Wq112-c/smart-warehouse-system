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
import com.sky.controller.admin.AdminController;
import com.sky.controller.user.UserController;
import com.sky.mapper.PurchaseMapper;
import com.sky.service.MaterialService;
import com.sky.service.StockService;
import com.sky.service.UserOrderDetailService;
import com.sky.service.UserOrdersService;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessResourceFailureException;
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
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 仅连接显式指定的本机独立 MySQL 8 测试实例。需要空的采购、明细和四张权限表。 */
@EnabledIfEnvironmentVariable(named = "P02_MYSQL_PORT", matches = "[0-9]{4,5}")
@SpringJUnitConfig(PurchaseAccessIntegrationTest.Config.class)
@WebAppConfiguration
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PurchaseAccessIntegrationTest {
    @Configuration
    @EnableWebMvc
    @EnableTransactionManagement
    @MapperScan(basePackageClasses = PurchaseMapper.class)
    @Import({SaTokenWebConfig.class, StpInterfaceImpl.class, GlobalExceptionHandler.class,
            PurchaseServiceImpl.class, UserController.class, AdminController.class})
    static class Config {
        @Bean(destroyMethod = "close")
        DruidDataSource dataSource() {
            int port = Integer.parseInt(System.getenv("P02_MYSQL_PORT"));
            if (port == 3306 || port < 1024 || port > 65535) throw new IllegalArgumentException("测试端口无效");
            DruidDataSource ds = new DruidDataSource();
            ds.setUrl("jdbc:mysql://127.0.0.1:" + port + "/p0_purchase_test?serverTimezone=Asia/Shanghai"
                    + "&characterEncoding=utf-8&useSSL=false&allowPublicKeyRetrieval=true");
            ds.setUsername("purchase_probe");
            ds.setPassword(System.getenv("P02_MYSQL_PASSWORD"));
            ds.setMaxWait(5000);
            return ds;
        }

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource ds) throws Exception {
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(ds);
            factory.setConfiguration(new MybatisConfiguration());
            factory.setMapperLocations(new ClassPathResource("mapper/purchaseMapper.xml"),
                    new ClassPathResource("mapper/PurchaseDetailMapper.xml"));
            return factory.getObject();
        }

        @Bean DataSourceTransactionManager transactions(DataSource ds) { return new DataSourceTransactionManager(ds); }
        @Bean HomeStatisticsCache cache() { return mock(HomeStatisticsCache.class); }
        @Bean UserOrdersService orders() { return mock(UserOrdersService.class); }
        @Bean UserOrderDetailService details() { return mock(UserOrderDetailService.class); }
        @Bean MaterialService materials() { return mock(MaterialService.class); }
        @Bean StockService stock() { return mock(StockService.class); }
    }

    @Autowired private WebApplicationContext context;
    @Autowired private DataSource ds;
    @Autowired private StpInterfaceImpl permissions;
    @Autowired private PurchaseMapper purchases;
    @Autowired private HomeStatisticsCache cache;
    private final ObjectMapper json = new ObjectMapper();
    private final long base = ThreadLocalRandom.current().nextLong(100000, 900000000);
    private long nextId = base + 100;
    private JdbcTemplate db;
    private MockMvc mvc;
    private String owner, other, adminA, adminB, warehouse;
    private StpInterface previousPermissions;
    private SaTokenContext previousContext;

    @BeforeAll
    void init() {
        db = new JdbcTemplate(ds);
        assertThat(db.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("p0_purchase_test");
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        // 复现项目中的采购权限。仓库员只有用户订单的全量查看权，不应据此获得采购权限。
        db.update("INSERT INTO sys_role(id,role_name) VALUES (?, '管理员'), (?, '普通用户'), (?, '仓库员')",
                base, base + 1, base + 2);
        String[] keys = {"purchase:query", "purchase:submitAudit", "purchase:audit", "order:listAll"};
        for (int i = 0; i < keys.length; i++) {
            if (db.queryForObject("SELECT COUNT(*) FROM permission WHERE perm_key=?", Integer.class, keys[i]) == 0) {
                db.update("INSERT INTO permission(id,perm_key) VALUES (?,?)", base + i, keys[i]);
            }
        }
        int[][] grants = {{0,0},{0,1},{0,2},{0,3},{1,0},{1,1},{2,3}};
        for (int[] grant : grants) {
            db.update("INSERT INTO role_perm(id,role_id,perm_id) SELECT ?,?,id FROM permission WHERE perm_key=?",
                    nextId++, base + grant[0], keys[grant[1]]);
        }
        previousContext = SaManager.getSaTokenContext();
        previousPermissions = SaManager.getStpInterface();
        SaManager.setSaTokenContext(new SaTokenContextForSpring());
        SaManager.setStpInterface(permissions);
        owner = login(base, 1);
        other = login(base + 1, 1);
        adminA = login(base + 2, 0);
        adminB = login(base + 3, 0);
        warehouse = login(base + 4, 2);
    }

    private String login(long userId, int role) {
        db.update("INSERT INTO user_role(id,user_id,role_id) VALUES (?,?,?)", nextId++, userId, base + role);
        return StpUtil.createLoginSession(userId);
    }

    @AfterAll
    void restore() {
        try {
            for (String token : new String[]{owner, other, adminA, adminB, warehouse}) {
                if (token != null) StpUtil.logoutByTokenValue(token);
            }
        } finally {
            if (previousPermissions != null) SaManager.setStpInterface(previousPermissions);
            if (previousContext != null) SaManager.setSaTokenContext(previousContext);
        }
    }

    @BeforeEach
    void clearCacheMock() {
        reset(cache);
    }

    private long purchase(int state) {
        long id = nextId++;
        db.update("INSERT INTO purchase(id,supplier_id,total_amount,status,remark,create_time,create_user)"
                + " VALUES (?,1,16.00,?,'fixture',NOW(),?)", id, state, base);
        db.update("INSERT INTO purchase_detail(id,purchase_id,goods_id,goods_name,number,price,sub_total)"
                + " VALUES (?,?,1,'test',2,8,16)", id, id);
        return id;
    }

    private int state(long id) {
        return db.queryForObject("SELECT status FROM purchase WHERE id=?", Integer.class, id);
    }

    private JsonNode send(MockHttpServletRequestBuilder request, String token) throws Exception {
        if (token != null) request.header(StpUtil.getTokenName(), token);
        return json.readTree(mvc.perform(request).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsByteArray());
    }

    private JsonNode detail(long id, String token) throws Exception {
        return send(get("/user/user/{id}", id), token);
    }

    private JsonNode submit(long id, String token) throws Exception {
        return send(post("/user/user/submitAudit").contentType("application/json")
                .content("{\"id\":" + id + ",\"createUser\":" + base + ",\"admin\":true,"
                        + "\"totalAmount\":0.01,\"status\":1,\"remark\":\"changed\"}"), token);
    }

    private JsonNode audit(long id, int decision, String token) throws Exception {
        return send(put("/admin/admin/audit").param("id", Long.toString(id))
                .param("auditStatus", Integer.toString(decision)), token);
    }

    private void denied(JsonNode res, String reason) {
        assertThat(res.path("code").asInt(-1)).as(res.toString()).isZero();
        assertThat(res.path("msg").asText()).contains(reason);
        assertThat(res.path("data").isNull() || res.path("data").isMissingNode()).isTrue();
    }

    private void success(JsonNode res) {
        assertThat(res.path("code").asInt()).as(res.toString()).isEqualTo(1);
    }

    @Test
    void scopeProtectsHeaderDetailsAndSubmission() throws Exception {
        long id = purchase(2);
        JsonNode res = detail(id, owner);
        success(res);
        assertThat(res.at("/data/purchaseDetailList/0/purchaseId").asLong()).isEqualTo(id);
        denied(detail(id, other), "不存在或无权");
        denied(submit(id, other), "不存在或无权");
        assertThat(state(id)).isEqualTo(2);
        verifyNoInteractions(cache);
        success(submit(id, owner));
        assertThat(state(id)).isZero();
        JsonNode saved = detail(id, adminA).path("data");
        assertThat(saved.path("createUser").asLong()).isEqualTo(base);
        assertThat(saved.path("totalAmount").asInt()).isEqualTo(16);
        assertThat(saved.path("remark").asText()).isEqualTo("fixture");
        verify(cache).invalidate();
    }

    @Test
    void permissionsDoNotCrossRolesOrModules() throws Exception {
        long id = purchase(2);
        denied(detail(id, null), "登录");
        denied(detail(id, warehouse), "权限");
        denied(submit(id, warehouse), "权限");
        denied(audit(id, 1, warehouse), "权限");
        success(detail(id, adminA));
        success(submit(id, adminA));
        denied(audit(id, 1, owner), "权限");
        assertThat(state(id)).isZero();
        success(audit(id, 1, adminB));
        assertThat(state(id)).isEqualTo(1);
    }

    @Test
    void rejectionResubmissionAndApprovalAreOneWayPerRound() throws Exception {
        long id = purchase(0);
        denied(submit(id, owner), "仅已驳回");
        success(audit(id, 2, adminA));
        assertThat(state(id)).isEqualTo(2);
        denied(audit(id, 1, adminB), "待审核");
        success(submit(id, owner));
        assertThat(state(id)).isZero();
        success(audit(id, 1, adminB));
        denied(submit(id, owner), "仅已驳回");
        denied(submit(id, adminA), "仅已驳回");
        denied(audit(id, 2, adminA), "待审核");
        assertThat(state(id)).isEqualTo(1);
        verify(cache, times(3)).invalidate();
    }

    @Test
    void invalidInputMissingRecordsAndZeroRowsNeverSucceed() throws Exception {
        long id = purchase(0);
        denied(audit(id, 0, adminA), "审核结果");
        denied(audit(id, 99, adminA), "审核结果");
        denied(send(put("/admin/admin/audit").param("id", String.valueOf(id)), adminA), "审核结果");
        denied(detail(Long.MAX_VALUE, owner), "采购单不存在");
        denied(submit(Long.MAX_VALUE, owner), "采购单不存在");
        denied(audit(Long.MAX_VALUE, 1, adminA), "采购单不存在");
        assertThat(purchases.auditPending(id, 3)).isZero();
        assertThat(state(id)).isZero();
        long unknown = purchase(9);
        assertThat(purchases.resubmitRejected(unknown, base, true)).isZero();
        assertThat(purchases.auditPending(unknown, 2)).isZero();
        denied(submit(unknown, owner), "仅已驳回");
        denied(audit(unknown, 1, adminB), "待审核");
        assertThat(state(unknown)).isEqualTo(9);
        verifyNoInteractions(cache);
    }

    @Test
    void errorAfterUpdateRollsBackAndDoesNotLeakSql() throws Exception {
        long id = purchase(0);
        doThrow(new DataAccessResourceFailureException("private SQL: purchase")).when(cache).invalidate();
        denied(audit(id, 1, adminA), "采购单操作失败，请稍后重试");
        assertThat(state(id)).isZero();
    }

    @RepeatedTest(3)
    void oppositeDecisionsContendOnTheSamePendingRow() throws Exception {
        long id = purchase(0);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try (Connection gate = ds.getConnection(); Statement stmt = gate.createStatement()) {
            gate.setAutoCommit(false);
            // 第三个连接先占住目标行，观察两个真实 UPDATE 都在等待后再放行。
            stmt.executeQuery("SELECT id FROM purchase WHERE id=" + id + " FOR UPDATE").close();
            Future<JsonNode> pass = pool.submit(() -> audit(id, 1, adminA));
            Future<JsonNode> reject = pool.submit(() -> audit(id, 2, adminB));
            try {
                long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                int waiters = 0;
                while (waiters < 2 && System.nanoTime() < limit) {
                    try (ResultSet rows = stmt.executeQuery("SELECT COUNT(DISTINCT w.REQUESTING_THREAD_ID)"
                            + " FROM performance_schema.data_lock_waits w JOIN performance_schema.data_locks l"
                            + " ON l.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID"
                            + " WHERE l.OBJECT_SCHEMA=DATABASE() AND l.OBJECT_NAME='purchase'")) {
                        rows.next();
                        waiters = rows.getInt(1);
                    }
                    if (waiters < 2) Thread.sleep(20);
                }
                assertThat(waiters).isEqualTo(2);
            } finally {
                gate.rollback();
            }
            JsonNode a = pass.get(5, TimeUnit.SECONDS);
            JsonNode b = reject.get(5, TimeUnit.SECONDS);
            boolean passed = a.path("code").asInt() == 1;
            success(passed ? a : b);
            denied(passed ? b : a, "待审核");
            assertThat(state(id)).isEqualTo(passed ? 1 : 2);
            verify(cache).invalidate();
            System.out.println("Purchase race: two waiting updates, pass=" + a.path("code")
                    + ", reject=" + b.path("code") + ", stored=" + state(id));
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        }
    }
}
