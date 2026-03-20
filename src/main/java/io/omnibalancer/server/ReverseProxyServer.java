package io.omnibalancer.server;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import io.omnibalancer.config.ListenConfig;
import io.omnibalancer.config.TlsConfig;
import io.omnibalancer.metrics.StatsSnapshot;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

public final class ReverseProxyServer implements AutoCloseable {
  private final HttpServer server;
  private final ExecutorService requestExecutor;

  public ReverseProxyServer(
      ListenConfig listenConfig,
      HttpHandler proxyHandler,
      Supplier<StatsSnapshot> statsSupplier,
      ObjectMapper objectMapper)
      throws Exception {
    this.server = createServer(listenConfig);
    this.requestExecutor = Executors.newVirtualThreadPerTaskExecutor();

    server.setExecutor(requestExecutor);
    server.createContext("/health", new HealthEndpointHandler(statsSupplier, objectMapper));
    server.createContext("/stats", new StatsEndpointHandler(statsSupplier, objectMapper));
    server.createContext("/metrics", new StatsEndpointHandler(statsSupplier, objectMapper));
    server.createContext("/", proxyHandler);
  }

  public void start() {
    server.start();
  }

  public int port() {
    return server.getAddress().getPort();
  }

  public InetSocketAddress address() {
    return server.getAddress();
  }

  public void stop(Duration gracePeriod) {
    int delaySeconds =
        Math.toIntExact(Math.min(Integer.MAX_VALUE, Math.max(0, gracePeriod.getSeconds())));
    server.stop(delaySeconds);
    requestExecutor.close();
  }

  @Override
  public void close() {
    stop(Duration.ZERO);
  }

  private static HttpServer createServer(ListenConfig listenConfig) throws Exception {
    InetSocketAddress address = new InetSocketAddress(listenConfig.host, listenConfig.port);
    if (listenConfig.tls != null && listenConfig.tls.enabled) {
      HttpsServer httpsServer = HttpsServer.create(address, 0);
      httpsServer.setHttpsConfigurator(new HttpsConfigurator(createSslContext(listenConfig.tls)));
      return httpsServer;
    }
    return HttpServer.create(address, 0);
  }

  private static SSLContext createSslContext(TlsConfig tlsConfig) throws Exception {
    KeyStore keyStore = KeyStore.getInstance(tlsConfig.keyStoreType);
    Path keyStorePath = Path.of(tlsConfig.keyStorePath);
    try (InputStream inputStream = Files.newInputStream(keyStorePath)) {
      keyStore.load(inputStream, tlsConfig.keyStorePassword.toCharArray());
    }

    KeyManagerFactory keyManagerFactory =
        KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
    keyManagerFactory.init(keyStore, tlsConfig.keyPassword.toCharArray());

    SSLContext sslContext = SSLContext.getInstance("TLS");
    sslContext.init(keyManagerFactory.getKeyManagers(), null, null);
    return sslContext;
  }
}
