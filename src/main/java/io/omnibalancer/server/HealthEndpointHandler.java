package io.omnibalancer.server;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import io.omnibalancer.metrics.StatsSnapshot;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

public final class HealthEndpointHandler implements HttpHandler {
  private final Supplier<StatsSnapshot> statsSupplier;
  private final ObjectMapper objectMapper;

  public HealthEndpointHandler(Supplier<StatsSnapshot> statsSupplier, ObjectMapper objectMapper) {
    this.statsSupplier = statsSupplier;
    this.objectMapper = objectMapper;
  }

  @Override
  public void handle(HttpExchange exchange) throws IOException {
    StatsSnapshot stats = statsSupplier.get();
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("status", "UP");
    payload.put("healthyBackendCount", stats.healthyBackendCount());
    payload.put("totalBackendCount", stats.backends().size());
    payload.put("uptimeMillis", stats.uptimeMillis());
    JsonResponseWriter.writeJson(exchange, 200, payload, objectMapper);
  }
}
