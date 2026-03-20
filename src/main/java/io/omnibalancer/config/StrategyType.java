package io.omnibalancer.config;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import io.omnibalancer.bootstrap.StartupException;
import java.util.Locale;

public enum StrategyType {
  ROUND_ROBIN,
  LEAST_CONNECTIONS;

  @JsonCreator
  public static StrategyType fromValue(String value) {
    if (value == null) {
      return null;
    }

    return switch (value.trim().toLowerCase(Locale.ROOT)) {
      case "round-robin", "round_robin", "roundrobin" -> ROUND_ROBIN;
      case "least-connections", "least_connections", "leastconnections" -> LEAST_CONNECTIONS;
      default ->
          throw new StartupException(
              "Unknown strategy '%s'. Supported values: round-robin, least-connections."
                  .formatted(value));
    };
  }

  @JsonValue
  public String serializedValue() {
    return switch (this) {
      case ROUND_ROBIN -> "round-robin";
      case LEAST_CONNECTIONS -> "least-connections";
    };
  }
}
