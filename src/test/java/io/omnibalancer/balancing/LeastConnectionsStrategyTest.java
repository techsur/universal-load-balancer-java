package io.omnibalancer.balancing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.omnibalancer.backend.BackendInstance;
import io.omnibalancer.config.HealthCheckConfig;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;

class LeastConnectionsStrategyTest {

  @Test
  void shouldPreferBackendWithFewestConnectionsAndRoundRobinTies() {
    LeastConnectionsStrategy strategy = new LeastConnectionsStrategy();
    BackendInstance backendA = backend("backend-a", "http://localhost:9101");
    BackendInstance backendB = backend("backend-b", "http://localhost:9102");
    BackendInstance backendC = backend("backend-c", "http://localhost:9103");

    backendA.incrementActiveConnections();
    backendB.incrementActiveConnections();
    backendB.incrementActiveConnections();
    backendC.incrementActiveConnections();

    List<BackendInstance> backends = List.of(backendA, backendB, backendC);

    assertEquals("backend-a", strategy.select(backends).name());
    assertEquals("backend-c", strategy.select(backends).name());
  }

  private static BackendInstance backend(String name, String baseUrl) {
    return new BackendInstance("test-route", name, URI.create(baseUrl), new HealthCheckConfig());
  }
}
