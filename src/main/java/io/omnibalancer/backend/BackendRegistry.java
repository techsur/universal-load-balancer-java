package io.omnibalancer.backend;

import io.omnibalancer.balancing.LoadBalancingStrategy;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class BackendRegistry {
  private final List<BackendInstance> backends;

  public BackendRegistry(List<BackendInstance> backends) {
    this.backends = List.copyOf(backends);
  }

  public List<BackendInstance> allBackends() {
    return backends;
  }

  public synchronized Optional<BackendInstance> acquire(LoadBalancingStrategy strategy) {
    return acquire(strategy, Set.of());
  }

  public synchronized Optional<BackendInstance> acquire(
      LoadBalancingStrategy strategy, Set<String> excludedBackends) {
    List<BackendInstance> candidates =
        backends.stream()
            .filter(BackendInstance::isHealthy)
            .filter(backend -> !excludedBackends.contains(backend.name()))
            .toList();

    if (candidates.isEmpty()) {
      return Optional.empty();
    }

    BackendInstance selected = strategy.select(candidates);
    selected.incrementActiveConnections();
    return Optional.of(selected);
  }

  public void release(BackendInstance backend) {
    backend.decrementActiveConnections();
  }

  public int healthyCount() {
    return (int) backends.stream().filter(BackendInstance::isHealthy).count();
  }

  public boolean updateHealth(BackendInstance backend, boolean healthy, String reason) {
    return backend.updateHealth(healthy, reason);
  }
}
