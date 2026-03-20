package io.omnibalancer.metrics;

import java.time.Instant;

public record BackendStatsSnapshot(
    String routeName,
    String name,
    String baseUrl,
    boolean healthy,
    int activeConnections,
    long requestCount,
    long errorCount,
    String lastFailure,
    Instant lastHealthChange) {}
