package io.omnibalancer.server;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public final class JsonResponseWriter {

  private JsonResponseWriter() {}

  public static void writeJson(
      HttpExchange exchange, int statusCode, Object payload, ObjectMapper objectMapper)
      throws IOException {
    byte[] body = objectMapper.writeValueAsBytes(payload);
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(statusCode, body.length);
    try (var responseBody = exchange.getResponseBody()) {
      responseBody.write(body);
    }
  }

  public static void writeText(HttpExchange exchange, int statusCode, String body)
      throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
    exchange.sendResponseHeaders(statusCode, bytes.length);
    try (var responseBody = exchange.getResponseBody()) {
      responseBody.write(bytes);
    }
  }
}
