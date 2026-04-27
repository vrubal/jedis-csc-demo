package com.example.csc.model;

public class CacheStatsResponse {

    private int size;
    private long hits;
    private long misses;
    private long invalidations;
    private double hitRatio;

    public CacheStatsResponse(int size, long hits, long misses, long invalidations) {
        this.size = size;
        this.hits = hits;
        this.misses = misses;
        this.invalidations = invalidations;
        long total = hits + misses;
        this.hitRatio = total == 0 ? 0.0 : (double) hits / total;
    }

    public int getSize() { return size; }
    public long getHits() { return hits; }
    public long getMisses() { return misses; }
    public long getInvalidations() { return invalidations; }
    public double getHitRatio() { return hitRatio; }
}
