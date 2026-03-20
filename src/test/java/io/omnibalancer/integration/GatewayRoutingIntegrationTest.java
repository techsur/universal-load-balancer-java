package io.omnibalancer.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.omnibalancer.OmniBalancerApplication;
import io.omnibalancer.config.AppConfig;
import io.omnibalancer.config.BackendConfig;
import io.omnibalancer.config.HealthCheckConfig;
import io.omnibalancer.config.ListenConfig;
import io.omnibalancer.config.RouteConfig;
import io.omnibalancer.config.StrategyType;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class GatewayRoutingIntegrationTest {

  @Test
  void shouldRouteByHostAndPreserveHostHeaderForGatewayNodes() throws Exception {
    DummyGateway gatewayA = DummyGateway.start("gateway-a");
    DummyGateway gatewayB = DummyGateway.start("gateway-b");
    OmniBalancerApplication application = null;

    try {
      AppConfig config = configFor(gatewayA, gatewayB);
      application = OmniBalancerApplication.create(config);
      application.start();
      OmniBalancerApplication runningApplication = application;

      assertEquals(
          "gateway-a|api.example.com", sendRaw(application.port(), "api.example.com", "/orders/1"));
      assertEquals(
          "gateway-b|api.example.com", sendRaw(application.port(), "api.example.com", "/orders/2"));
      assertEquals(
          404, sendRawResponse(application.port(), "shop.example.com", "/orders/1").statusCode());

      gatewayB.healthy.set(false);
      waitUntil(
          () -> runningApplication.backendRegistry().healthyCount() == 1, Duration.ofSeconds(5));

      assertEquals(
          "gateway-a|api.example.com", sendRaw(application.port(), "api.example.com", "/orders/3"));
      assertEquals(
          "gateway-a|api.example.com", sendRaw(application.port(), "api.example.com", "/orders/4"));
      assertEquals(3, gatewayA.proxyRequests.get());
      assertEquals(1, gatewayB.proxyRequests.get());
    } finally {
      if (application != null) {
        application.stop();
      }
      gatewayA.close();
      gatewayB.close();
    }
  }

  private static AppConfig configFor(DummyGateway gatewayA, DummyGateway gatewayB) {
    AppConfig config = new AppConfig();
    config.listen = new ListenConfig();
    config.listen.host = "127.0.0.1";
    config.listen.port = 0;
    config.strategy = StrategyType.ROUND_ROBIN;
    config.connectTimeout = Duration.ofSeconds(1);
    config.requestTimeout = Duration.ofSeconds(2);
    config.shutdownGracePeriod = Duration.ZERO;
    config.healthCheck = healthCheck();
    RouteConfig route = new RouteConfig();
    route.name = "api-gateway";
    route.hosts = List.of("api.example.com");
    route.pathPrefixes = List.of("/");
    route.preserveHostHeader = true;
    route.backends = List.of(backendConfig(gatewayA), backendConfig(gatewayB));
    config.routes = List.of(route);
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

  private static BackendConfig backendConfig(DummyGateway gateway) {
    BackendConfig config = new BackendConfig();
    config.name = gateway.name;
    config.baseUrl = "http://127.0.0.1:" + gateway.port();
    return config;
  }

  private static String sendRaw(int port, String host, String path) throws IOException {
    RawHttpResponse response = sendRawResponse(port, host, path);
    assertEquals(200, response.statusCode());
    return response.body();
  }

  private static RawHttpResponse sendRawResponse(int port, String host, String path)
      throws IOException {
    try (Socket socket = new Socket()) {
      socket.connect(new InetSocketAddress("127.0.0.1", port), 2_000);
      String request =
          "GET " + path + " HTTP/1.1\r\nHost: " + host + "\r\nConnection: close\r\n\r\n";
      socket.getOutputStream().write(request.getBytes(StandardCharsets.UTF_8));
      socket.getOutputStream().flush();
      String response = new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
      return RawHttpResponse.parse(response);
    }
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

  private record RawHttpResponse(int statusCode, String body) {
    static RawHttpResponse parse(String response) {
      String[] sections = response.split("\\r\\n\\r\\n", 2);
      String statusLine = sections[0].split("\\r\\n", 2)[0];
      String[] statusParts = statusLine.split(" ");
      int statusCode = Integer.parseInt(statusParts[1]);
      String body = sections.length > 1 ? sections[1] : "";
      return new RawHttpResponse(statusCode, body);
    }
  }

  private static final class DummyGateway implements AutoCloseable {
    private final String name;
    private final HttpServer server;
    private final AtomicBoolean healthy = new AtomicBoolean(true);
    private final AtomicInteger proxyRequests = new AtomicInteger();

    private DummyGateway(String name, HttpServer server) {
      this.name = name;
      this.server = server;
    }

    static DummyGateway start(String name) throws IOException {
      HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      DummyGateway gateway = new DummyGateway(name, server);
      server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
      server.createContext("/health", gateway::handleHealth);
      server.createContext("/", gateway::handleProxyRequest);
      server.start();
      return gateway;
    }

    int port() {
      return server.getAddress().getPort();
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
      byte[] body = (healthy.get() ? "ok" : "down").getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(healthy.get() ? 200 : 503, body.length);
      try (var responseBody = exchange.getResponseBody()) {
        responseBody.write(body);
      }
    }

    private void handleProxyRequest(HttpExchange exchange) throws IOException {
      proxyRequests.incrementAndGet();
      String responseBodyText = name + "|" + exchange.getRequestHeaders().getFirst("Host");
      byte[] body = responseBodyText.getBytes(StandardCharsets.UTF_8);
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
