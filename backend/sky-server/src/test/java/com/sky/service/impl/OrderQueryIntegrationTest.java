package com.sky.service.impl;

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
import com.fasterxml.jackson.databind.SerializationFeature;
import com.sky.cache.CatalogCache;
import com.sky.cache.HomeStatisticsCache;
import com.sky.config.*;
import com.sky.controller.admin.AdminController;
import com.sky.controller.user.UserController;
import com.sky.mapper.UserOrdersMapper;
import com.sky.service.StockService;
import com.sky.service.purchaseService;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.plugin.*;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.servlet.context.AnnotationConfigServletWebServerApplicationContext;
import org.springframework.context.annotation.*;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.StreamUtils;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import javax.sql.DataSource;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** 只连接一次性 p201_order_test 库。本地随机端口 HTTP，单客户端串行采样，避免混入其他请求的 SQL。 */
@EnabledIfEnvironmentVariable(named = "P201_MYSQL_PORT", matches = "[0-9]{4,5}")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OrderQueryIntegrationTest {
    private static final long BASE = 9007199254741000L;
    private static final String LIST = "/admin/admin/list?page=1&pageSize=";
    private static final String DETAIL = "/user/user/order/";
    private final SaTokenContext priorContext = SaManager.getSaTokenContext();
    private final StpInterface priorPermissions = SaManager.getStpInterface();
    private final Map<Integer, String> tokens = new HashMap<>();
    private final ObjectMapper json = new ObjectMapper();
    private AnnotationConfigServletWebServerApplicationContext app;
    private SqlProbe probe;
    private String server;

    @Configuration
    @EnableWebMvc
    @MapperScan(basePackageClasses = UserOrdersMapper.class)
    @Import({MybatisPlusConfig.class, JacksonConfig.class, SaTokenWebConfig.class, StpInterfaceImpl.class,
            GlobalExceptionHandler.class, UserController.class, AdminController.class, UserOrdersServiceImpl.class,
            UserOrderDetailServiceImpl.class, MaterialServiceImpl.class})
    static class Config implements WebMvcConfigurer {
        @Bean
        TomcatServletWebServerFactory webServer() throws Exception {
            TomcatServletWebServerFactory factory = new TomcatServletWebServerFactory(0);
            factory.setAddress(InetAddress.getByName("127.0.0.1"));
            return factory;
        }

        @Bean DispatcherServlet dispatcherServlet() { return new DispatcherServlet(); }

        @Override
        public void extendMessageConverters(List<HttpMessageConverter<?>> converters) {
            Jackson2ObjectMapperBuilder builder = new Jackson2ObjectMapperBuilder();
            new JacksonConfig().jacksonCustomizer().customize(builder);
            ObjectMapper mapper = builder.featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build();
            converters.stream().filter(MappingJackson2HttpMessageConverter.class::isInstance)
                    .forEach(c -> ((MappingJackson2HttpMessageConverter) c).setObjectMapper(mapper));
        }

        @Bean(destroyMethod = "close")
        DruidDataSource dataSource() {
            int port = Integer.parseInt(System.getenv("P201_MYSQL_PORT"));
            if (port < 1024 || port > 65535 || port == 3306) throw new IllegalArgumentException("请使用隔离测试端口");
            DruidDataSource ds = new DruidDataSource();
            ds.setUrl("jdbc:mysql://127.0.0.1:" + port + "/p201_order_test?serverTimezone=Asia/Shanghai"
                    + "&characterEncoding=utf-8&useSSL=false&allowPublicKeyRetrieval=true");
            ds.setUsername("order_probe");
            ds.setPassword(System.getenv("P201_MYSQL_PASSWORD"));
            ds.setMaxWait(5000);
            return ds;
        }

        @Bean SqlProbe sqlProbe() { return new SqlProbe(); }

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource ds, MybatisPlusInterceptor paging, SqlProbe probe)
                throws Exception {
            MybatisSqlSessionFactoryBean f = new MybatisSqlSessionFactoryBean();
            f.setDataSource(ds);
            f.setConfiguration(new MybatisConfiguration());
            f.setPlugins(paging, probe);
            return f.getObject();
        }

        // 仅替换读订单路径不会调用的写入及其他模块。权限、分页、订单、明细和物料都查真实库。
        @Bean purchaseService purchases() { return mock(purchaseService.class); }
        @Bean StockService stock() { return mock(StockService.class); }
        @Bean HomeStatisticsCache home() { return mock(HomeStatisticsCache.class); }
        @Bean CatalogCache catalog() { return mock(CatalogCache.class); }
    }

    @Intercepts(@Signature(type = StatementHandler.class, method = "query",
            args = {Statement.class, ResultHandler.class}))
    public static class SqlProbe implements Interceptor {
        final Queue<String> sql = new ConcurrentLinkedQueue<>();

        @Override
        public Object intercept(Invocation invocation) throws Throwable {
            sql.add(((StatementHandler) invocation.getTarget()).getBoundSql().getSql());
            return invocation.proceed();
        }
    }

    @BeforeAll
    void start() {
        SaManager.setSaTokenContext(new SaTokenContextForSpring());
        app = new AnnotationConfigServletWebServerApplicationContext(Config.class);
        server = "http://127.0.0.1:" + app.getWebServer().getPort();
        probe = app.getBean(SqlProbe.class);
        SaManager.setStpInterface(app.getBean(StpInterfaceImpl.class));
        JdbcTemplate db = new JdbcTemplate(app.getBean(DataSource.class));
        assertThat(db.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("p201_order_test");
        if (db.queryForObject("SELECT COUNT(*) FROM user_orders", Integer.class) == 0) seed(db);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM user_orders", Integer.class)).isEqualTo(90);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM user_order_detail", Integer.class)).isEqualTo(270);
        for (int user = 2001; user <= 2005; user++) tokens.put(user, StpUtil.createLoginSession(user));
    }

    private void seed(JdbcTemplate db) {
        db.update("INSERT INTO sys_role(id,role_name) VALUES(1,'普通'),(2,'管理员')");
        db.update("INSERT INTO permission(id,perm_key) VALUES(1,'userorder:query'),(2,'order:listAll')");
        db.update("INSERT INTO role_perm(role_id,perm_id) VALUES (1,1),(2,1),(2,2)");
        db.update("INSERT INTO user_role(user_id,role_id) VALUES (2001,1),(2002,1),(2003,2),(2004,1)");
        db.update("INSERT INTO material(id,material_name,unit_price) VALUES (1,'纸箱',8),(2,'胶带',2),(3,'标签',1)");
        // 固定下单时间、明细和合成收货信息。第二轮复用同一批记录，不清库。
        for (int i = 1; i <= 90; i++) {
            int user = i % 3 == 0 ? 2002 : 2001;
            db.update("INSERT INTO user_orders(id,order_number,user_id,total_amount,status,consignee,phone,"
                            + "address,remark,create_time,update_time,create_user,update_user,supplier_id)"
                            + " VALUES (?,?,?,13,?,'测试收货人','00000000000','演示仓库一号库位','合成订单',"
                            + "TIMESTAMPADD(SECOND,?,'2025-01-01'),'2025-01-02',?,?,1)",
                    BASE + i, "TEST-" + i, user, i % 6, i, user, user);
            db.update("INSERT INTO user_order_detail(order_id,material_id,num,price,subtotal,create_time,update_time)"
                            + " VALUES (?,1,1,8,8,'2025-01-01','2025-01-01'),(?,2,2,2,4,'2025-01-01','2025-01-01'),"
                            + "(?,3,1,1,1,'2025-01-01','2025-01-01')", BASE + i, BASE + i, BASE + i);
        }
    }

    @AfterAll
    void stop() {
        try {
            tokens.values().forEach(StpUtil::logoutByTokenValue);
        } finally {
            if (app != null) app.close();
            SaManager.setStpInterface(priorPermissions);
            SaManager.setSaTokenContext(priorContext);
        }
    }

    private static class Sample {
        JsonNode body;
        int bytes, permissions, counts, headers, details, materials, total;
        long nanos;
        String pageSql;
    }

    private Sample get(int user, String path) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(server + path).openConnection();
        con.setReadTimeout(10000);
        con.setConnectTimeout(3000);
        if (user != 0) con.setRequestProperty(StpUtil.getTokenName(), tokens.get(user));
        con.setRequestProperty("Accept-Encoding", "identity");
        Sample s = new Sample();
        probe.sql.clear();
        // 从发出请求到收完响应体。JSON 校验、SQL 分类与输出在计时区间外。
        long start = System.nanoTime();
        byte[] bytes;
        try (InputStream in = con.getInputStream()) {
            bytes = StreamUtils.copyToByteArray(in);
        }
        s.nanos = System.nanoTime() - start;
        assertThat(con.getResponseCode()).isEqualTo(200);
        s.bytes = bytes.length;
        s.body = json.readTree(bytes);
        for (String raw : probe.sql) {
            String sql = raw.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
            s.total++;
            if (sql.contains(" from permission ")) s.permissions++;
            else if (sql.contains(" from user_order_detail ")) s.details++;
            else if (sql.contains(" from material ")) s.materials++;
            else if (sql.contains(" from user_orders")) {
                if (sql.contains("count(")) s.counts++;
                else { s.headers++; s.pageSql = sql; }
            } else throw new AssertionError("未归类的查询 " + sql);
        }
        return s;
    }

    private JsonNode success(Sample s) {
        assertThat(s.body.path("code").asInt(-1)).as(s.body.path("msg").asText()).isOne();
        return s.body.path("data");
    }

    @Test
    void measureLists() throws Exception {
        String phase = System.getenv("P201_SAMPLE_PHASE");
        boolean baseline = "before".equals(phase);
        int warmup = phase == null ? 0 : 15;
        int runs = phase == null ? 1 : 60;
        // 轮换角色与页大小。每次都断言，任何一轮 SQL 数漂移都失败。
        int[] sizes = {1, 10, 50};
        for (int round = 1 - warmup; round <= runs; round++) {
            for (int user : new int[]{2003, 2001}) {
                for (int i = 0; i < sizes.length; i++) {
                    int size = sizes[Math.floorMod(i + round, sizes.length)];
                    Sample s = get(user, LIST + size);
                    JsonNode page = success(s);
                    assertThat(page.path("records").size()).isEqualTo(size);
                    assertThat(page.path("total").asInt()).isEqualTo(user == 2003 ? 90 : 60);
                    assertThat(page.path("records").get(0).path("orderNumber").asText())
                            .isEqualTo(user == 2003 ? "TEST-90" : "TEST-89");
                    assertThat(s.permissions).isEqualTo(2);
                    assertThat(s.counts).isOne();
                    assertThat(s.headers).isOne();
                    assertThat(s.details).isEqualTo(baseline ? size : 0);
                    assertThat(s.total).isEqualTo(4 + s.details);
                    assertThat(s.pageSql).contains("limit");
                    if (round > 0 && phase != null) {
                        System.out.printf(Locale.ROOT, "P201,%s,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d%n",
                                phase, user == 2003 ? "admin" : "user", size, round, s.permissions, s.counts,
                                s.headers, s.details, s.total, s.bytes, s.nanos);
                    }
                }
            }
        }
    }

    @Test
    void summaryContainsOnlyVisibleFieldsAndPaginationIsStable() throws Exception {
        Sample result = get(2003, "/admin/admin/list?page=2&pageSize=10");
        JsonNode page = success(result);
        assertThat(page.path("total").asInt()).isEqualTo(90);
        assertThat(page.path("current").asInt()).isEqualTo(2);
        assertThat(page.path("pages").asInt()).isEqualTo(9);
        assertThat(page.path("size").asInt()).isEqualTo(10);
        assertThat(result.pageSql).contains("order by create_time desc, id desc")
                .doesNotContain("*", "consignee", "phone", "address", "remark", "join", "user_id");
        int index = 80;
        for (JsonNode order : page.path("records")) {
            List<String> fields = new ArrayList<>();
            order.fieldNames().forEachRemaining(fields::add);
            assertThat(fields).containsExactlyInAnyOrder("id", "orderNumber", "status", "totalAmount", "createTime");
            assertThat(order.get("id").isTextual()).isTrue();
            assertThat(order.get("id").asText()).isEqualTo(String.valueOf(BASE + index));
            assertThat(order.get("orderNumber").asText()).isEqualTo("TEST-" + index);
            assertThat(order.get("status").asInt()).isEqualTo(index % 6);
            assertThat(order.get("totalAmount").decimalValue()).isEqualByComparingTo("13.00");
            assertThat(order.get("createTime").asText()).startsWith("2025-01-01T");
            index--;
        }
        assertThat(index).isEqualTo(70);
        assertThat(result.details).isZero();
    }

    @Test
    void buyersSeeOnlyTheirOwnOrdersEvenWithForgedParameters() throws Exception {
        Sample a = get(2001, LIST + "50&userId=2002&listAll=true");
        JsonNode first = success(a);
        assertThat(a.pageSql).contains("where user_id = ?");
        assertThat(first.path("total").asInt()).isEqualTo(60);
        assertThat(first.path("records").size()).isEqualTo(50);
        JsonNode second = success(get(2001, "/admin/admin/list?page=2&pageSize=50"));
        assertThat(second.path("records").size()).isEqualTo(10);
        Set<Long> ids = new HashSet<>();
        for (JsonNode page : Arrays.asList(first, second)) {
            for (JsonNode row : page.path("records")) {
                long n = row.get("id").asLong() - BASE;
                assertThat(n % 3).isNotZero();
                assertThat(ids.add(n)).isTrue();
            }
        }
        JsonNode other = success(get(2002, LIST + "50"));
        assertThat(other.path("total").asInt()).isEqualTo(30);
        for (JsonNode row : other.path("records")) {
            long n = row.get("id").asLong() - BASE;
            assertThat(n % 3).isZero();
            assertThat(ids.add(n)).isTrue();
        }
        assertThat(ids).hasSize(90);
    }

    @Test
    void emptyPageAndOutOfRangePageDoNotLoadRowsOrDetails() throws Exception {
        for (Sample s : Arrays.asList(get(2004, LIST + "10"), get(2003, "/admin/admin/list?page=10&pageSize=10"))) {
            assertThat(success(s).path("records").size()).isZero();
            assertThat(s.counts).isOne();
            assertThat(s.headers + s.details + s.materials).isZero();
        }
        assertThat(success(get(2004, LIST + "10")).path("total").asInt()).isZero();
    }

    @Test
    void invalidPageSizesCannotDisablePagination() throws Exception {
        for (String query : Arrays.asList("pageSize=-1", "pageSize=0", "page=0", "page=9223372036854775807")) {
            Sample s = get(2001, "/admin/admin/list?" + query);
            assertThat(s.body.path("code").asInt(-1)).isZero();
            assertThat(s.counts + s.headers + s.details).isZero();
        }
    }

    @Test
    void detailLoadsOnceForOwnerAndAdminAndKeepsSaleFields() throws Exception {
        for (int user : new int[]{2001, 2003}) {
            Sample s = get(user, DETAIL + (BASE + 89));
            JsonNode order = success(s);
            assertThat(order.path("userId").asLong()).isEqualTo(2001L);
            assertThat(order.path("consignee").asText()).isEqualTo("测试收货人");
            assertThat(order.path("phone").asText()).isEqualTo("00000000000");
            assertThat(order.path("address").asText()).isEqualTo("演示仓库一号库位");
            assertThat(order.path("remark").asText()).isEqualTo("合成订单");
            assertThat(order.path("itemList").size()).isEqualTo(3);
            JsonNode item = order.path("itemList").get(1);
            assertThat(item.get("materialId").asLong()).isEqualTo(2L);
            assertThat(item.get("materialName").asText()).isEqualTo("胶带");
            assertThat(item.get("num").asInt()).isEqualTo(2);
            assertThat(item.get("price").decimalValue()).isEqualByComparingTo("2.00");
            assertThat(item.get("subtotal").decimalValue()).isEqualByComparingTo("4.00");
            assertThat(s.headers).isOne();
            assertThat(s.details).isOne();
            assertThat(s.materials).isZero();
        }
    }

    @Test
    void missingAndOtherBuyersOrdersAreIndistinguishable() throws Exception {
        Sample wrong = get(2002, DETAIL + (BASE + 89) + "?userId=2001");
        Sample missing = get(2002, DETAIL + (BASE + 1000));
        assertThat(wrong.body).isEqualTo(missing.body);
        assertThat(wrong.body.path("code").asInt(-1)).isZero();
        assertThat(wrong.body.path("msg").asText()).isEqualTo("订单不存在");
        assertThat(wrong.details + missing.details).isZero();
    }

    @Test
    void missingPermissionAndAnonymousCallsAreRejectedBeforeBusinessSql() throws Exception {
        for (int user : new int[]{0, 2005}) {
            for (String path : Arrays.asList(LIST + "10", DETAIL + (BASE + 89))) {
                Sample s = get(user, path);
                assertThat(s.body.path("code").asInt(-1)).isZero();
                assertThat(s.body.path("msg").asText()).contains(user == 0 ? "登录" : "权限");
                assertThat(s.counts + s.headers + s.details + s.materials).isZero();
            }
        }
    }
}
