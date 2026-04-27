package com.example.csc.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.csc.model.CacheStatsResponse;
import com.example.csc.service.ProductService;

import redis.clients.jedis.csc.CacheStats;

@RestController
@RequestMapping("/cache")
public class CacheController {

    private final ProductService productService;

    public CacheController(ProductService productService) {
        this.productService = productService;
    }

    /** Current CSC cache statistics. */
    @GetMapping("/stats")
    public CacheStatsResponse getStats() {
        CacheStats s = productService.getCacheStats();
        return new CacheStatsResponse(
                productService.getCacheSize(),
                s.getHitCount(),
                s.getMissCount(),
                s.getInvalidationCount());
    }

    /** Evict everything from the local cache (does not touch Redis data). */
    @DeleteMapping("/flush")
    public ResponseEntity<String> flush() {
        productService.getCache().flush();
        return ResponseEntity.ok("Local cache flushed");
    }
}
