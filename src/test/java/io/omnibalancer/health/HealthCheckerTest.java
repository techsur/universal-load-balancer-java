package io.omnibalancer.health;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.omnibalancer.backend.BackendInstance;
import io.omnibalancer.backend.BackendRegistry;
import io.omnibalancer.config.HealthCheckConfig;
import java.net.URI;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

class HealthCheckerTest {

  @Test
  void shouldFlipBackendHealthBasedOnProbeResults() {
    BackendInstance backend =
        new BackendInstance(
            "test-route", "backend-a", URI.create("http://localhost:9201"), healthCheck());
    BackendRegistry registry = new BackendRegistry(List.of(backend));
    AtomicBoolean healthy = new AtomicBoolean(false);

    HealthChecker checker =
        new HealthChecker(
            registry,
            ignored ->
                healthy.get()
                    ? new HealthCheckResult(true, 200, "ok")
                    : new HealthCheckResult(false, 503, "down"),
            Executors.newSingleThreadScheduledExecutor());

    checker.runCheck(backend);
    assertFalse(backend.isHealthy());

    healthy.set(true);
    checker.runCheck(backend);
    assertTrue(backend.isHealthy());

    checker.close();
  }

  private static HealthCheckConfig healthCheck() {
    HealthCheckConfig config = new HealthCheckConfig();
    config.path = "/health";
    return config;
  }
}
