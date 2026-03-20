package io.omnibalancer.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.omnibalancer.bootstrap.CliOptions;
import io.omnibalancer.bootstrap.StartupException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigLoaderTest {

  @TempDir Path tempDir;

  @Test
  void shouldParseYamlAndApplyDefaults() throws IOException {
    Path configPath = tempDir.resolve("config.yaml");
    Files.writeString(
        configPath,
        """
                listen:
                  host: 127.0.0.1
                  port: 8081
                strategy: round-robin
                log-level: DEBUG
                connect-timeout: 1s
                request-timeout: 5s
                health-check:
                  path: /ready
                  interval: 500ms
                  timeout: 250ms
                  expected-status-codes: [200, 204]
                backends:
                  - base-url: http://localhost:9001
                  - name: api-b
                    base-url: https://localhost:9443/api
                """);

    AppConfig config = ConfigLoader.load(configPath, CliOptions.defaults());

    assertEquals("127.0.0.1", config.listen.host);
    assertEquals(8081, config.listen.port);
    assertEquals(StrategyType.ROUND_ROBIN, config.strategy);
    assertEquals("DEBUG", config.logLevel);
    assertEquals("localhost:9001", config.backends.getFirst().name);
    assertEquals(
        "/ready", config.backends.getFirst().effectiveHealthCheck(config.healthCheck).path);
    assertEquals("api-b", config.backends.get(1).name);
  }

  @Test
  void shouldRejectInvalidBackendConfiguration() throws IOException {
    Path configPath = tempDir.resolve("invalid.yaml");
    Files.writeString(
        configPath,
        """
                backends:
                  - name: bad
                    base-url: ftp://localhost:21
                """);

    StartupException exception =
        assertThrows(
            StartupException.class, () -> ConfigLoader.load(configPath, CliOptions.defaults()));

    assertEquals(
        "Invalid configuration: backends[0].baseUrl must use http or https.",
        exception.getMessage());
  }

  @Test
  void shouldParseRouteBasedGatewayConfiguration() throws IOException {
    Path configPath = tempDir.resolve("routes.yaml");
    Files.writeString(
        configPath,
        """
                listen:
                  host: 127.0.0.1
                  port: 8080
                strategy: round-robin
                preserve-host-header: false
                routes:
                  - name: api-gateway
                    hosts: [api.example.com]
                    path-prefixes: [/]
                    preserve-host-header: true
                    strategy: least-connections
                    backends:
                      - name: gateway-a
                        base-url: http://localhost:9001
                      - name: gateway-b
                        base-url: http://localhost:9002
                """);

    AppConfig config = ConfigLoader.load(configPath, CliOptions.defaults());

    assertEquals(1, config.routes.size());
    assertEquals("api-gateway", config.routes.getFirst().name);
    assertEquals(List.of("api.example.com"), config.routes.getFirst().hosts);
    assertEquals(List.of("/"), config.routes.getFirst().pathPrefixes);
    assertEquals(
        true, config.routes.getFirst().effectivePreserveHostHeader(config.preserveHostHeader));
    assertEquals(
        StrategyType.LEAST_CONNECTIONS,
        config.routes.getFirst().effectiveStrategy(config.strategy));
  }
}
