package com.example.csc.service;

import java.util.Optional;

import org.springframework.stereotype.Service;

import com.example.csc.model.Product;
import com.fasterxml.jackson.databind.ObjectMapper;

import redis.clients.jedis.RedisClient;
import redis.clients.jedis.csc.Cache;
import redis.clients.jedis.csc.CacheStats;

@Service
public class ProductService {

    private static final String KEY_PREFIX = "product:";

    private final RedisClient redis;
    private final ObjectMapper mapper;

    public ProductService(RedisClient redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    public Optional<Product> findById(String id) {
        String json = redis.get(KEY_PREFIX + id);
        if (json == null) return Optional.empty();
        try {
            return Optional.of(mapper.readValue(json, Product.class));
        } catch (Exception e) {
            throw new RuntimeException("Failed to deserialize product " + id, e);
        }
    }

    public Product save(Product product) {
        try {
            String json = mapper.writeValueAsString(product);
            redis.set(KEY_PREFIX + product.getId(), json);
            return product;
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize product " + product.getId(), e);
        }
    }

    public boolean delete(String id) {
        return redis.del(KEY_PREFIX + id) > 0;
    }

    public Cache getCache() {
        return redis.getCache();
    }

    public CacheStats getCacheStats() {
        return redis.getCache().getStats();
    }

    public int getCacheSize() {
        return redis.getCache().getSize();
    }

    public long getHitCount() {
        return redis.getCache().getStats().getHitCount();
    }
}
