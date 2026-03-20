package io.omnibalancer.bootstrap;

import io.omnibalancer.config.StrategyType;
import java.nio.file.Path;

public final class CliParser {

  private CliParser() {}

  public static CliOptions parse(String[] args) {
    Path configPath = null;
    String listenHost = null;
    Integer listenPort = null;
    String logLevel = null;
    StrategyType strategy = null;
    boolean help = false;

    for (int index = 0; index < args.length; index++) {
      String arg = args[index];
      switch (arg) {
        case "--help", "-h" -> help = true;
        case "--config" -> configPath = Path.of(nextValue(args, ++index, arg));
        case "--listen" -> {
          String listenValue = nextValue(args, ++index, arg);
          String[] parts = listenValue.split(":", 2);
          if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            throw new StartupException(
                "Invalid --listen value '%s'. Expected host:port.".formatted(listenValue));
          }
          listenHost = parts[0].trim();
          try {
            listenPort = Integer.parseInt(parts[1].trim());
          } catch (NumberFormatException exception) {
            throw new StartupException(
                "Invalid --listen port '%s'. Expected an integer.".formatted(parts[1].trim()),
                exception);
          }
        }
        case "--log-level" -> logLevel = nextValue(args, ++index, arg);
        case "--strategy" -> strategy = StrategyType.fromValue(nextValue(args, ++index, arg));
        default -> throw new StartupException("Unknown argument: %s".formatted(arg));
      }
    }

    return new CliOptions(configPath, listenHost, listenPort, logLevel, strategy, help);
  }

  private static String nextValue(String[] args, int index, String option) {
    if (index >= args.length) {
      throw new StartupException("Missing value for %s.".formatted(option));
    }
    return args[index];
  }

  public static String usage() {
    return """
                Usage: java -jar omnibalancer.jar --config config.yaml [options]

                Options:
                  --config <path>      Path to YAML or JSON configuration file
                  --listen <host:port> Override listen host and port
                  --log-level <level>  Override log level (TRACE, DEBUG, INFO, WARN, ERROR)
                  --strategy <name>    Override strategy (round-robin, least-connections)
                  --help               Show this message
                """;
  }
}
