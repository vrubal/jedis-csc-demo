package com.example.csc;

import java.net.URI;
import java.time.Duration;

import redis.clients.jedis.DefaultJedisClientConfig;
import redis.clients.jedis.HostAndPort;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisClientConfig;
import redis.clients.jedis.RedisClient;
import redis.clients.jedis.csc.Cache;
import redis.clients.jedis.csc.CacheConfig;
import redis.clients.jedis.csc.CacheStats;

/**
 * Live demonstration of Jedis client-side caching with the new BCAST tracking-mode support.
 *
 * <p>Three demos run sequentially against a local Redis 7.4+ instance on
 * {@code localhost:6379} (override via {@code -Dredis.host=...} / {@code -Dredis.port=...}):
 *
 * <ol>
 *   <li><b>BCAST invalidation</b> &mdash; an external mutation on a prefixed key triggers
 *       a server invalidation push that clears the local cache entry.</li>
 *   <li><b>PREFIX isolation</b> &mdash; a mutation on a key NOT matching the configured
 *       prefix does not invalidate the cache (cached value stays, possibly stale).</li>
 *   <li><b>NOLOOP</b> &mdash; without it, a self-write invalidates your own cache entry;
 *       with it, the server suppresses the self-invalidation.</li>
 * </ol>
 *
 * redis-cli -u redis://default:vlO22t8aAjNnrZgP87RTYtgGuoBXBZ14@redis-14439.c275.us-east-1-4.ec2.cloud.redislabs.com:14439
 *
 */
public class ClientSideCacheBcastDemo {

  /**
   * Connection settings, resolved in this order:
   * <ol>
   *   <li>{@code -Dredis.url=redis://user:password@host:port} (or {@code rediss://...} for TLS)
   *       &mdash; equivalent {@code REDIS_URL} env var also accepted.</li>
   *   <li>Individual properties: {@code -Dredis.host}, {@code -Dredis.port},
   *       {@code -Dredis.user}, {@code -Dredis.password}, {@code -Dredis.tls=true}
   *       (env vars: {@code REDIS_HOST}, {@code REDIS_PORT}, {@code REDIS_USER},
   *       {@code REDIS_PASSWORD}, {@code REDIS_TLS}).</li>
   *   <li>Defaults: {@code localhost:6379}, no credentials, no TLS.</li>
   * </ol>
   */
  static final class ConnectionSettings {
    final String host;
    final int port;
    final String user;
    final String password;
    final boolean tls;

    private ConnectionSettings(String host, int port, String user, String password, boolean tls) {
      this.host = host;
      this.port = port;
      this.user = user;
      this.password = password;
      this.tls = tls;
    }

    static ConnectionSettings fromEnvironment() {
      String url = pick("redis.url", "REDIS_URL", null);
      if (url != null && !url.isEmpty()) {
        return fromUri(URI.create(url));
      }
      String host = pick("redis.host", "REDIS_HOST", "redis-14439.c275.us-east-1-4.ec2.cloud.redislabs.com");
      int port = Integer.parseInt(pick("redis.port", "REDIS_PORT", "14439"));
      String user = pick("redis.user", "REDIS_USER", "default");
      String password = pick("redis.password", "REDIS_PASSWORD", "vlO22t8aAjNnrZgP87RTYtgGuoBXBZ14");
      boolean tls = Boolean.parseBoolean(pick("redis.tls", "REDIS_TLS", "false"));
      return new ConnectionSettings(host, port, user, password, tls);
    }

    private static ConnectionSettings fromUri(URI uri) {
      String scheme = uri.getScheme() == null ? "redis" : uri.getScheme().toLowerCase();
      boolean tls = "rediss".equals(scheme);
      String host = uri.getHost() != null ? uri.getHost() : "localhost";
      int port = uri.getPort() > 0 ? uri.getPort() : 6379;
      String user = null;
      String password = null;
      String userInfo = uri.getUserInfo();
      if (userInfo != null && !userInfo.isEmpty()) {
        int colon = userInfo.indexOf(':');
        if (colon >= 0) {
          user = colon == 0 ? null : userInfo.substring(0, colon);
          password = userInfo.substring(colon + 1);
        } else {
          // userInfo contains only the password (legacy form, no user)
          password = userInfo;
        }
      }
      return new ConnectionSettings(host, port, user, password, tls);
    }

    HostAndPort hostAndPort() {
      return new HostAndPort(host, port);
    }

    JedisClientConfig clientConfig() {
      DefaultJedisClientConfig.Builder b = DefaultJedisClientConfig.builder()
          .resp3()                       // CSC requires RESP3
          .timeoutMillis(5_000)
          .ssl(tls);
      if (user != null && !user.isEmpty()) b.user(user);
      if (password != null && !password.isEmpty()) b.password(password);
      return b.build();
    }

    private static String pick(String sysProp, String envVar, String defaultValue) {
      String v = System.getProperty(sysProp);
      if (v != null && !v.isEmpty()) return v;
      v = System.getenv(envVar);
      if (v != null && !v.isEmpty()) return v;
      return defaultValue;
    }
  }

  private static final ConnectionSettings SETTINGS = ConnectionSettings.fromEnvironment();

  public static void main(String[] args) throws Exception {
    System.out.println("Connecting to Redis at " + SETTINGS.host + ":" + SETTINGS.port
        + (SETTINGS.user != null ? "  (user=" + SETTINGS.user + ")" : "")
        + (SETTINGS.tls ? "  [TLS]" : ""));

    try (Jedis sideChannel = new Jedis(SETTINGS.hostAndPort(), SETTINGS.clientConfig())) {
      sideChannel.flushAll();

      runBcastInvalidationDemo(sideChannel);
      runPrefixIsolationDemo(sideChannel);
      runNoLoopDemo();
    }

    System.out.println("\nAll demos complete.");
  }

