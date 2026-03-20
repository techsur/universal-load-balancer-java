package io.omnibalancer.server;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import io.omnibalancer.metrics.StatsSnapshot;
import java.io.IOException;
import java.util.function.Supplier;

public final class StatsEndpointHandler implements HttpHandler {
  private final Supplier<StatsSnapshot> statsSupplier;
  private final ObjectMapper objectMapper;

  public StatsEndpointHandler(Supplier<StatsSnapshot> statsSupplier, ObjectMapper objectMapper) {
    this.statsSupplier = statsSupplier;
    this.objectMapper = objectMapper;
  }

  @Override
  public void handle(HttpExchange exchange) throws IOException {
    JsonResponseWriter.writeJson(exchange, 200, statsSupplier.get(), objectMapper);
  }
}
