package io.omnibalancer.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.omnibalancer.bootstrap.CliOptions;
import io.omnibalancer.bootstrap.StartupException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ConfigLoader {

  private ConfigLoader() {}

  public static AppConfig load(Path path, CliOptions options) {
    if (path == null) {
      throw new StartupException("A config file is required. Use --config <path>.");
    }
    if (!Files.exists(path)) {
      throw new StartupException("Config file not found: %s".formatted(path.toAbsolutePath()));
    }

    try {
      ObjectMapper mapper = mapperFor(path);
      AppConfig config = mapper.readValue(path.toFile(), AppConfig.class);
      config.applyOverrides(options);
      config.validate();
      return config;
    } catch (ValidationException exception) {
      throw new StartupException(
          "Invalid configuration: %s".formatted(exception.getMessage()), exception);
    } catch (IOException exception) {
      throw new StartupException(
          "Failed to read config file %s.".formatted(path.toAbsolutePath()), exception);
    }
  }

  static ObjectMapper mapperFor(Path path) {
    String fileName = path.getFileName().toString().toLowerCase();
    ObjectMapper mapper =
        fileName.endsWith(".yaml") || fileName.endsWith(".yml")
            ? new ObjectMapper(new YAMLFactory())
            : new ObjectMapper();
    mapper.registerModule(new JavaTimeModule());
    mapper.setPropertyNamingStrategy(PropertyNamingStrategies.KEBAB_CASE);
    mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);
    return mapper;
  }
}
