package io.omnibalancer.bootstrap;

import io.omnibalancer.config.StrategyType;
import java.nio.file.Path;

public record CliOptions(
    Path configPath,
    String listenHost,
    Integer listenPort,
    String logLevel,
    StrategyType strategy,
    boolean helpRequested) {

  public static CliOptions defaults() {
    return new CliOptions(null, null, null, null, null, false);
  }

  public boolean hasListenOverride() {
    return listenHost != null && listenPort != null;
  }
}