  // -------------------------------------------------------------------------
  //  Demo 1: BCAST + PREFIX user:  →  external write to user:* invalidates
  // -------------------------------------------------------------------------
  private static void runBcastInvalidationDemo(Jedis sideChannel) throws InterruptedException {
    section("DEMO 1 - BCAST invalidation for prefixed key");

    CacheConfig cfg = CacheConfig.builder()
        .bcast()
        .prefixes("user:")
        .maxSize(1_000)
        .build();

    try (RedisClient client = RedisClient.builder()
        .hostAndPort(SETTINGS.hostAndPort())
        .clientConfig(SETTINGS.clientConfig())
        .cacheConfig(cfg)
        .build()) {

      Cache cache = client.getCache();
      sideChannel.set("user:1", "alice");

      System.out.println("read user:1 = " + client.get("user:1"));
      printCache("after first read (MISS expected)", cache);

      System.out.println("read user:1 = " + client.get("user:1"));
      printCache("after second read (HIT expected)", cache);

      System.out.println("\n[side channel] SET user:1 = bob");
      sideChannel.set("user:1", "bob");

      waitUntil(() -> cache.getSize() == 0, Duration.ofSeconds(2));
      printCache("after external SET (size should be 0)", cache);

      System.out.println("read user:1 = " + client.get("user:1"));
      printCache("after re-read (size=1, fresh value)", cache);
    }
  }

  // -------------------------------------------------------------------------
  //  Demo 2: write to a non-prefixed key  →  no invalidation
  // -------------------------------------------------------------------------
  private static void runPrefixIsolationDemo(Jedis sideChannel) throws InterruptedException {
    section("DEMO 2 - PREFIX filter ignores non-prefixed keys");

    CacheConfig cfg = CacheConfig.builder()
        .bcast()
        .prefixes("user:")
        .build();

    try (RedisClient client = RedisClient.builder()
        .hostAndPort(SETTINGS.hostAndPort())
        .clientConfig(SETTINGS.clientConfig())
        .cacheConfig(cfg)
        .build()) {

      Cache cache = client.getCache();
      sideChannel.set("other:1", "x");

      System.out.println("read other:1 = " + client.get("other:1"));
      printCache("after first read", cache);

      System.out.println("\n[side channel] SET other:1 = y   (NOT matching user:)");
      sideChannel.set("other:1", "y");

      Thread.sleep(500);
      client.ping();

      printCache("after non-prefixed SET (size still 1)", cache);
      System.out.println("read other:1 = " + client.get("other:1") + "   (stale - by design)");
    }
  }

  // -------------------------------------------------------------------------
  //  Demo 3: NOLOOP suppresses self-invalidation
  // -------------------------------------------------------------------------
  private static void runNoLoopDemo() throws InterruptedException {
    section("DEMO 3 - NOLOOP suppresses self-invalidation");

    CacheConfig withoutNoLoop = CacheConfig.builder()
        .bcast()
        .prefixes("user:")
        .build();

    try (RedisClient client = RedisClient.builder()
        .hostAndPort(SETTINGS.hostAndPort())
        .clientConfig(SETTINGS.clientConfig())
        .cacheConfig(withoutNoLoop)
        .build()) {

      Cache cache = client.getCache();
      client.set("user:42", "v0");
      client.get("user:42");
      printCache("[no NOLOOP] after read (size=1)", cache);

      client.set("user:42", "v1");
      waitUntil(() -> cache.getSize() == 0, Duration.ofSeconds(2));
      printCache("[no NOLOOP] after self-write (invalidated, size=0)", cache);
    }

    CacheConfig withNoLoop = CacheConfig.builder()
        .bcast()
        .prefixes("user:")
        .noloop()
        .build();

    try (RedisClient client = RedisClient.builder()
        .hostAndPort(SETTINGS.hostAndPort())
        .clientConfig(SETTINGS.clientConfig())
        .cacheConfig(withNoLoop)
        .build()) {

      Cache cache = client.getCache();
      client.set("user:42", "v0");
      client.get("user:42");
      printCache("[NOLOOP] after read (size=1)", cache);

      client.set("user:42", "v1");
      Thread.sleep(500);
      client.ping();
      printCache("[NOLOOP] after self-write (NOT invalidated, size=1)", cache);
    }
  }

  // -------------------------------------------------------------------------
  //  Helpers
  // -------------------------------------------------------------------------
  private static void section(String title) {
    System.out.println();
    System.out.println("=========================================================");
    System.out.println("  " + title);
    System.out.println("=========================================================");
  }

  private static void printCache(String label, Cache cache) {
    CacheStats s = cache.getStats();
    System.out.printf("  [%s]  size=%d  hits=%d  misses=%d  invalidations=%d%n",
        label, cache.getSize(), s.getHitCount(), s.getMissCount(), s.getInvalidationCount());
  }

  private static void waitUntil(BooleanSupplier condition, Duration timeout)
      throws InterruptedException {
    long deadlineNanos = System.nanoTime() + timeout.toNanos();
    while (System.nanoTime() < deadlineNanos) {
      if (condition.getAsBoolean()) return;
      Thread.sleep(20);
    }
  }

  @FunctionalInterface
  private interface BooleanSupplier {
    boolean getAsBoolean();
  }
}
