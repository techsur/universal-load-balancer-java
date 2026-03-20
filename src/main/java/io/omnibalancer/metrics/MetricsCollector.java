package io.omnibalancer.metrics;

import io.omnibalancer.backend.BackendInstance;
import io.omnibalancer.routing.RouteRuntime;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.LongAdder;

public final class MetricsCollector {
  private final Instant startedAt = Instant.now();
  private final LongAdder totalRequests = new LongAdder();
  private final LongAdder routedRequests = new LongAdder();
  private final LongAdder totalErrors = new LongAdder();
  private final LongAdder noHealthyBackendErrors = new LongAdder();
  private final LongAdder noRouteMatchedErrors = new LongAdder();
  private final ConcurrentMap<String, LongAdder> requestCountsByRoute = new ConcurrentHashMap<>();
  private final ConcurrentMap<String, LongAdder> requestCountsByBackend = new ConcurrentHashMap<>();
  private final ConcurrentMap<String, LongAdder> errorCountsByBackend = new ConcurrentHashMap<>();

  public void recordIncomingRequest() {
    totalRequests.increment();
  }

  public void recordBackendSelection(String routeName, BackendInstance backend) {
    routedRequests.increment();
    requestCountsByRoute.computeIfAbsent(routeName, ignored -> new LongAdder()).increment();
    requestCountsByBackend.computeIfAbsent(backend.name(), ignored -> new LongAdder()).increment();
  }

  public void recordNoHealthyBackend() {
    totalErrors.increment();
    noHealthyBackendErrors.increment();
  }

  public void recordNoRouteMatched() {
    totalErrors.increment();
    noRouteMatchedErrors.increment();
  }

  public void recordProxyError(BackendInstance backend) {
    totalErrors.increment();
    if (backend != null) {
      errorCountsByBackend.computeIfAbsent(backend.name(), ignored -> new LongAdder()).increment();
    }
  }

  public StatsSnapshot snapshot(
      List<RouteRuntime> routes, List<BackendInstance> backends, String defaultStrategyName) {
    List<RouteStatsSnapshot> routeSnapshots =
        routes.stream()
            .map(
                route ->
                    new RouteStatsSnapshot(
                        route.name(),
                        route.hosts(),
                        route.pathPrefixes(),
                        route.strategy().name(),
                        route.preserveHostHeader(),
                        requestCountsByRoute.getOrDefault(route.name(), new LongAdder()).sum(),
                        (int) route.backends().stream().filter(BackendInstance::isHealthy).count(),
                        route.backends().size()))
            .toList();

    List<BackendStatsSnapshot> backendSnapshots =
        backends.stream()
            .map(
                backend ->
                    new BackendStatsSnapshot(
                        backend.routeName(),
                        backend.name(),
                        backend.baseUri().toString(),
                        backend.isHealthy(),
                        backend.activeConnections(),
                        requestCountsByBackend.getOrDefault(backend.name(), new LongAdder()).sum(),
                        errorCountsByBackend.getOrDefault(backend.name(), new LongAdder()).sum(),
                        backend.lastFailure(),
                        backend.lastHealthChange()))
            .toList();

    int healthyBackendCount =
        (int) backendSnapshots.stream().filter(BackendStatsSnapshot::healthy).count();
    return new StatsSnapshot(
        healthyBackendCount > 0 ? "UP" : "DEGRADED",
        defaultStrategyName,
        startedAt,
        Duration.between(startedAt, Instant.now()).toMillis(),
        totalRequests.sum(),
        routedRequests.sum(),
        totalErrors.sum(),
        noHealthyBackendErrors.sum(),
        noRouteMatchedErrors.sum(),
        healthyBackendCount,
        routeSnapshots,
        backendSnapshots);
  }
}
