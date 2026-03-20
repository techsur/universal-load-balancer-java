package io.omnibalancer.health;

import io.omnibalancer.backend.BackendInstance;
import io.omnibalancer.backend.BackendRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HealthChecker implements AutoCloseable {
  private static final Logger logger = LoggerFactory.getLogger(HealthChecker.class);

  private final BackendRegistry backendRegistry;
  private final HealthCheckProbe probe;
  private final ScheduledExecutorService scheduler;
  private final List<ScheduledFuture<?>> scheduledTasks = new ArrayList<>();

  public HealthChecker(BackendRegistry backendRegistry, HealthCheckProbe probe) {
    this(
        backendRegistry,
        probe,
        Executors.newScheduledThreadPool(Math.max(1, backendRegistry.allBackends().size())));
  }

  HealthChecker(
      BackendRegistry backendRegistry, HealthCheckProbe probe, ScheduledExecutorService scheduler) {
    this.backendRegistry = backendRegistry;
    this.probe = probe;
    this.scheduler = scheduler;
  }

  public void runInitialChecks() {
    for (BackendInstance backend : backendRegistry.allBackends()) {
      runCheck(backend);
    }
  }

  public void start() {
    for (BackendInstance backend : backendRegistry.allBackends()) {
      if (!backend.healthCheck().enabled) {
        continue;
      }
      Duration interval = backend.healthCheck().interval;
      ScheduledFuture<?> future =
          scheduler.scheduleAtFixedRate(
              () -> runCheck(backend),
              interval.toMillis(),
              interval.toMillis(),
              TimeUnit.MILLISECONDS);
      scheduledTasks.add(future);
    }
  }

  void runCheck(BackendInstance backend) {
    if (!backend.healthCheck().enabled) {
      backend.updateHealth(true, null);
      return;
    }

    try {
      HealthCheckResult result = probe.probe(backend);
      boolean changed = backendRegistry.updateHealth(backend, result.healthy(), result.detail());
      if (changed) {
        logger
            .atInfo()
            .addKeyValue("event", "health_transition")
            .addKeyValue("backend", backend.name())
            .addKeyValue("healthy", result.healthy())
            .addKeyValue("statusCode", result.statusCode())
            .addKeyValue("detail", result.detail())
            .log("Backend health changed");
      }
    } catch (Exception exception) {
      boolean changed = backendRegistry.updateHealth(backend, false, exception.getMessage());
      if (changed) {
        logger
            .atWarn()
            .addKeyValue("event", "health_transition")
            .addKeyValue("backend", backend.name())
            .addKeyValue("healthy", false)
            .addKeyValue("detail", exception.getMessage())
            .log("Backend health changed");
      }
    }
  }

  @Override
  public void close() {
    for (ScheduledFuture<?> scheduledTask : scheduledTasks) {
      scheduledTask.cancel(true);
    }
    scheduler.shutdownNow();
  }
}
