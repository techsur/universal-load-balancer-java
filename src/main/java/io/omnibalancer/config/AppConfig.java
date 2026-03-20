package io.omnibalancer.config;

import io.omnibalancer.bootstrap.CliOptions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class AppConfig {
  public ListenConfig listen = new ListenConfig();
  public String logLevel = "INFO";
  public StrategyType strategy = StrategyType.ROUND_ROBIN;
  public boolean preserveHostHeader = false;

  @com.fasterxml.jackson.databind.annotation.JsonDeserialize(
      using = FlexibleDurationDeserializer.class)
  public Duration connectTimeout = Duration.ofSeconds(3);

  @com.fasterxml.jackson.databind.annotation.JsonDeserialize(
      using = FlexibleDurationDeserializer.class)
  public Duration requestTimeout = Duration.ofSeconds(30);

  @com.fasterxml.jackson.databind.annotation.JsonDeserialize(
      using = FlexibleDurationDeserializer.class)
  public Duration shutdownGracePeriod = Duration.ofSeconds(10);

  public HealthCheckConfig healthCheck = new HealthCheckConfig();
  public List<BackendConfig> backends = new ArrayList<>();
  public List<RouteConfig> routes = new ArrayList<>();

  public AppConfig applyOverrides(CliOptions options) {
    if (options == null) {
      return this;
    }
    if (options.hasListenOverride()) {
      listen.host = options.listenHost();
      listen.port = options.listenPort();
    }
    if (options.logLevel() != null && !options.logLevel().isBlank()) {
      logLevel = options.logLevel().trim().toUpperCase(Locale.ROOT);
    }
    if (options.strategy() != null) {
      strategy = options.strategy();
    }
    return this;
  }

  public void validate() {
    if (listen == null) {
      listen = new ListenConfig();
    }
    listen.validate();

    if (strategy == null) {
      throw new ValidationException("strategy must be provided.");
    }
    if (!Set.of("TRACE", "DEBUG", "INFO", "WARN", "ERROR")
        .contains(logLevel.toUpperCase(Locale.ROOT))) {
      throw new ValidationException("logLevel must be one of TRACE, DEBUG, INFO, WARN, ERROR.");
    }
    if (connectTimeout == null || connectTimeout.isZero() || connectTimeout.isNegative()) {
      throw new ValidationException("connectTimeout must be greater than zero.");
    }
    if (requestTimeout == null || requestTimeout.isZero() || requestTimeout.isNegative()) {
      throw new ValidationException("requestTimeout must be greater than zero.");
    }
    if (shutdownGracePeriod == null || shutdownGracePeriod.isNegative()) {
      throw new ValidationException("shutdownGracePeriod must be zero or greater.");
    }
    if (healthCheck == null) {
      healthCheck = new HealthCheckConfig();
    }
    healthCheck.validate("healthCheck");
    if (backends == null) {
      backends = new ArrayList<>();
    }
    if (routes == null) {
      routes = new ArrayList<>();
    }
    if (backends.isEmpty() && routes.isEmpty()) {
      throw new ValidationException("At least one backend or route must be configured.");
    }

    Set<String> routeNames = new HashSet<>();
    Set<String> backendNames = new HashSet<>();
    for (int index = 0; index < backends.size(); index++) {
      BackendConfig backend = backends.get(index);
      if (backend == null) {
        throw new ValidationException("backends[%d] must not be null.".formatted(index));
      }
      backend.validate(index, healthCheck);
      if (!backendNames.add(backend.name)) {
        throw new ValidationException("Duplicate backend name '%s'.".formatted(backend.name));
      }
    }

    if (!backends.isEmpty()
        && routes.stream().anyMatch(route -> DEFAULT_ROUTE_NAME.equals(route.name))) {
      throw new ValidationException(
          "Route name '%s' is reserved when top-level backends are configured."
              .formatted(DEFAULT_ROUTE_NAME));
    }

    for (int index = 0; index < routes.size(); index++) {
      RouteConfig route = routes.get(index);
      if (route == null) {
        throw new ValidationException("routes[%d] must not be null.".formatted(index));
      }
      route.validate(index, healthCheck, strategy);
      if (!routeNames.add(route.name)) {
        throw new ValidationException("Duplicate route name '%s'.".formatted(route.name));
      }
      for (BackendConfig backend : route.backends) {
        if (!backendNames.add(backend.name)) {
          throw new ValidationException("Duplicate backend name '%s'.".formatted(backend.name));
        }
      }
    }
  }

  public List<RouteConfig> effectiveRoutes() {
    List<RouteConfig> effectiveRoutes = new ArrayList<>(routes);
    if (!backends.isEmpty()) {
      RouteConfig defaultRoute = new RouteConfig();
      defaultRoute.name = DEFAULT_ROUTE_NAME;
      defaultRoute.strategy = strategy;
      defaultRoute.preserveHostHeader = preserveHostHeader;
      defaultRoute.backends = List.copyOf(backends);
      effectiveRoutes.add(defaultRoute);
    }
    return effectiveRoutes;
  }

  public boolean requiresPreserveHostHeader() {
    if (preserveHostHeader) {
      return true;
    }
    return effectiveRoutes().stream()
        .anyMatch(route -> route.effectivePreserveHostHeader(preserveHostHeader));
  }

  public static final String DEFAULT_ROUTE_NAME = "default";
}
