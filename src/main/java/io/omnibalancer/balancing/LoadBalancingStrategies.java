package io.omnibalancer.balancing;

import io.omnibalancer.config.StrategyType;

public final class LoadBalancingStrategies {

  private LoadBalancingStrategies() {}

  public static LoadBalancingStrategy from(StrategyType strategyType) {
    return switch (strategyType) {
      case ROUND_ROBIN -> new RoundRobinStrategy();
      case LEAST_CONNECTIONS -> new LeastConnectionsStrategy();
    };
  }
}
