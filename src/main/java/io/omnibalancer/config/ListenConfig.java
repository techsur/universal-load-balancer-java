package io.omnibalancer.config;

public final class ListenConfig {
  public String host = "0.0.0.0";
  public int port = 8080;
  public TlsConfig tls = new TlsConfig();

  public void validate() {
    TlsConfig.requireNotBlank("listen.host", host);
    if (port < 0 || port > 65535) {
      throw new ValidationException("listen.port must be between 0 and 65535.");
    }
    if (tls == null) {
      tls = new TlsConfig();
    }
    tls.validate("listen.tls");
  }
}
