package io.omnibalancer.proxy;

import com.sun.net.httpserver.Headers;
import java.net.http.HttpHeaders;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ForwardedHeaderUtil {
  private static final Set<String> HOP_BY_HOP_HEADERS =
      Set.of(
          "connection",
          "keep-alive",
          "proxy-authenticate",
          "proxy-authorization",
          "te",
          "trailer",
          "transfer-encoding",
          "upgrade",
          "host");

  private ForwardedHeaderUtil() {}

  public static Map<String, List<String>> buildForwardHeaders(
      Headers requestHeaders, String remoteIp, String scheme, String forwardedHost) {
    Map<String, List<String>> forwardedHeaders = new LinkedHashMap<>();
    for (Map.Entry<String, List<String>> entry : requestHeaders.entrySet()) {
      if (isHopByHop(entry.getKey())) {
        continue;
      }
      forwardedHeaders.put(entry.getKey(), List.copyOf(entry.getValue()));
    }

    String existingForwardedFor = requestHeaders.getFirst("X-Forwarded-For");
    String combinedForwardedFor =
        existingForwardedFor == null || existingForwardedFor.isBlank()
            ? remoteIp
            : existingForwardedFor + ", " + remoteIp;
    forwardedHeaders.put("X-Forwarded-For", List.of(combinedForwardedFor));
    forwardedHeaders.put("X-Forwarded-Proto", List.of(scheme));
    forwardedHeaders.put("X-Real-IP", List.of(remoteIp));
    if (forwardedHost != null && !forwardedHost.isBlank()) {
      forwardedHeaders.put("X-Forwarded-Host", List.of(forwardedHost));
    }
    return forwardedHeaders;
  }

  public static void copyResponseHeaders(HttpHeaders responseHeaders, Headers targetHeaders) {
    for (Map.Entry<String, List<String>> entry : responseHeaders.map().entrySet()) {
      if (isHopByHop(entry.getKey())) {
        continue;
      }
      targetHeaders.put(entry.getKey(), new ArrayList<>(entry.getValue()));
    }
  }

  private static boolean isHopByHop(String headerName) {
    return HOP_BY_HOP_HEADERS.contains(headerName.toLowerCase(Locale.ROOT));
  }
}
