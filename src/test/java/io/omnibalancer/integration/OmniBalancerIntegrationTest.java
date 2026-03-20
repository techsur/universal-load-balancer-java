package io.omnibalancer.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.omnibalancer.OmniBalancerApplication;
import io.omnibalancer.config.AppConfig;
import io.omnibalancer.config.BackendConfig;
import io.omnibalancer.config.HealthCheckConfig;
import io.omnibalancer.config.ListenConfig;
import io.omnibalancer.config.StrategyType;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class OmniBalancerIntegrationTest {

  @Test
  void shouldDistributeTrafficAndSkipUnhealthyBackends() throws Exception {
    DummyBackend backendA = DummyBackend.start("backend-a");
    DummyBackend backendB = DummyBackend.start("backend-b");
    OmniBalancerApplication application = null;

    try {
      AppConfig config = configFor(backendA, backendB);
      application = OmniBalancerApplication.create(config);
      application.start();
      OmniBalancerApplication runningApplication = application;

      HttpClient client = HttpClient.newHttpClient();
      List<String> initialResponses = new ArrayList<>();
      for (int index = 0; index < 6; index++) {
        initialResponses.add(send(client, application.port(), "/demo"));
      }

      assertEquals(3, backendA.proxyRequests.get());
      assertEquals(3, backendB.proxyRequests.get());
      assertEquals(
          List.of("backend-a", "backend-b", "backend-a", "backend-b", "backend-a", "backend-b"),
          initialResponses);

      backendB.healthy.set(false);
      waitUntil(
          () -> runningApplication.backendRegistry().healthyCount() == 1, Duration.ofSeconds(5));

      int backendARequestsBefore = backendA.proxyRequests.get();
      int backendBRequestsBefore = backendB.proxyRequests.get();

      List<String> failoverResponses = new ArrayList<>();
      for (int index = 0; index < 4; index++) {
        failoverResponses.add(send(client, application.port(), "/demo"));
      }

      assertEquals(backendARequestsBefore + 4, backendA.proxyRequests.get());
      assertEquals(backendBRequestsBefore, backendB.proxyRequests.get());
      assertTrue(failoverResponses.stream().allMatch("backend-a"::equals));
    } finally {
      if (application != null) {
        application.stop();
      }
      backendA.close();
      backendB.close();
    }
  }

  private static AppConfig configFor(DummyBackend backendA, DummyBackend backendB) {
    AppConfig config = new AppConfig();
    config.listen = new ListenConfig();
    config.listen.host = "127.0.0.1";
    config.listen.port = 0;
    config.strategy = StrategyType.ROUND_ROBIN;
    config.connectTimeout = Duration.ofSeconds(1);
    config.requestTimeout = Duration.ofSeconds(2);
    config.shutdownGracePeriod = Duration.ZERO;
    config.healthCheck = healthCheck();
    config.backends = List.of(backendConfig(backendA), backendConfig(backendB));
    config.validate();
    return config;
  }

  private static HealthCheckConfig healthCheck() {
    HealthCheckConfig config = new HealthCheckConfig();
    config.path = "/health";
    config.interval = Duration.ofMillis(200);
    config.timeout = Duration.ofMillis(200);
    return config;
  }

  private static BackendConfig backendConfig(DummyBackend backend) {
    BackendConfig config = new BackendConfig();
    config.name = backend.name;
    config.baseUrl = "http://127.0.0.1:" + backend.port();
    return config;
  }

  private static String send(HttpClient client, int port, String path) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("X-Test-Request", "true")
            .GET()
            .build();
    HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(200, response.statusCode());
    return response.body();
  }

  private static void waitUntil(ThrowingBooleanSupplier condition, Duration timeout)
      throws Exception {
    long deadline = System.nanoTime() + timeout.toNanos();
    while (System.nanoTime() < deadline) {
      if (condition.getAsBoolean()) {
        return;
      }
      Thread.sleep(50);
    }
    throw new AssertionError("Condition was not met within " + timeout);
  }

  @FunctionalInterface
  private interface ThrowingBooleanSupplier {
    boolean getAsBoolean() throws Exception;
  }

  private static final class DummyBackend implements AutoCloseable {
    private final String name;
    private final HttpServer server;
    private final AtomicBoolean healthy = new AtomicBoolean(true);
    private final AtomicInteger proxyRequests = new AtomicInteger();

    private DummyBackend(String name, HttpServer server) {
      this.name = name;
      this.server = server;
    }

    static DummyBackend start(String name) throws IOException {
      HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      DummyBackend backend = new DummyBackend(name, server);
      server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
      server.createContext("/health", backend::handleHealth);
      server.createContext("/", backend::handleProxyRequest);
      server.start();
      return backend;
    }

    int port() {
      return server.getAddress().getPort();
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
      byte[] body = (healthy.get() ? "ok" : "down").getBytes();
      exchange.sendResponseHeaders(healthy.get() ? 200 : 503, body.length);
      try (var responseBody = exchange.getResponseBody()) {
        responseBody.write(body);
      }
    }

    private void handleProxyRequest(HttpExchange exchange) throws IOException {
      proxyRequests.incrementAndGet();
      byte[] body = name.getBytes();
      exchange
          .getResponseHeaders()
          .add(
              "X-Observed-Forwarded-For", exchange.getRequestHeaders().getFirst("X-Forwarded-For"));
      exchange.sendResponseHeaders(200, body.length);
      try (var responseBody = exchange.getResponseBody()) {
        responseBody.write(body);
      }
    }

    @Override
    public void close() {
      server.stop(0);
    }
  }
}
