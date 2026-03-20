package io.omnibalancer.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import java.io.IOException;
import java.time.Duration;
import java.util.Locale;

public final class FlexibleDurationDeserializer extends JsonDeserializer<Duration> {

  @Override
  public Duration deserialize(JsonParser parser, DeserializationContext context)
      throws IOException {
    if (parser.currentToken().isNumeric()) {
      return Duration.ofMillis(parser.getLongValue());
    }

    String rawValue = parser.getValueAsString();
    if (rawValue == null || rawValue.isBlank()) {
      return null;
    }

    return parse(rawValue);
  }

  public static Duration parse(String rawValue) {
    String normalized = rawValue.trim().toLowerCase(Locale.ROOT);
    try {
      if (normalized.matches("^-?\\d+$")) {
        return Duration.ofMillis(Long.parseLong(normalized));
      }
      if (normalized.endsWith("ms")) {
        return Duration.ofMillis(Long.parseLong(normalized.substring(0, normalized.length() - 2)));
      }
      if (normalized.endsWith("s")) {
        return Duration.ofSeconds(Long.parseLong(normalized.substring(0, normalized.length() - 1)));
      }
      if (normalized.endsWith("m")) {
        return Duration.ofMinutes(Long.parseLong(normalized.substring(0, normalized.length() - 1)));
      }
      if (normalized.endsWith("h")) {
        return Duration.ofHours(Long.parseLong(normalized.substring(0, normalized.length() - 1)));
      }
      if (normalized.endsWith("d")) {
        return Duration.ofDays(Long.parseLong(normalized.substring(0, normalized.length() - 1)));
      }
      return Duration.parse(rawValue.trim());
    } catch (RuntimeException exception) {
      throw new ValidationException("Invalid duration value '%s'.".formatted(rawValue));
    }
  }
}
