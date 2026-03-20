package io.omnibalancer.metrics;

import java.time.Instant;
import java.util.List;

public record StatsSnapshot(
    String status,
    String defaultStrategy,
    Instant startedAt,
    long uptimeMillis,
    long totalRequests,
    long routedRequests,
    long totalErrors,
    long noHealthyBackendErrors,
    long noRouteMatchedErrors,
    int healthyBackendCount,
    List<RouteStatsSnapshot> routes,
    List<BackendStatsSnapshot> backends) {}
