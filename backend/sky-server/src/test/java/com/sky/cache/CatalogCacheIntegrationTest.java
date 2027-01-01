package com.sky.cache;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.context.SaTokenContext;
import cn.dev33.satoken.spring.SaTokenContextForSpring;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import com.alibaba.druid.pool.DruidDataSource;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.config.GlobalExceptionHandler;
import com.sky.config.MybatisPlusConfig;
import com.sky.config.SaTokenWebConfig;
import com.sky.controller.admin.MaterialController;
import com.sky.controller.admin.SupplierController;
import com.sky.mapper.CacheInvalidationMapper;
import com.sky.mapper.CacheInvalidationMapper.Scope;
import com.sky.mapper.CacheInvalidationMapper.Task;
import com.sky.service.MaterialService;
import com.sky.service.SupplierService;
import com.sky.service.impl.MaterialServiceImpl;
import com.sky.service.impl.StpInterfaceImpl;
import com.sky.service.impl.SupplierServiceImpl;
import com.sky.vo.HomeStatisticsVO;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.StatefulRedisConnection;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.plugin.*;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.mock.web.MockServletContext;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import javax.sql.DataSource;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Statement;
import java.time.Duration;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static com.sky.mapper.CacheInvalidationMapper.Scope.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 仅使用独立 MySQL p110_cache_test 和本测试在临时目录启动的 Redis，不连接项目配置的 Redis。 */
@EnabledIfEnvironmentVariable(named = "P110_MYSQL_PORT", matches = "[0-9]{4,5}")
@EnabledIfEnvironmentVariable(named = "P110_REDIS_SERVER", matches = ".+")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CatalogCacheIntegrationTest {
    private static int port;
    private static final String SECRET = UUID.randomUUID().toString();
    @TempDir static Path dir;

    @Configuration
    @EnableWebMvc
    @EnableTransactionManagement(proxyTargetClass = true)
    @MapperScan(basePackageClasses = CacheInvalidationMapper.class)
    @Import({MybatisPlusConfig.class, SaTokenWebConfig.class, StpInterfaceImpl.class, GlobalExceptionHandler.class,
            SupplierController.class, MaterialController.class, MaterialServiceImpl.class, SupplierServiceImpl.class,
            CacheStore.class, CacheInvalidationService.class, CatalogCache.class, HomeStatisticsCache.class})
    static class Config {
        @Bean(destroyMethod = "close")
        DruidDataSource dataSource() {
            int mysqlPort = Integer.parseInt(System.getenv("P110_MYSQL_PORT"));
            if (mysqlPort < 1024 || mysqlPort == 3306 || mysqlPort > 65535) throw new IllegalArgumentException();
            DruidDataSource ds = new DruidDataSource();
            ds.setUrl("jdbc:mysql://127.0.0.1:" + mysqlPort + "/p110_cache_test?serverTimezone=Asia/Shanghai"
                    + "&characterEncoding=utf-8&useSSL=false&allowPublicKeyRetrieval=true");
            ds.setUsername("cache_probe");
            ds.setPassword(System.getenv("P110_MYSQL_PASSWORD"));
            ds.setMaxWait(5000);
            return ds;
        }

        @Bean RedisProperties redisProperties() {
            RedisProperties props = new RedisProperties();
            props.setHost("127.0.0.1");
            props.setPort(port);
            props.setPassword(SECRET);
            return props;
        }

        @Bean SqlProbe probe() { return new SqlProbe(); }

        @Bean SqlSessionFactory sqlSessionFactory(DataSource ds, MybatisPlusInterceptor paging, SqlProbe probe)
                throws Exception {
            MybatisSqlSessionFactoryBean f = new MybatisSqlSessionFactoryBean();
            f.setDataSource(ds);
            f.setConfiguration(new MybatisConfiguration());
            f.setPlugins(paging, probe);
            return f.getObject();
        }

        @Bean DataSourceTransactionManager transactions(DataSource ds) { return new DataSourceTransactionManager(ds); }
    }

    @Configuration
    @EnableScheduling
    static class Scheduler {}

    // 只暂停已经读完真实业务行的查询，不拦截任务状态和权限 SQL。
    @Intercepts(@Signature(type = StatementHandler.class, method = "query",
            args = {Statement.class, ResultHandler.class}))
    public static class SqlProbe implements Interceptor {
        final AtomicInteger reads = new AtomicInteger();
        volatile CountDownLatch loaded, resume;

        @Override
        public Object intercept(Invocation invocation) throws Throwable {
            String sql = ((StatementHandler) invocation.getTarget()).getBoundSql().getSql().toLowerCase();
            Object result = invocation.proceed();
            if ((sql.contains(" from supplier") || sql.contains(" from material")) && !sql.contains("count(")) {
                reads.incrementAndGet();
                CountDownLatch gate = loaded;
                if (gate != null && gate.getCount() > 0) {
                    gate.countDown();
                    if (!resume.await(15, TimeUnit.SECONDS)) throw new AssertionError("未释放旧查询");
                }
            }
            return result;
        }
    }

    private final ObjectMapper json = new ObjectMapper();
    private final SaTokenContext previousContext = SaManager.getSaTokenContext();
    private final StpInterface previousPermissions = SaManager.getStpInterface();
    private final long base = ThreadLocalRandom.current().nextLong(1000000L, 900000000L);
    private final String tag = "case" + base;
    private AnnotationConfigWebApplicationContext app;
    private MockMvc mvc;
    private String token;
    private Process server;
    private RedisClient client;
    private StatefulRedisConnection<String, String> redis;
    private JdbcTemplate db;
    private SqlProbe probe;
    private CacheInvalidationService jobs;
    private SupplierService suppliers;
    private MaterialService materials;
    private HomeStatisticsCache home;
    private long id;

    private void redisUp() throws Exception {
        server = new ProcessBuilder(System.getenv("P110_REDIS_SERVER"), "cache.conf").directory(dir.toFile())
                .redirectErrorStream(true).redirectOutput(dir.resolve("server.log").toFile()).start();
        await(() -> {
            if (!server.isAlive()) throw new AssertionError("独立 Redis 启动失败");
            try {
                redis = client.connect();
                return "PONG".equals(redis.sync().ping());
            } catch (RuntimeException notReady) {
                return false;
            }
        });
    }

    private void redisDown() throws Exception {
        if (redis != null) redis.close();
        if (server != null && server.isAlive()) {
            server.destroyForcibly();
            assertThat(server.waitFor(8, TimeUnit.SECONDS)).isTrue();
        }
    }

    private void openApp(boolean scheduling) {
        app = new AnnotationConfigWebApplicationContext();
        app.setServletContext(new MockServletContext());
        app.register(Config.class);
        if (scheduling) app.register(Scheduler.class);
        app.refresh();
        db = new JdbcTemplate(app.getBean(DataSource.class));
        assertThat(db.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("p110_cache_test");
        probe = app.getBean(SqlProbe.class);
        suppliers = app.getBean(SupplierService.class);
        materials = app.getBean(MaterialService.class);
        jobs = app.getBean(CacheInvalidationService.class);
        home = app.getBean(HomeStatisticsCache.class);
        SaManager.setStpInterface(app.getBean(StpInterfaceImpl.class));
        mvc = MockMvcBuilders.webAppContextSetup(app).build();
    }

    @BeforeAll
    void setup() throws Exception {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            port = socket.getLocalPort();
        }
        assertThat(port).isNotEqualTo(6379);
        String cfg = "bind 127.0.0.1\nport " + port + "\nsave \"\"\nappendonly no\nrequirepass " + SECRET + "\n";
        Files.write(dir.resolve("cache.conf"), cfg.getBytes(StandardCharsets.US_ASCII));
        client = RedisClient.create(RedisURI.Builder.redis("127.0.0.1", port).withPassword(SECRET.toCharArray())
                .withTimeout(Duration.ofSeconds(2)).build());
        redisUp();
        SaManager.setSaTokenContext(new SaTokenContextForSpring());
        openApp(false);
        db.update("INSERT INTO sys_role(id,role_name) VALUES (?, '缓存测试')", base);
        db.update("INSERT INTO user_role(id,user_id,role_id) VALUES (?,?,?)", base, base, base);
        String[] keys = {"supplier:add","supplier:update","supplier:query","supplier:delete",
                "logistics:add","logistics:update","logistics:query","logistics:delete"};
        for (int i = 0; i < keys.length; i++) {
            if (count("permission WHERE perm_key=?", keys[i]) == 0) {
                db.update("INSERT INTO permission(id,perm_key) VALUES (?,?)", base+i, keys[i]);
            }
            db.update("INSERT INTO role_perm(id,role_id,perm_id) SELECT ?,?,id FROM permission WHERE perm_key=?",
                    base+i, base, keys[i]);
        }
        token = StpUtil.createLoginSession(base);
        System.out.println("Cache isolated " + redis.sync().info("server").split("\r?\n")[1]);
    }

    @AfterAll
    void cleanup() throws Exception {
        try {
            if (app != null) app.close();
            if (token != null) StpUtil.logoutByTokenValue(token);
        } finally {
            SaManager.setSaTokenContext(previousContext);
            SaManager.setStpInterface(previousPermissions);
            redisDown();
            if (client != null) client.shutdown();
        }
    }

    @BeforeEach
    void seed() throws Exception {
        sequence += 10;
        id = sequence + base;
        db.update("INSERT INTO supplier(id,supplier_name,contact_person,status,create_time) VALUES(?,?,?,1,NOW())",
                id, tag + id, "old");
        db.update("INSERT INTO material(id,material_name,status,unit_price,create_time) VALUES(?,?,1,6.50,NOW())",
                id, tag + id);
        jobs.invalidate(SUPPLIER);
        jobs.invalidate(MATERIAL);
        done();
    }

    private long sequence = 100;

    private static void await(BooleanSupplier condition) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() >= until) fail("条件未在 12 秒内满足");
            Thread.sleep(30);
        }
    }

    private int count(String table, Object... args) {
        return db.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class, args);
    }

    private void done() throws Exception {
        await(() -> count("cache_invalidation_task WHERE state='DONE'") == 3);
    }

    private String generation(Scope scope) {
        return db.queryForObject("SELECT generation FROM cache_invalidation_task WHERE scope=?", String.class, scope.name());
    }

    private String versionKey(Scope scope) {
        return CacheStore.prefix(scope, generation(scope)) + "version";
    }

    private String key(Scope scope, String suffix) {
        String prefix = CacheStore.prefix(scope, generation(scope));
        return prefix + redis.sync().get(prefix + "version") + ":" + suffix;
    }

    private JsonNode request(MockHttpServletRequestBuilder query, Object... args) throws Exception {
        if (args.length > 0) query.contentType("application/json").content(json.writeValueAsBytes(args[0]));
        return json.readTree(mvc.perform(query.header(StpUtil.getTokenName(), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
    }

    private JsonNode ok(JsonNode response) {
        assertThat(response.path("code").asInt(-1)).as(response.toString()).isOne();
        return response.path("data");
    }

    private void updateSupplier(String contact) throws Exception {
        ok(request(put("/admin/supplier"), json.createObjectNode().put("id", id)
                .put("supplierName", tag + id).put("contactPerson", contact)));
    }

    private void updateMaterial() throws Exception {
        ok(request(put("/admin/material"), json.createObjectNode().put("id", id)
                .put("materialName", tag + id).put("unitPrice", 8)));
    }

    @Test
    void cacheAsideRoundTripsConcreteTypesAndTtls() throws Exception {
        int start = probe.reads.get();
        assertThat(suppliers.getById(id).getContactPerson()).isEqualTo("old");
        int size = suppliers.listAllSupplier().size();
        assertThat(materials.pageMaterials(1L, 10L, tag + id).getTotal()).isOne();
        int miss = probe.reads.get();
        assertThat(miss - start).isEqualTo(3);
        assertThat(suppliers.getById(id).getCreateTime()).isNotNull();
        assertThat(suppliers.listAllSupplier()).hasSize(size).allSatisfy(row -> assertThat(row.getId()).isNotNull());
        assertThat(materials.pageMaterials(1L, 10L, tag + id).getRecords().get(0).getUnitPrice())
                .isEqualByComparingTo("6.50");
        assertThat(probe.reads.get()).isEqualTo(miss);
        assertThat(redis.sync().ttl(key(SUPPLIER,"info:" + id))).isBetween(595L,720L);
        assertThat(redis.sync().ttl(key(SUPPLIER,"all"))).isBetween(1795L,2160L);
        assertThat(redis.sync().ttl(key(MATERIAL,"page:1:10:" + tag + id))).isBetween(295L,360L);
        HomeStatisticsVO stats = new HomeStatisticsVO();
        stats.setSupplierCount((long) size);
        home.getOrLoad(() -> stats);
        assertThat(home.getOrLoad(() -> { throw new AssertionError("应命中首页缓存"); }).getSupplierCount())
                .isEqualTo(size);
        System.out.println("Cache miss -> hit: 3 data reads -> 0; SupplierVO, list, Page<MaterialVO>, home, TTL OK");
    }

    @Test
    void supplierWritesInvalidateDetailsListAndHome() throws Exception {
        int size = suppliers.listAllSupplier().size();
        String prior = generation(HOME);
        ok(request(post("/admin/supplier"), Collections.singletonMap("supplierName", tag + "new")));
        done();
        assertThat(suppliers.listAllSupplier()).hasSize(size+1);
        assertThat(generation(HOME)).isNotEqualTo(prior);
        assertThat(ok(request(get("/admin/supplier/" + id))).path("contactPerson").asText()).isEqualTo("old");
        updateSupplier("new");
        done();
        assertThat(suppliers.getById(id).getContactPerson()).isEqualTo("new");
        assertThat(suppliers.listAllSupplier()).anyMatch(row -> row.getId().equals(id) && "new".equals(row.getContactPerson()));
        ok(request(delete("/admin/supplier").param("ids", Long.toString(id))));
        done();
        assertThat(suppliers.listAllSupplier()).hasSize(size).noneMatch(row -> row.getId().equals(id));
        assertThat(request(get("/admin/supplier/" + id)).path("code").asInt()).isZero();
    }

    @Test
    void materialWritesInvalidateEveryFilterAndPage() throws Exception {
        String prior = generation(SUPPLIER);
        long before = materials.pageMaterials(1L, 1L, "").getTotal();
        assertThat(materials.pageMaterials(1L,10L,tag + "new").getTotal()).isZero();
        ok(request(post("/admin/material"), json.createObjectNode().put("materialName",tag + "new")
                .put("status",1).put("unitPrice",5)));
        done();
        assertThat(materials.pageMaterials(1L,1L,null).getTotal()).isEqualTo(before + 1);
        assertThat(materials.pageMaterials(1L,10L,tag + "new").getTotal()).isOne();
        assertThat(materials.pageMaterials(1L,10L,tag + id).getRecords().get(0).getUnitPrice())
                .isEqualByComparingTo("6.50");
        updateMaterial();
        done();
        assertThat(ok(request(get("/admin/material/page").param("keyword",tag + id)))
                .path("records").get(0).path("unitPrice").asDouble()).isEqualTo(8.0);
        ok(request(delete("/admin/material").param("ids",String.valueOf(id))));
        done();
        assertThat(materials.pageMaterials(1L,10L,tag + id).getTotal()).isZero();
        assertThat(generation(SUPPLIER)).isEqualTo(prior);
    }

    private String read(String kind) {
        if ("page".equals(kind)) {
            return materials.pageMaterials(1L,10L,tag + id).getRecords().get(0).getUnitPrice().toPlainString();
        }
        if ("all".equals(kind)) {
            return suppliers.listAllSupplier().stream().filter(row -> row.getId().equals(id))
                    .findFirst().get().getContactPerson();
        }
        return suppliers.getById(id).getContactPerson();
    }

    @ParameterizedTest
    @ValueSource(strings = {"detail","all","page"})
    void lateFillStaysOnItsOriginalVersion(String kind) throws Exception {
        boolean page = "page".equals(kind);
        Scope scope = page ? MATERIAL : SUPPLIER;
        String suffix = page ? "page:1:10:" + tag + id : ("all".equals(kind) ? "all" : "info:" + id);
        String oldKey = key(scope, suffix);
        probe.loaded = new CountDownLatch(1);
        probe.resume = new CountDownLatch(1);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<String> slow = pool.submit(() -> read(kind));
            assertThat(probe.loaded.await(5, TimeUnit.SECONDS)).isTrue();
            if (page) updateMaterial(); else updateSupplier("new");
            done();
            assertThat(key(scope, suffix)).isNotEqualTo(oldKey);
            probe.resume.countDown();
            assertThat(slow.get(6,TimeUnit.SECONDS)).isEqualTo(page ? "6.50" : "old");
            assertThat(redis.sync().exists(oldKey)).isOne();
            assertThat(read(kind)).isEqualTo(page ? "8.00" : "new");
            assertThat(redis.sync().exists(key(scope, suffix))).isOne();
            System.out.println("Cache late fill " + kind + ": old key exists, new read=" + read(kind));
        } finally {
            probe.resume.countDown();
            probe.loaded = null;
            pool.shutdownNow();
        }
    }

    @Test
    void outerRollbackKeepsBothVersionsAndPreventsDirtyReads() {
        String supplier = generation(SUPPLIER), stats = generation(HOME);
        assertThat(suppliers.getById(id).getContactPerson()).isEqualTo("old");
        new TransactionTemplate(app.getBean(DataSourceTransactionManager.class)).executeWithoutResult(tx -> {
            try { updateSupplier("not-committed"); } catch (Exception e) { throw new AssertionError(e); }
            assertThat(suppliers.getById(id).getContactPerson()).isEqualTo("not-committed");
            tx.setRollbackOnly();
        });
        assertThat(generation(SUPPLIER)).isEqualTo(supplier);
        assertThat(generation(HOME)).isEqualTo(stats);
        assertThat(suppliers.getById(id).getContactPerson()).isEqualTo("old");
        assertThat(count("supplier WHERE id=? AND contact_person='old'", id)).isOne();
    }

    @Test
    void failureAfterStagingRollsBackTasksTogetherWithBusinessRows() {
        String original = generation(SUPPLIER);
        String version = redis.sync().get(versionKey(SUPPLIER));
        TransactionTemplate tx = new TransactionTemplate(app.getBean(DataSourceTransactionManager.class));
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            try { updateSupplier("abort"); } catch (Exception ex) { throw new AssertionError(ex); }
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void beforeCommit(boolean readOnly) {
                    assertThat(count("cache_invalidation_task WHERE state='PENDING'")).isEqualTo(2);
                    assertThat(count("supplier WHERE id=? AND contact_person='abort'", id)).isOne();
                    throw new IllegalStateException("abort after staging");
                }
            });
        })).hasMessageContaining("abort after staging");
        assertThat(count("supplier WHERE id=? AND contact_person='old'", id)).isOne();
        assertThat(count("cache_invalidation_task WHERE state='DONE'")).isEqualTo(3);
        assertThat(generation(SUPPLIER)).isEqualTo(original);
        assertThat(redis.sync().get(versionKey(SUPPLIER))).isEqualTo(version);
        System.out.println("Cache rollback: 2 staged tasks and business row rolled back, original version intact");
    }

    @Test
    void standaloneHomeRefreshAlsoCreatesATransaction() throws Exception {
        String before = generation(HOME);
        home.invalidate();
        done();
        assertThat(generation(HOME)).isNotEqualTo(before);
    }

    @Test
    void deletedVersionKeyNeverRevivesHistoricalData() {
        read("detail");
        String versionKey = versionKey(SUPPLIER), old = key(SUPPLIER,"info:" + id);
        redis.sync().del(versionKey);
        int reads = probe.reads.get();
        assertThat(read("detail")).isEqualTo("old");
        assertThat(probe.reads.get()).isEqualTo(reads + 1);
        assertThat(key(SUPPLIER,"info:" + id)).isNotEqualTo(old);
        assertThat(redis.sync().exists(old)).isOne();
    }

    @Test
    void twoWorkersAndAStaleReceiptCannotRewindTheCurrentGeneration() throws Exception {
        Task stale = new Task();
        stale.setScope(SUPPLIER);
        stale.setGeneration(generation(SUPPLIER));
        updateSupplier("new");
        done();
        String current = versionKey(SUPPLIER);
        redis.sync().del(current);
        db.update("UPDATE cache_invalidation_task SET state='PENDING',next_retry_at=NOW(3) WHERE scope='SUPPLIER'");
        Task target = app.getBean(CacheInvalidationMapper.class).due().get(0);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CyclicBarrier both = new CyclicBarrier(2);
        try {
            Callable<Void> attempt = () -> { both.await(4,TimeUnit.SECONDS); jobs.process(target); return null; };
            Future<Void> a = pool.submit(attempt), b = pool.submit(attempt);
            a.get(6,TimeUnit.SECONDS);
            b.get(6,TimeUnit.SECONDS);
        } finally { pool.shutdownNow(); }
        done();
        String value = redis.sync().get(current);
        jobs.process(target);
        jobs.process(stale);
        assertThat(versionKey(SUPPLIER)).isEqualTo(current);
        assertThat(redis.sync().get(current)).isNotNull().isEqualTo(value);
        assertThat(read("detail")).isEqualTo("new");
    }

    @Test
    void redisRefusesWritesAndFailedTasksRemainBypassedUntilManualRecovery() throws Exception {
        String old = key(SUPPLIER, "info:" + id);
        redis.sync().configSet("maxmemory-policy","noeviction");
        redis.sync().configSet("maxmemory","1");
        try {
            assertThat(read("detail")).isEqualTo("old");
            assertThat(redis.sync().exists(old)).isZero();
            updateSupplier("latest");
            await(() -> count("cache_invalidation_task WHERE state='PENDING' AND attempts=1") == 2);
            assertThat(count("cache_invalidation_task WHERE last_error IS NOT NULL AND next_retry_at>NOW(3)")).isEqualTo(2);
            jobs.retryDue();
            assertThat(count("cache_invalidation_task WHERE attempts=1")).isEqualTo(2);
            // 只在专用库把时钟推进到最后一次重试，不等待数分钟。
            db.update("UPDATE cache_invalidation_task SET attempts=7,next_retry_at=NOW(3) WHERE state='PENDING'");
            jobs.retryDue();
            assertThat(count("cache_invalidation_task WHERE attempts=8 AND state='FAILED' AND next_retry_at IS NULL")).isEqualTo(2);
        } finally {
            redis.sync().configSet("maxmemory","0");
        }
        int before = probe.reads.get();
        assertThat(read("detail")).isEqualTo("latest");
        assertThat(read("detail")).isEqualTo("latest");
        assertThat(probe.reads.get()).isEqualTo(before + 2);
        db.update("UPDATE cache_invalidation_task SET state='PENDING',attempts=0,next_retry_at=NOW(3) WHERE state='FAILED'");
        jobs.retryDue();
        done();
        assertThat(read("detail")).isEqualTo("latest");
        System.out.println("Cache Redis OOM: fill bypass, backoff, FAILED at 8, manual recovery OK");
    }

    @Test
    @Order(Integer.MAX_VALUE)
    void outageAfterCommitReturnsSuccessAndRestartRecoversPendingWork() throws Exception {
        assertThat(suppliers.listAllSupplier()).noneMatch(s -> (tag+"once").equals(s.getSupplierName()));
        String old = key(SUPPLIER,"all");
        redis.sync().save();
        redisDown();
        String noRights = StpUtil.createLoginSession(base + 1);
        try {
            byte[] bytes = mvc.perform(get("/admin/supplier/listAll").header(StpUtil.getTokenName(), noRights))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
            assertThat(json.readTree(bytes).path("msg").asText()).contains("权限");
        } finally {
            StpUtil.logoutByTokenValue(noRights);
        }
        int before = probe.reads.get();
        assertThat(read("detail")).isEqualTo("old");
        assertThat(probe.reads.get()).isEqualTo(before+1);
        ok(request(post("/admin/supplier"),Collections.singletonMap("supplierName",tag+"once")));
        assertThat(count("supplier WHERE supplier_name=?", tag+"once")).isOne();
        await(() -> count("cache_invalidation_task WHERE state='PENDING' AND attempts>0") == 2);
        assertThat(count("cache_invalidation_task WHERE state='PENDING' AND last_error IS NOT NULL")).isEqualTo(2);
        redisUp();
        assertThat(redis.sync().exists(old)).isOne();
        before = probe.reads.get();
        assertThat(suppliers.listAllSupplier()).anyMatch(s -> (tag+"once").equals(s.getSupplierName()));
        assertThat(probe.reads.get()).isEqualTo(before+1);
        // 关闭整个 Spring 上下文，再让新实例的真实 @Scheduled 扫描接管。
        app.close();
        openApp(true);
        done();
        assertThat(count("supplier WHERE supplier_name=?", tag+"once")).isOne();
        assertThat(suppliers.listAllSupplier()).anyMatch(s -> (tag+"once").equals(s.getSupplierName()));
        assertThat(key(SUPPLIER,"all")).isNotEqualTo(old);
        before = probe.reads.get();
        suppliers.listAllSupplier();
        assertThat(probe.reads.get()).isEqualTo(before);
        System.out.println("Cache Redis down: DB fallback, HTTP code=1, inserted=1, pending=2; restart + scheduler -> DONE, hit");
    }
}
