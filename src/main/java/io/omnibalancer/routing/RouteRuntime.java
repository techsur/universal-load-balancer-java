package io.omnibalancer.routing;

import io.omnibalancer.backend.BackendInstance;
import io.omnibalancer.backend.BackendRegistry;
import io.omnibalancer.balancing.LoadBalancingStrategy;
import java.util.List;
import java.util.Locale;

public final class RouteRuntime {
  private final String name;
  private final List<String> hosts;
  private final List<String> pathPrefixes;
  private final BackendRegistry backendRegistry;
  private final LoadBalancingStrategy strategy;
  private final boolean preserveHostHeader;
  private final int order;

  public RouteRuntime(
      String name,
      List<String> hosts,
      List<String> pathPrefixes,
      BackendRegistry backendRegistry,
      LoadBalancingStrategy strategy,
      boolean preserveHostHeader,
      int order) {
    this.name = name;
    this.hosts = List.copyOf(hosts);
    this.pathPrefixes = List.copyOf(pathPrefixes);
    this.backendRegistry = backendRegistry;
    this.strategy = strategy;
    this.preserveHostHeader = preserveHostHeader;
    this.order = order;
  }

  public String name() {
    return name;
  }

  public List<String> hosts() {
    return hosts;
  }

  public List<String> pathPrefixes() {
    return pathPrefixes;
  }

  public BackendRegistry backendRegistry() {
    return backendRegistry;
  }

  public LoadBalancingStrategy strategy() {
    return strategy;
  }

  public boolean preserveHostHeader() {
    return preserveHostHeader;
  }

  public int order() {
    return order;
  }

  public List<BackendInstance> backends() {
    return backendRegistry.allBackends();
  }

  public int matchScore(String hostHeader, String requestPath) {
    int hostScore = hostScore(normalizeHost(hostHeader));
    if (hostScore < 0) {
      return -1;
    }
    int pathScore = pathScore(normalizePath(requestPath));
    if (pathScore < 0) {
      return -1;
    }
    return hostScore * 10_000 + pathScore;
  }

  static String normalizeHost(String hostHeader) {
    if (hostHeader == null || hostHeader.isBlank()) {
      return "";
    }
    String trimmed = hostHeader.trim().toLowerCase(Locale.ROOT);
    if (trimmed.startsWith("[")) {
      int end = trimmed.indexOf(']');
      if (end > 0) {
        return trimmed.substring(1, end);
      }
    }
    int colonIndex = trimmed.indexOf(':');
    return colonIndex >= 0 ? trimmed.substring(0, colonIndex) : trimmed;
  }

  static String normalizePath(String requestPath) {
    if (requestPath == null || requestPath.isBlank()) {
      return "/";
    }
    return requestPath;
  }

  private int hostScore(String host) {
    if (hosts.isEmpty()) {
      return 1_000;
    }

    int bestScore = -1;
    for (String configuredHost : hosts) {
      if ("*".equals(configuredHost)) {
        bestScore = Math.max(bestScore, 1_100);
        continue;
      }
      if (configuredHost.startsWith("*.")) {
        String suffix = configuredHost.substring(1);
        if (host.endsWith(suffix) && host.length() > suffix.length()) {
          bestScore = Math.max(bestScore, 2_000 + configuredHost.length());
        }
        continue;
      }
      if (configuredHost.equals(host)) {
        bestScore = Math.max(bestScore, 3_000 + configuredHost.length());
      }
    }
    return bestScore;
  }

  private int pathScore(String requestPath) {
    if (pathPrefixes.isEmpty()) {
      return 1;
    }

    int bestScore = -1;
    for (String configuredPrefix : pathPrefixes) {
      if (pathMatches(configuredPrefix, requestPath)) {
        bestScore = Math.max(bestScore, configuredPrefix.length());
      }
    }
    return bestScore;
  }

  private static boolean pathMatches(String configuredPrefix, String requestPath) {
    if ("/".equals(configuredPrefix)) {
      return true;
    }
    return requestPath.equals(configuredPrefix) || requestPath.startsWith(configuredPrefix + "/");
  }
}
