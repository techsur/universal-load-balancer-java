package io.omnibalancer.routing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.omnibalancer.backend.BackendInstance;
import io.omnibalancer.backend.BackendRegistry;
import io.omnibalancer.balancing.RoundRobinStrategy;
import io.omnibalancer.config.HealthCheckConfig;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;

class RoutingTableTest {

  @Test
  void shouldPreferMostSpecificHostAndPathMatch() {
    RoutingTable routingTable =
        new RoutingTable(
            List.of(
                route("default", List.of(), List.of(), 2),
                route("api", List.of("api.example.com"), List.of("/"), 1),
                route("admin", List.of("api.example.com"), List.of("/admin"), 0)));

    assertEquals(
        "admin", routingTable.resolve("api.example.com", "/admin/users").orElseThrow().name());
    assertEquals("api", routingTable.resolve("api.example.com", "/orders").orElseThrow().name());
    assertEquals(
        "default", routingTable.resolve("shop.example.com", "/orders").orElseThrow().name());
  }

  private static RouteRuntime route(
      String name, List<String> hosts, List<String> pathPrefixes, int order) {
    BackendInstance backend =
        new BackendInstance(
            name, name + "-backend", URI.create("http://localhost:9001"), new HealthCheckConfig());
    return new RouteRuntime(
        name,
        hosts,
        pathPrefixes,
        new BackendRegistry(List.of(backend)),
        new RoundRobinStrategy(),
        false,
        order);
  }
}
