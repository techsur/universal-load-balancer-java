package io.omnibalancer.health;

import io.omnibalancer.backend.BackendInstance;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

public final class HttpHealthCheckProbe implements HealthCheckProbe {
  private final HttpClient httpClient;

  public HttpHealthCheckProbe(HttpClient httpClient) {
    this.httpClient = httpClient;
  }

  @Override
  public HealthCheckResult probe(BackendInstance backend) throws Exception {
    Duration timeout = backend.healthCheck().timeout;
    HttpRequest request =
        HttpRequest.newBuilder(backend.healthCheckUri()).timeout(timeout).GET().build();

    HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
    boolean healthy = backend.healthCheck().expectedStatusCodes.contains(response.statusCode());
    String detail =
        healthy
            ? "status=%d".formatted(response.statusCode())
            : "unexpected_status=%d".formatted(response.statusCode());
    return new HealthCheckResult(healthy, response.statusCode(), detail);
  }
}
