package io.omnibalancer.proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.Headers;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ForwardedHeaderUtilTest {

  @Test
  void shouldPreserveHeadersAndAppendProxyHeaders() {
    Headers headers = new Headers();
    headers.add("Accept", "application/json");
    headers.add("Connection", "keep-alive");
    headers.add("Host", "client.example");
    headers.add("X-Forwarded-For", "10.0.0.1");

    Map<String, List<String>> forwardedHeaders =
        ForwardedHeaderUtil.buildForwardHeaders(headers, "10.0.0.2", "https", "client.example");

    assertEquals(List.of("application/json"), forwardedHeaders.get("Accept"));
    assertEquals(List.of("10.0.0.1, 10.0.0.2"), forwardedHeaders.get("X-Forwarded-For"));
    assertEquals(List.of("https"), forwardedHeaders.get("X-Forwarded-Proto"));
    assertEquals(List.of("10.0.0.2"), forwardedHeaders.get("X-Real-IP"));
    assertEquals(List.of("client.example"), forwardedHeaders.get("X-Forwarded-Host"));
    assertFalse(forwardedHeaders.containsKey("Connection"));
    assertFalse(forwardedHeaders.containsKey("Host"));
    assertTrue(forwardedHeaders.containsKey("Accept"));
  }
}
