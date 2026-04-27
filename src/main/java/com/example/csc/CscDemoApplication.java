package com.example.csc;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

import redis.clients.jedis.RedisClient;
import redis.clients.jedis.commands.ProtocolCommand;

@SpringBootApplication
public class CscDemoApplication {

    private static final Logger log = LoggerFactory.getLogger(CscDemoApplication.class);

    private final RedisClient redisClient;

    public CscDemoApplication(RedisClient redisClient) {
        this.redisClient = redisClient;
    }

    public static void main(String[] args) {
        SpringApplication.run(CscDemoApplication.class, args);
    }

    /**
     * Force-creates the first pool connection on startup so that CLIENT TRACKING ON
     * is sent immediately. Without this, the pool is lazy and tracking_clients stays
     * at 0 in Redis INFO until the first HTTP request arrives.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        try {
            String pong = redisClient.ping();
            log.info("Redis connected ({}) — CLIENT TRACKING ON BCAST PREFIX product: NOLOOP is active", pong);
            log.info("Verify: redis-cli CLIENT LIST  →  look for tracking=on or flags containing 't'");
        } catch (Exception e) {
            log.error("Failed to connect or enable CSC tracking: {}", e.getMessage(), e);
            log.error("Likely cause: BCAST tracking not supported on this Redis server/tier, " +
                      "or server string check failed. See RedisConfig for a compatibilityMode workaround.");
        }
    }
}
