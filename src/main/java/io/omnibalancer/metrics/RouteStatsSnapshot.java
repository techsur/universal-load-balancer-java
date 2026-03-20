package io.omnibalancer.metrics;

import java.util.List;

public record RouteStatsSnapshot(
    String name,
    List<String> hosts,
    List<String> pathPrefixes,
    String strategy,
    boolean preserveHostHeader,
    long requestCount,
    int healthyBackendCount,
    int totalBackendCount) {}
