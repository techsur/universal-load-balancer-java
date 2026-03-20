package io.omnibalancer.health;

import io.omnibalancer.backend.BackendInstance;

@FunctionalInterface
public interface HealthCheckProbe {
  HealthCheckResult probe(BackendInstance backend) throws Exception;
}
