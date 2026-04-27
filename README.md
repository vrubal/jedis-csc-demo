# Jedis Client-Side Caching - BCAST Demo

A standalone Maven project that demonstrates the new **BCAST + PREFIX + NOLOOP**
tracking-mode support added to Jedis client-side caching (CSC).

## Prerequisites

| | |
|---|---|
| **Java** | 11+ |
| **Maven** | 3.6+ |
| **Redis** | 7.4+ (CSC requires `CLIENT TRACKING` and RESP3) |
| **Jedis snapshot** | `redis.clients:jedis:8.0.0-SNAPSHOT` (built locally from `C:\Users\vijay\jedis`) |

The local Jedis snapshot must already be installed in your local Maven cache.
That is done with:

```bash
cd C:/Users/vijay/jedis
mvn install -DskipTests
```

## Start a Redis 7.4+ server

The simplest option:

```bash
docker run --rm -d --name redis74 -p 6379:6379 redis:7.4
```

## Build & run

```bash
cd C:/Users/vijay/jedis-csc-demo

# Compile
mvn -q compile

# Run via maven (no fat jar needed)
mvn -q exec:java

# Or build a self-contained jar and run it
mvn -q package
java -jar target/jedis-csc-demo-1.0.0-SNAPSHOT.jar
```

## Connection settings

The demo resolves Redis connection parameters in this order (first match wins):

1. **Full URL** — `-Dredis.url=...` system property or `REDIS_URL` env var.
   Use `redis://` for plaintext or `rediss://` for TLS.
   Userinfo is parsed: `redis://user:password@host:port`.
2. **Individual properties** — system properties (env vars in parentheses):
   - `-Dredis.host`     (`REDIS_HOST`)     — default `localhost`
   - `-Dredis.port`     (`REDIS_PORT`)     — default `6379`
   - `-Dredis.user`     (`REDIS_USER`)     — optional
   - `-Dredis.password` (`REDIS_PASSWORD`) — optional
   - `-Dredis.tls`      (`REDIS_TLS`)      — `true` enables TLS, default `false`
3. **Defaults** — `localhost:6379`, no auth, no TLS.

### Examples

```bash
# Local Redis (defaults)
mvn -q exec:java

# Different host/port
mvn -q exec:java -Dredis.host=10.0.0.5 -Dredis.port=6380

# Redis Cloud with ACL credentials over plaintext
mvn -q exec:java \
  -Dredis.host=redis-14439.c275.us-east-1-4.ec2.cloud.redislabs.com \
  -Dredis.port=14439 \
  -Dredis.user=default \
  -Dredis.password=YOUR_PASSWORD

# Same thing as one URL
mvn -q exec:java -Dredis.url=redis://default:YOUR_PASSWORD@redis-14439.c275.us-east-1-4.ec2.cloud.redislabs.com:14439

# TLS-enabled Redis (rediss:// or -Dredis.tls=true)
mvn -q exec:java -Dredis.url=rediss://default:YOUR_PASSWORD@your-host:6380

# Via environment variables (POSIX shell)
export REDIS_URL=redis://default:YOUR_PASSWORD@your-host:6379
mvn -q exec:java
```

The connection always negotiates **RESP3** because client-side caching requires it.

## What it does

The demo runs three sequential scenarios and prints the live state of the local
cache (size, hits, misses, server-driven invalidations) after each step.

### Demo 1 - BCAST invalidation for prefixed key

Connects with `CLIENT TRACKING ON BCAST PREFIX user:`. Reads `user:1` twice
(MISS then HIT), then a side `Jedis` connection writes a new value to `user:1`.
Within milliseconds the server pushes an `invalidate` message and the local
cache entry is dropped. Re-reading reloads the fresh value.

### Demo 2 - PREFIX filter ignores non-prefixed keys

Same configuration. This time the side connection writes to `other:1`, which
does NOT match the `user:` prefix. The server does not push any invalidation,
so the local cache continues to serve the (now stale) value. This is the whole
point of `PREFIX` &mdash; it scopes which keys the server broadcasts about.

### Demo 3 - NOLOOP suppresses self-invalidation

Two phases:

* **Without `noloop()`** &mdash; the same connection both reads and writes
  `user:42`. The server invalidates the just-cached entry because the write
  came from a tracked client.
* **With `noloop()`** &mdash; identical scenario, but the server suppresses the
  invalidation back to the connection that caused it, so the entry stays.

## Expected output (excerpt)

```
=========================================================
  DEMO 1 - BCAST invalidation for prefixed key
=========================================================
read user:1 = alice
  [after first read (MISS expected)]  size=1  hits=0  misses=1  invalidations=0
read user:1 = alice
  [after second read (HIT expected)]  size=1  hits=1  misses=1  invalidations=0

[side channel] SET user:1 = bob
  [after external SET (size should be 0)]  size=0  hits=1  misses=1  invalidations=1
read user:1 = bob
  [after re-read (size=1, fresh value)]  size=1  hits=1  misses=2  invalidations=1
```

## Project layout

```
jedis-csc-demo/
├── pom.xml
├── README.md
└── src/main/java/com/example/csc/
    └── ClientSideCacheBcastDemo.java
```

## Builder API recap

```java
CacheConfig cfg = CacheConfig.builder()
    .bcast()                            // CLIENT TRACKING ON BCAST
    .prefixes("user:", "order:")        // PREFIX user: PREFIX order:
    .noloop()                           // NOLOOP
    .maxSize(10_000)
    .build();

RedisClient client = RedisClient.builder()
    .hostAndPort(new HostAndPort("localhost", 6379))
    .cacheConfig(cfg)
    .build();
```
