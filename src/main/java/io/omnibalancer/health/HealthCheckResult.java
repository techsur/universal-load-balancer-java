package io.omnibalancer.health;

public record HealthCheckResult(boolean healthy, int statusCode, String detail) {}
