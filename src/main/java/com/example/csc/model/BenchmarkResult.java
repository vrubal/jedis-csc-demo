package com.example.csc.model;

import java.util.List;

public class BenchmarkResult {

    private String productId;
    private int reads;
    private long totalMs;
    private double avgMs;
    private long firstReadMs;
    private double cachedAvgMs;
    private List<Long> readTimesMs;
    private CacheStatsResponse cacheDelta;

    public BenchmarkResult(String productId, int reads, List<Long> readTimesMs,
            CacheStatsResponse cacheDelta) {
        this.productId = productId;
        this.reads = reads;
        this.readTimesMs = readTimesMs;
        this.totalMs = readTimesMs.stream().mapToLong(Long::longValue).sum();
        this.avgMs = reads == 0 ? 0 : (double) totalMs / reads;
        this.firstReadMs = reads > 0 ? readTimesMs.get(0) : 0;
        this.cachedAvgMs = reads > 1
                ? readTimesMs.subList(1, reads).stream().mapToLong(Long::longValue).average().orElse(0)
                : 0;
        this.cacheDelta = cacheDelta;
    }

    public String getProductId() { return productId; }
    public int getReads() { return reads; }
    public long getTotalMs() { return totalMs; }
    public double getAvgMs() { return avgMs; }
    public long getFirstReadMs() { return firstReadMs; }
    public double getCachedAvgMs() { return cachedAvgMs; }
    public List<Long> getReadTimesMs() { return readTimesMs; }
    public CacheStatsResponse getCacheDelta() { return cacheDelta; }
}
