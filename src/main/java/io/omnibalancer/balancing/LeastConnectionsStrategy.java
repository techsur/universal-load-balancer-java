package io.omnibalancer.balancing;

import io.omnibalancer.backend.BackendInstance;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public final class LeastConnectionsStrategy implements LoadBalancingStrategy {
  private final AtomicInteger tieBreaker = new AtomicInteger();

  @Override
  public BackendInstance select(List<BackendInstance> candidates) {
    int lowestActiveConnections =
        candidates.stream().mapToInt(BackendInstance::activeConnections).min().orElseThrow();
    List<BackendInstance> lowestCandidates =
        candidates.stream()
            .filter(backend -> backend.activeConnections() == lowestActiveConnections)
            .sorted(Comparator.comparing(BackendInstance::name))
            .toList();
    int index = Math.floorMod(tieBreaker.getAndIncrement(), lowestCandidates.size());
    return lowestCandidates.get(index);
  }

  @Override
  public String name() {
    return "least-connections";
  }
}
