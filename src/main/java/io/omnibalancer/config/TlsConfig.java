package io.omnibalancer.config;

public final class TlsConfig {
  public boolean enabled;
  public String keyStorePath;
  public String keyStorePassword;
  public String keyPassword;
  public String keyStoreType = "PKCS12";

  public void validate(String path) {
    if (!enabled) {
      return;
    }
    requireNotBlank(path + ".keyStorePath", keyStorePath);
    requireNotBlank(path + ".keyStorePassword", keyStorePassword);
    if (keyPassword == null || keyPassword.isBlank()) {
      keyPassword = keyStorePassword;
    }
    requireNotBlank(path + ".keyStoreType", keyStoreType);
  }

  static void requireNotBlank(String field, String value) {
    if (value == null || value.isBlank()) {
      throw new ValidationException("%s must not be blank.".formatted(field));
    }
  }
}
