package com.example.csc.config;

import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import redis.clients.jedis.Connection;
import redis.clients.jedis.DefaultJedisClientConfig;
import redis.clients.jedis.HostAndPort;
import redis.clients.jedis.JedisClientConfig;
import redis.clients.jedis.RedisClient;
import redis.clients.jedis.csc.CacheConfig;

@Configuration
public class RedisConfig {

    @Value("${redis.host:localhost}")
    private String host;

    @Value("${redis.port:6379}")
    private int port;

    @Value("${redis.user:}")
    private String user;

    @Value("${redis.password:}")
    private String password;

    @Value("${redis.tls:false}")
    private boolean tls;

    @Bean(destroyMethod = "close")
    public RedisClient redisClient() {
        CacheConfig cacheConfig = CacheConfig.builder()
                .bcast()
                .prefixes("product:")
                .noloop()
                .maxSize(10_000)
                .build();

        DefaultJedisClientConfig.Builder configBuilder = DefaultJedisClientConfig.builder()
                .resp3()
                .clientName("csc-demo-app")
                .timeoutMillis(5_000)
                .ssl(tls);

        if (user != null && !user.isEmpty()) configBuilder.user(user);
        if (password != null && !password.isEmpty()) configBuilder.password(password);

        JedisClientConfig clientConfig = configBuilder.build();

        // minIdle=1 + evictor interval: pool maintains at least one live tracked connection.
        // Without timeBetweenEvictionRunsMillis > 0, the evictor never runs and minIdle has no effect.
        GenericObjectPoolConfig<Connection> poolConfig = new GenericObjectPoolConfig<>();
        poolConfig.setMinIdle(1);
        poolConfig.setTimeBetweenEvictionRunsMillis(30_000);

        return RedisClient.builder()
                .hostAndPort(new HostAndPort(host, port))
                .clientConfig(clientConfig)
                .cacheConfig(cacheConfig)
                .poolConfig(poolConfig)
                .build();
    }
}
