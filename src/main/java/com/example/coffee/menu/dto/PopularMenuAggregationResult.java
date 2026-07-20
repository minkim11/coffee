package com.example.coffee.menu.dto;

public record PopularMenuAggregationResult(Status status) {

    public enum Status {
        AGGREGATED,
        DUPLICATE,
        EXPIRED
    }

    public static PopularMenuAggregationResult aggregated() {
        return new PopularMenuAggregationResult(Status.AGGREGATED);
    }

    public static PopularMenuAggregationResult duplicate() {
        return new PopularMenuAggregationResult(Status.DUPLICATE);
    }

    public static PopularMenuAggregationResult expired() {
        return new PopularMenuAggregationResult(Status.EXPIRED);
    }
}
