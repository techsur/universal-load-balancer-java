package io.omnibalancer.config;

import java.util.ArrayList;
import java.util.List;

public final class RouteConfig {
  public String name;
  public List<String> hosts = new ArrayList<>();
  public List<String> pathPrefixes = new ArrayList<>();
  public StrategyType strategy;
  public Boolean preserveHostHeader;
  public List<BackendConfig> backends = new ArrayList<>();

  public void validate(
      int index, HealthCheckConfig defaultHealthCheck, StrategyType defaultStrategy) {
    String prefix = "routes[%d]".formatted(index);
    if (name == null || name.isBlank()) {
      name = "route-%d".formatted(index + 1);
    }
    if (effectiveStrategy(defaultStrategy) == null) {
      throw new ValidationException("%s.strategy must be provided.".formatted(prefix));
    }
    if (hosts == null) {
      hosts = new ArrayList<>();
    } else {
      hosts = new ArrayList<>(hosts);
    }
    for (int hostIndex = 0; hostIndex < hosts.size(); hostIndex++) {
      String host = hosts.get(hostIndex);
      if (host == null || host.isBlank()) {
        throw new ValidationException(
            "%s.hosts[%d] must not be blank.".formatted(prefix, hostIndex));
      }
      hosts.set(hostIndex, host.trim().toLowerCase());
    }
    if (pathPrefixes == null) {
      pathPrefixes = new ArrayList<>();
    } else {
      pathPrefixes = new ArrayList<>(pathPrefixes);
    }
    for (int pathIndex = 0; pathIndex < pathPrefixes.size(); pathIndex++) {
      String pathPrefix = pathPrefixes.get(pathIndex);
      if (pathPrefix == null || pathPrefix.isBlank()) {
        throw new ValidationException(
            "%s.pathPrefixes[%d] must not be blank.".formatted(prefix, pathIndex));
      }
      if (!pathPrefix.startsWith("/")) {
        throw new ValidationException(
            "%s.pathPrefixes[%d] must start with '/'.".formatted(prefix, pathIndex));
      }
    }
    if (backends == null || backends.isEmpty()) {
      throw new ValidationException(
          "%s.backends must contain at least one backend.".formatted(prefix));
    }
    for (int backendIndex = 0; backendIndex < backends.size(); backendIndex++) {
      BackendConfig backend = backends.get(backendIndex);
      if (backend == null) {
        throw new ValidationException(
            "%s.backends[%d] must not be null.".formatted(prefix, backendIndex));
      }
      backend.validate(backendIndex, defaultHealthCheck);
    }
  }

  public StrategyType effectiveStrategy(StrategyType defaultStrategy) {
    return strategy != null ? strategy : defaultStrategy;
  }

  public boolean effectivePreserveHostHeader(boolean defaultPreserveHostHeader) {
    return preserveHostHeader != null ? preserveHostHeader : defaultPreserveHostHeader;
  }
}
