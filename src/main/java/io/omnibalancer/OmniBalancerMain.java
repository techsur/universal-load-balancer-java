package io.omnibalancer;

import io.omnibalancer.bootstrap.CliOptions;
import io.omnibalancer.bootstrap.CliParser;
import io.omnibalancer.bootstrap.StartupException;
import io.omnibalancer.config.AppConfig;
import io.omnibalancer.config.ConfigLoader;
import java.nio.file.Path;

public final class OmniBalancerMain {

  private OmniBalancerMain() {}

  public static void main(String[] args) {
    try {
      CliOptions options = CliParser.parse(args);
      if (options.helpRequested()) {
        System.out.println(CliParser.usage());
        return;
      }

      Path configPath =
          options.configPath() == null
              ? Path.of("config", "example-config.yaml")
              : options.configPath();
      AppConfig config = ConfigLoader.load(configPath, options);
      System.setProperty("LOG_LEVEL", config.logLevel);

      OmniBalancerApplication application = OmniBalancerApplication.create(config);
      Runtime.getRuntime().addShutdownHook(new Thread(application::stop, "omnibalancer-shutdown"));
      application.start();
      application.awaitTermination();
    } catch (StartupException exception) {
      System.err.println(exception.getMessage());
      System.err.println();
      System.err.println(CliParser.usage());
      System.exit(1);
    } catch (Exception exception) {
      System.err.println("Failed to start OmniBalancer: " + exception.getMessage());
      exception.printStackTrace(System.err);
      System.exit(1);
    }
  }
}
