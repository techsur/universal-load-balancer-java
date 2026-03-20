package io.omnibalancer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.omnibalancer.backend.BackendInstance;
import io.omnibalancer.backend.BackendRegistry;
import io.omnibalancer.balancing.LoadBalancingStrategies;
import io.omnibalancer.balancing.LoadBalancingStrategy;
import io.omnibalancer.config.AppConfig;
import io.omnibalancer.config.RouteConfig;
import io.omnibalancer.health.HealthChecker;
import io.omnibalancer.health.HttpHealthCheckProbe;
import io.omnibalancer.metrics.MetricsCollector;
import io.omnibalancer.routing.RouteRuntime;
import io.omnibalancer.routing.RoutingTable;
import io.omnibalancer.server.ReverseProxyServer;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class OmniBalancerApplication implements AutoCloseable {
  private static final Logger logger = LoggerFactory.getLogger(OmniBalancerApplication.class);

  private final AppConfig config;
  private final MetricsCollector metricsCollector;
  private final BackendRegistry backendRegistry;
  private final RoutingTable routingTable;
  private final HealthChecker healthChecker;
  private final ReverseProxyServer reverseProxyServer;
  private final CountDownLatch shutdownLatch = new CountDownLatch(1);
  private final AtomicBoolean stopped = new AtomicBoolean();

  private OmniBalancerApplication(
      AppConfig config,
      MetricsCollector metricsCollector,
      BackendRegistry backendRegistry,
      RoutingTable routingTable,
      HealthChecker healthChecker,
      ReverseProxyServer reverseProxyServer) {
    this.config = config;
    this.metricsCollector = metricsCollector;
    this.backendRegistry = backendRegistry;
    this.routingTable = routingTable;
    this.healthChecker = healthChecker;
    this.reverseProxyServer = reverseProxyServer;
  }

  public static OmniBalancerApplication create(AppConfig config) throws Exception {
    configureRestrictedHeaders(config);
    MetricsCollector metricsCollector = new MetricsCollector();

    HttpClient httpClient =
        HttpClient.newBuilder()
            .connectTimeout(config.connectTimeout)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    ObjectMapper objectMapper =
        new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    List<RouteRuntime> routeRuntimes =
        buildRouteRuntimes(
            config.effectiveRoutes(),
            config.healthCheck,
            config.preserveHostHeader,
            config.strategy);
    RoutingTable routingTable = new RoutingTable(routeRuntimes);
    BackendRegistry backendRegistry = new BackendRegistry(routingTable.allBackends());

    HealthChecker healthChecker =
        new HealthChecker(backendRegistry, new HttpHealthCheckProbe(httpClient));
    ReverseProxyServer reverseProxyServer =
        new ReverseProxyServer(
            config.listen,
            new io.omnibalancer.proxy.ProxyHandler(
                routingTable, metricsCollector, httpClient, config.requestTimeout, objectMapper),
            () ->
                metricsCollector.snapshot(
                    routingTable.routes(), backendRegistry.allBackends(), config.strategy.name()),
            objectMapper);

    return new OmniBalancerApplication(
        config, metricsCollector, backendRegistry, routingTable, healthChecker, reverseProxyServer);
  }

  public void start() {
    healthChecker.runInitialChecks();
    reverseProxyServer.start();
    healthChecker.start();

    logger
        .atInfo()
        .addKeyValue("event", "server_started")
        .addKeyValue("host", config.listen.host)
        .addKeyValue("port", port())
        .addKeyValue("strategy", config.strategy.name())
        .addKeyValue("routes", routingTable.routes().size())
        .addKeyValue("healthyBackends", backendRegistry.healthyCount())
        .log("OmniBalancer started");
  }

  public int port() {
    return reverseProxyServer.port();
  }

  public MetricsCollector metricsCollector() {
    return metricsCollector;
  }

  public BackendRegistry backendRegistry() {
    return backendRegistry;
  }

  public void awaitTermination() throws InterruptedException {
    shutdownLatch.await();
  }

  public void stop() {
    if (!stopped.compareAndSet(false, true)) {
      return;
    }
    try {
      healthChecker.close();
    } finally {
      reverseProxyServer.stop(
          config.shutdownGracePeriod == null ? Duration.ZERO : config.shutdownGracePeriod);
      shutdownLatch.countDown();
      logger.atInfo().addKeyValue("event", "server_stopped").log("OmniBalancer stopped");
    }
  }

  @Override
  public void close() {
    stop();
  }

  private static List<RouteRuntime> buildRouteRuntimes(
      List<RouteConfig> routeConfigs,
      io.omnibalancer.config.HealthCheckConfig defaultHealthCheck,
      boolean defaultPreserveHostHeader,
      io.omnibalancer.config.StrategyType defaultStrategy) {
    return java.util.stream.IntStream.range(0, routeConfigs.size())
        .mapToObj(
            index -> {
              RouteConfig routeConfig = routeConfigs.get(index);
              List<BackendInstance> routeBackends =
                  routeConfig.backends.stream()
                      .map(
                          backend ->
                              new BackendInstance(
                                  routeConfig.name,
                                  backend.name,
                                  backend.baseUri(),
                                  backend.effectiveHealthCheck(defaultHealthCheck)))
                      .toList();
              LoadBalancingStrategy strategy =
                  LoadBalancingStrategies.from(routeConfig.effectiveStrategy(defaultStrategy));
              return new RouteRuntime(
                  routeConfig.name,
                  routeConfig.hosts,
                  routeConfig.pathPrefixes,
                  new BackendRegistry(routeBackends),
                  strategy,
                  routeConfig.effectivePreserveHostHeader(defaultPreserveHostHeader),
                  index);
            })
        .toList();
  }

  private static void configureRestrictedHeaders(AppConfig config) {
    if (!config.requiresPreserveHostHeader()) {
      return;
    }
    String existing = System.getProperty("jdk.httpclient.allowRestrictedHeaders");
    if (existing == null || existing.isBlank()) {
      System.setProperty("jdk.httpclient.allowRestrictedHeaders", "host");
      return;
    }
    boolean hostAlreadyEnabled =
        java.util.Arrays.stream(existing.split(","))
            .map(String::trim)
            .anyMatch("host"::equalsIgnoreCase);
    if (!hostAlreadyEnabled) {
      System.setProperty("jdk.httpclient.allowRestrictedHeaders", existing + ",host");
    }
  }
}
