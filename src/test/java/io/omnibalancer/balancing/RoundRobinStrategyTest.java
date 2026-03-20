package io.omnibalancer.balancing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.omnibalancer.backend.BackendInstance;
import io.omnibalancer.config.HealthCheckConfig;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;

class RoundRobinStrategyTest {

  @Test
  void shouldRotateBackendsSequentially() {
    RoundRobinStrategy strategy = new RoundRobinStrategy();
    List<BackendInstance> backends =
        List.of(
            backend("backend-a", "http://localhost:9001"),
            backend("backend-b", "http://localhost:9002"),
            backend("backend-c", "http://localhost:9003"));

    assertEquals("backend-a", strategy.select(backends).name());
    assertEquals("backend-b", strategy.select(backends).name());
    assertEquals("backend-c", strategy.select(backends).name());
    assertEquals("backend-a", strategy.select(backends).name());
  }

  private static BackendInstance backend(String name, String baseUrl) {
    return new BackendInstance("test-route", name, URI.create(baseUrl), new HealthCheckConfig());
  }
}
