package io.omnibalancer.balancing;

import io.omnibalancer.backend.BackendInstance;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public final class RoundRobinStrategy implements LoadBalancingStrategy {
  private final AtomicInteger counter = new AtomicInteger();

  @Override
  public BackendInstance select(List<BackendInstance> candidates) {
    int index = Math.floorMod(counter.getAndIncrement(), candidates.size());
    return candidates.get(index);
  }

  @Override
  public String name() {
    return "round-robin";
  }
}
