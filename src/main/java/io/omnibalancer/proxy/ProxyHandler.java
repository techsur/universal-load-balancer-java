package io.omnibalancer.proxy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpsExchange;
import io.omnibalancer.backend.BackendInstance;
import io.omnibalancer.metrics.MetricsCollector;
import io.omnibalancer.routing.RouteRuntime;
import io.omnibalancer.routing.RoutingTable;
import io.omnibalancer.server.JsonResponseWriter;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ProxyHandler implements HttpHandler {
  private static final Logger logger = LoggerFactory.getLogger(ProxyHandler.class);

  private final RoutingTable routingTable;
  private final MetricsCollector metricsCollector;
  private final HttpClient httpClient;
  private final Duration requestTimeout;
  private final ObjectMapper objectMapper;

  public ProxyHandler(
      RoutingTable routingTable,
      MetricsCollector metricsCollector,
      HttpClient httpClient,
      Duration requestTimeout,
      ObjectMapper objectMapper) {
    this.routingTable = routingTable;
    this.metricsCollector = metricsCollector;
    this.httpClient = httpClient;
    this.requestTimeout = requestTimeout;
    this.objectMapper = objectMapper;
  }

  @Override
  public void handle(HttpExchange exchange) throws IOException {
    metricsCollector.recordIncomingRequest();
    String remoteIp =
        Optional.ofNullable(exchange.getRemoteAddress().getAddress())
            .map(address -> address.getHostAddress())
            .orElse(exchange.getRemoteAddress().getHostString());
    String requestPath = exchange.getRequestURI().toString();

    logger
        .atInfo()
        .addKeyValue("event", "incoming_request")
        .addKeyValue("method", exchange.getRequestMethod())
        .addKeyValue("path", requestPath)
        .addKeyValue("host", exchange.getRequestHeaders().getFirst("Host"))
        .addKeyValue("remoteIp", remoteIp)
        .log("Incoming request");

    byte[] requestBody = exchange.getRequestBody().readAllBytes();
    RouteRuntime route =
        routingTable
            .resolve(
                exchange.getRequestHeaders().getFirst("Host"), exchange.getRequestURI().getPath())
            .orElse(null);
    if (route == null) {
      metricsCollector.recordNoRouteMatched();
      logger
          .atWarn()
          .addKeyValue("event", "no_route_matched")
          .addKeyValue("path", requestPath)
          .addKeyValue("host", exchange.getRequestHeaders().getFirst("Host"))
          .log("No route matched");
      writeError(exchange, 404, "No route matched");
      return;
    }

    BackendInstance backend = route.backendRegistry().acquire(route.strategy()).orElse(null);
    if (backend == null) {
      metricsCollector.recordNoHealthyBackend();
      logger
          .atWarn()
          .addKeyValue("event", "no_healthy_backend")
          .addKeyValue("route", route.name())
          .addKeyValue("path", requestPath)
          .log("No healthy backend available");
      writeError(exchange, 503, "No healthy backend available");
      return;
    }

    metricsCollector.recordBackendSelection(route.name(), backend);
    logger
        .atInfo()
        .addKeyValue("event", "backend_selected")
        .addKeyValue("route", route.name())
        .addKeyValue("backend", backend.name())
        .addKeyValue("backendUri", backend.baseUri())
        .addKeyValue("strategy", route.strategy().name())
        .log("Backend selected");

    try {
      HttpRequest outboundRequest = buildRequest(exchange, requestBody, backend, route, remoteIp);
      HttpResponse<byte[]> response =
          httpClient.send(outboundRequest, HttpResponse.BodyHandlers.ofByteArray());
      writeBackendResponse(exchange, response);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      metricsCollector.recordProxyError(backend);
      logger
          .atError()
          .addKeyValue("event", "backend_failure")
          .addKeyValue("route", route.name())
          .addKeyValue("backend", backend.name())
          .addKeyValue("detail", "interrupted")
          .log("Proxy request interrupted");
      writeError(exchange, 502, "Proxy request interrupted");
    } catch (HttpTimeoutException | SocketTimeoutException exception) {
      route.backendRegistry().updateHealth(backend, false, "timeout");
      metricsCollector.recordProxyError(backend);
      logger
          .atWarn()
          .addKeyValue("event", "backend_failure")
          .addKeyValue("route", route.name())
          .addKeyValue("backend", backend.name())
          .addKeyValue("detail", exception.getMessage())
          .log("Backend request timed out");
      writeError(exchange, 504, "Backend request timed out");
    } catch (IOException exception) {
      if (causedByConnectFailure(exception)) {
        route.backendRegistry().updateHealth(backend, false, exception.getMessage());
      }
      metricsCollector.recordProxyError(backend);
      logger
          .atWarn()
          .addKeyValue("event", "backend_failure")
          .addKeyValue("route", route.name())
          .addKeyValue("backend", backend.name())
          .addKeyValue("detail", exception.getMessage())
          .log("Backend request failed");
      writeError(exchange, 502, "Backend request failed");
    } finally {
      route.backendRegistry().release(backend);
      exchange.close();
    }
  }

  private HttpRequest buildRequest(
      HttpExchange exchange,
      byte[] requestBody,
      BackendInstance backend,
      RouteRuntime route,
      String remoteIp) {
    Headers requestHeaders = exchange.getRequestHeaders();
    String scheme = exchange instanceof HttpsExchange ? "https" : "http";
    String forwardedHost = requestHeaders.getFirst("Host");

    HttpRequest.Builder builder =
        HttpRequest.newBuilder(backend.targetUriFor(exchange.getRequestURI()))
            .timeout(requestTimeout)
            .method(
                exchange.getRequestMethod(),
                requestBody.length == 0
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofByteArray(requestBody));

    ForwardedHeaderUtil.buildForwardHeaders(requestHeaders, remoteIp, scheme, forwardedHost)
        .forEach((name, values) -> values.forEach(value -> builder.header(name, value)));
    if (route.preserveHostHeader() && forwardedHost != null && !forwardedHost.isBlank()) {
      builder.setHeader("Host", forwardedHost);
    }
    return builder.build();
  }

  private void writeBackendResponse(HttpExchange exchange, HttpResponse<byte[]> response)
      throws IOException {
    ForwardedHeaderUtil.copyResponseHeaders(response.headers(), exchange.getResponseHeaders());
    exchange.getResponseHeaders().set("Via", "OmniBalancer");

    byte[] responseBody =
        "HEAD".equalsIgnoreCase(exchange.getRequestMethod()) ? new byte[0] : response.body();
    exchange.sendResponseHeaders(response.statusCode(), responseBody.length);
    try (var body = exchange.getResponseBody()) {
      if (responseBody.length > 0) {
        body.write(responseBody);
      }
    }
  }

  private void writeError(HttpExchange exchange, int statusCode, String message)
      throws IOException {
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("status", statusCode);
    payload.put("error", message);
    JsonResponseWriter.writeJson(exchange, statusCode, payload, objectMapper);
  }

  private boolean causedByConnectFailure(Throwable throwable) {
    Throwable current = throwable;
    while (current != null) {
      if (current instanceof ConnectException) {
        return true;
      }
      current = current.getCause();
    }
    return false;
  }
}
