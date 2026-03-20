package io.omnibalancer.config;

import java.net.URI;

public final class BackendConfig {
  public String name;
  public String baseUrl;
  public HealthCheckConfig healthCheck;

  public URI baseUri() {
    try {
      return URI.create(baseUrl);
    } catch (IllegalArgumentException exception) {
      throw new ValidationException("Invalid backend baseUrl '%s'.".formatted(baseUrl));
    }
  }

  public void validate(int index, HealthCheckConfig defaultHealthCheck) {
    String prefix = "backends[%d]".formatted(index);
    TlsConfig.requireNotBlank(prefix + ".baseUrl", baseUrl);

    URI uri = baseUri();
    if (!uri.isAbsolute()) {
      throw new ValidationException("%s.baseUrl must be an absolute URI.".formatted(prefix));
    }
    String scheme = uri.getScheme();
    if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
      throw new ValidationException("%s.baseUrl must use http or https.".formatted(prefix));
    }
    if (uri.getHost() == null || uri.getHost().isBlank()) {
      throw new ValidationException("%s.baseUrl must include a host.".formatted(prefix));
    }

    if (name == null || name.isBlank()) {
      name = uri.getHost() + ":" + effectivePort(uri);
    }

    HealthCheckConfig effectiveHealthCheck =
        (defaultHealthCheck == null ? new HealthCheckConfig() : defaultHealthCheck)
            .mergedWith(healthCheck);
    effectiveHealthCheck.validate(prefix + ".healthCheck");
  }

  public HealthCheckConfig effectiveHealthCheck(HealthCheckConfig defaultHealthCheck) {
    return (defaultHealthCheck == null ? new HealthCheckConfig() : defaultHealthCheck)
        .mergedWith(healthCheck);
  }

  private static int effectivePort(URI uri) {
    if (uri.getPort() >= 0) {
      return uri.getPort();
    }
    return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
  }
}
