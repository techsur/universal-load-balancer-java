package io.omnibalancer.routing;

import io.omnibalancer.backend.BackendInstance;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

public final class RoutingTable {
  private final List<RouteRuntime> routes;
  private final List<BackendInstance> allBackends;

  public RoutingTable(List<RouteRuntime> routes) {
    this.routes = List.copyOf(routes);
    LinkedHashMap<String, BackendInstance> deduplicatedBackends = new LinkedHashMap<>();
    for (RouteRuntime route : routes) {
      for (BackendInstance backend : route.backends()) {
        deduplicatedBackends.putIfAbsent(backend.name(), backend);
      }
    }
    this.allBackends = List.copyOf(deduplicatedBackends.values());
  }

  public List<RouteRuntime> routes() {
    return routes;
  }

  public List<BackendInstance> allBackends() {
    return allBackends;
  }

  public Optional<RouteRuntime> resolve(String hostHeader, String requestPath) {
    return routes.stream()
        .map(route -> new RouteCandidate(route, route.matchScore(hostHeader, requestPath)))
        .filter(candidate -> candidate.score() >= 0)
        .sorted(
            Comparator.comparingInt(RouteCandidate::score)
                .reversed()
                .thenComparingInt(candidate -> candidate.route().order()))
        .map(RouteCandidate::route)
        .findFirst();
  }

  private record RouteCandidate(RouteRuntime route, int score) {}
}
