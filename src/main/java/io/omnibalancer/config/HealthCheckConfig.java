package io.omnibalancer.config;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Set;

public final class HealthCheckConfig {
  public boolean enabled = true;
  public String path = "/health";

  @JsonDeserialize(using = FlexibleDurationDeserializer.class)
  public Duration interval = Duration.ofSeconds(10);

  @JsonDeserialize(using = FlexibleDurationDeserializer.class)
  public Duration timeout = Duration.ofSeconds(2);

  public Set<Integer> expectedStatusCodes = new LinkedHashSet<>(Set.of(200));

  public HealthCheckConfig mergedWith(HealthCheckConfig override) {
    if (override == null) {
      return copy();
    }

    HealthCheckConfig merged = copy();
    merged.enabled = override.enabled;
    if (override.path != null) {
      merged.path = override.path;
    }
    if (override.interval != null) {
      merged.interval = override.interval;
    }
    if (override.timeout != null) {
      merged.timeout = override.timeout;
    }
    if (override.expectedStatusCodes != null && !override.expectedStatusCodes.isEmpty()) {
      merged.expectedStatusCodes = new LinkedHashSet<>(override.expectedStatusCodes);
    }
    return merged;
  }

  public HealthCheckConfig copy() {
    HealthCheckConfig config = new HealthCheckConfig();
    config.enabled = enabled;
    config.path = path;
    config.interval = interval;
    config.timeout = timeout;
    config.expectedStatusCodes =
        expectedStatusCodes == null
            ? new LinkedHashSet<>()
            : new LinkedHashSet<>(expectedStatusCodes);
    return config;
  }

  public void validate(String pathPrefix) {
    if (!enabled) {
      return;
    }
    TlsConfig.requireNotBlank(pathPrefix + ".path", path);
    if (!path.startsWith("/")) {
      throw new ValidationException("%s.path must start with '/'.".formatted(pathPrefix));
    }
    if (interval == null || interval.isZero() || interval.isNegative()) {
      throw new ValidationException("%s.interval must be greater than zero.".formatted(pathPrefix));
    }
    if (timeout == null || timeout.isZero() || timeout.isNegative()) {
      throw new ValidationException("%s.timeout must be greater than zero.".formatted(pathPrefix));
    }
    if (expectedStatusCodes == null || expectedStatusCodes.isEmpty()) {
      throw new ValidationException(
          "%s.expectedStatusCodes must not be empty.".formatted(pathPrefix));
    }
    for (Integer statusCode : expectedStatusCodes) {
      if (statusCode == null || statusCode < 100 || statusCode > 599) {
        throw new ValidationException(
            "%s.expectedStatusCodes contains invalid HTTP status code '%s'."
                .formatted(pathPrefix, statusCode));
      }
    }
  }
}
