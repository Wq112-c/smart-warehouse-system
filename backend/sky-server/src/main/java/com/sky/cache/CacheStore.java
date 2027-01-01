package com.sky.cache;

import com.sky.mapper.CacheInvalidationMapper.Scope;
import io.lettuce.core.ClientOptions;
import io.lettuce.core.SocketOptions;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** 业务缓存使用独立的短超时连接，不替换认证、权限和 AI 使用的连接工厂。 */
@Component
public class CacheStore implements DisposableBean {
    private final LettuceConnectionFactory connection;
    private final StringRedisTemplate redis;

    public CacheStore(RedisProperties props,
                      @Value("${warehouse.cache.connect-ms:400}") int connectMs,
                      @Value("${warehouse.cache.read-ms:600}") int readMs) {
        RedisStandaloneConfiguration target = new RedisStandaloneConfiguration(props.getHost(), props.getPort());
        target.setDatabase(props.getDatabase());
        target.setUsername(props.getUsername());
        if (props.getPassword() != null) target.setPassword(props.getPassword());
        ClientOptions options = ClientOptions.builder()
                .socketOptions(SocketOptions.builder().connectTimeout(Duration.ofMillis(connectMs)).build())
                .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS).build();
        LettuceClientConfiguration.LettuceClientConfigurationBuilder client = LettuceClientConfiguration.builder()
                .commandTimeout(Duration.ofMillis(readMs)).clientOptions(options);
        if (props.isSsl()) client.useSsl();
        connection = new LettuceConnectionFactory(target, client.build());
        connection.afterPropertiesSet();
        redis = new StringRedisTemplate(connection);
    }

    static String prefix(Scope scope, String generation) {
        return "warehouse:v2:" + scope + ":" + generation + ":";
    }

    // 批次隔离乱序任务。版本键丢失时始终生成新随机值，并发初始化只有一个值生效。
    public String version(Scope scope, String generation) {
        String key = prefix(scope, generation) + "version";
        String current = redis.opsForValue().get(key);
        if (current != null) return current;
        String fresh = UUID.randomUUID().toString();
        if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, fresh, 24, TimeUnit.HOURS))) {
            return fresh;
        }
        current = redis.opsForValue().get(key);
        if (current == null) throw new IllegalStateException("缓存版本未就绪");
        return current;
    }

    public String get(String key) {
        return redis.opsForValue().get(key);
    }

    public void put(String key, String json, long seconds) {
        redis.opsForValue().set(key, json, seconds, TimeUnit.SECONDS);
    }

    @Override
    public void destroy() {
        connection.destroy();
    }
}
