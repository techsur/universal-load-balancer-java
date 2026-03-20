package io.omnibalancer.balancing;

import io.omnibalancer.backend.BackendInstance;
import java.util.List;

public interface LoadBalancingStrategy {
  BackendInstance select(List<BackendInstance> candidates);

  String name();
}
