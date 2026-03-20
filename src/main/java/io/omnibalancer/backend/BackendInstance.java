package io.omnibalancer.backend;

import io.omnibalancer.config.HealthCheckConfig;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class BackendInstance {
  private final String routeName;
  private final String name;
  private final URI baseUri;
  private final HealthCheckConfig healthCheck;
  private final AtomicBoolean healthy = new AtomicBoolean(true);
  private final AtomicInteger activeConnections = new AtomicInteger();
  private final AtomicReference<String> lastFailure = new AtomicReference<>();
  private final AtomicReference<Instant> lastHealthChange = new AtomicReference<>(Instant.now());

  public BackendInstance(
      String routeName, String name, URI baseUri, HealthCheckConfig healthCheck) {
    this.routeName = routeName;
    this.name = name;
    this.baseUri = baseUri;
    this.healthCheck = healthCheck;
  }

  public String routeName() {
    return routeName;
  }

  public String name() {
    return name;
  }

  public URI baseUri() {
    return baseUri;
  }

  public HealthCheckConfig healthCheck() {
    return healthCheck;
  }

  public boolean isHealthy() {
    return healthy.get();
  }

  public boolean updateHealth(boolean nextHealthy, String failureReason) {
    boolean previous = healthy.getAndSet(nextHealthy);
    if (previous != nextHealthy) {
      lastHealthChange.set(Instant.now());
    }
    if (nextHealthy) {
      lastFailure.set(null);
    } else if (failureReason != null && !failureReason.isBlank()) {
      lastFailure.set(failureReason);
    }
    return previous != nextHealthy;
  }

  public int incrementActiveConnections() {
    return activeConnections.incrementAndGet();
  }

  public int decrementActiveConnections() {
    return activeConnections.updateAndGet(current -> current > 0 ? current - 1 : 0);
  }

  public int activeConnections() {
    return activeConnections.get();
  }

  public String lastFailure() {
    return lastFailure.get();
  }

  public Instant lastHealthChange() {
    return lastHealthChange.get();
  }

  public URI targetUriFor(URI incomingRequestUri) {
    return createUri(
        combinePaths(baseUri.getRawPath(), incomingRequestUri.getRawPath()),
        incomingRequestUri.getRawQuery());
  }

  public URI healthCheckUri() {
    return createUri(combinePaths(baseUri.getRawPath(), healthCheck.path), null);
  }

  private URI createUri(String path, String query) {
    try {
      return new URI(
          baseUri.getScheme(),
          baseUri.getUserInfo(),
          baseUri.getHost(),
          baseUri.getPort(),
          path,
          query,
          null);
    } catch (URISyntaxException exception) {
      throw new IllegalStateException("Failed to build backend URI for " + name, exception);
    }
  }

  static String combinePaths(String basePath, String requestPath) {
    String normalizedBase = basePath == null || basePath.isBlank() ? "" : basePath;
    String normalizedRequest = requestPath == null || requestPath.isBlank() ? "/" : requestPath;
    if (!normalizedBase.startsWith("/") && !normalizedBase.isBlank()) {
      normalizedBase = "/" + normalizedBase;
    }
    if (!normalizedRequest.startsWith("/")) {
      normalizedRequest = "/" + normalizedRequest;
    }
    if (normalizedBase.isBlank() || "/".equals(normalizedBase)) {
      return normalizedRequest;
    }
    if ("/".equals(normalizedRequest)) {
      return normalizedBase.endsWith("/") ? normalizedBase : normalizedBase + "/";
    }
    if (normalizedBase.endsWith("/")) {
      return normalizedBase.substring(0, normalizedBase.length() - 1) + normalizedRequest;
    }
    return normalizedBase + normalizedRequest;
  }
}
