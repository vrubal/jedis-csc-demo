package com.example.csc.controller;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.csc.model.BenchmarkResult;
import com.example.csc.model.CacheStatsResponse;
import com.example.csc.model.Product;
import com.example.csc.service.ProductService;

import redis.clients.jedis.csc.CacheStats;

/**
 * Helper endpoints that seed data and demonstrate CSC performance gains.
 *
 * POST /demo/seed                        — load 10 sample products into Redis
 * GET  /demo/benchmark?id=1&times=20    — read a product N times and report
 *                                          first-hit vs. cached-hit latency
 */
@RestController
@RequestMapping("/demo")
public class DemoController {

    private static final List<Product> CATALOG = Arrays.asList(
            new Product("1",  "iPhone 15 Pro",          1199.99, "Electronics",  350),
            new Product("2",  "MacBook Air M2",          1299.00, "Electronics",  120),
            new Product("3",  "Sony WH-1000XM5",          349.99, "Electronics",  800),
            new Product("4",  "Samsung 65\" 4K TV",       799.99, "Electronics",   90),
            new Product("5",  "Nike Air Max 270",          150.00, "Footwear",    2400),
            new Product("6",  "Levi's 501 Original Jeans",  69.99, "Apparel",     5000),
            new Product("7",  "The North Face Jacket",     299.00, "Apparel",      650),
            new Product("8",  "Instant Pot Duo 7-in-1",    99.95, "Kitchen",      430),
            new Product("9",  "Dyson V15 Detect Vacuum",   749.99, "Home",         180),
            new Product("10", "Kindle Paperwhite",          139.99, "Books",       3200)
    );

    private final ProductService productService;

    public DemoController(ProductService productService) {
        this.productService = productService;
    }

    /**
     * Seeds the catalog into Redis and flushes the local CSC cache so the
     * next reads will be genuine cache misses.
     */
    @GetMapping("/seed")
    public ResponseEntity<String> seed() {
        CATALOG.forEach(productService::save);
        productService.getCache().flush();
        return ResponseEntity.ok("Seeded " + CATALOG.size() + " products. Local cache flushed — "
                + "next GET /products/{id} will be a cache MISS.");
    }

    /**
     * Reads a product {@code times} times and returns per-read latency.
     * The first read hits Redis (cache MISS); subsequent reads are served
     * from the local CSC cache (cache HIT) and should be dramatically faster.
     */
    @GetMapping("/benchmark")
    public BenchmarkResult benchmark(
            @RequestParam(defaultValue = "1") String id,
            @RequestParam(defaultValue = "20") int times) {

        CacheStats before = productService.getCacheStats();
        int sizeBefore = productService.getCacheSize();

        List<Long> timings = new ArrayList<>(times);
        for (int i = 0; i < times; i++) {
            long t0 = System.currentTimeMillis();
            productService.findById(id);
            timings.add(System.currentTimeMillis() - t0);
        }

        CacheStats after = productService.getCacheStats();
        int sizeAfter = productService.getCacheSize();

        CacheStatsResponse delta = new CacheStatsResponse(
                sizeAfter - sizeBefore,
                after.getHitCount() - before.getHitCount(),
                after.getMissCount() - before.getMissCount(),
                after.getInvalidationCount() - before.getInvalidationCount());

        return new BenchmarkResult("product:" + id, times, timings, delta);
    }
}
