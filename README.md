# OmniBalancer

OmniBalancer is a lightweight standalone HTTP/HTTPS reverse proxy and load balancer built on Java 21. It runs as a single self-contained jar, reads YAML or JSON config, performs backend health checks, and exposes simple operational endpoints without requiring Docker or external services.

It is designed for two common deployment styles:

1. `Client -> OmniBalancer -> Backend services`
2. `Client -> OmniBalancer -> API Gateway -> Services`

This README explains both in a step-by-step way.

## Features

- Configurable listener with optional TLS termination
- Round-robin and least-connections load balancing
- Per-backend health checks with automatic exclusion and recovery
- Optional host/path-based routes with per-route backend pools
- Optional upstream `Host` header preservation for API Gateway host predicates
- Preserved proxy headers: `X-Forwarded-For`, `X-Forwarded-Proto`, `X-Real-IP`, `X-Forwarded-Host`
- Structured JSON logs for request flow and health transitions
- Built-in `/health`, `/stats`, and `/metrics` endpoints
- Maven build, unit tests, and integration coverage

## Architecture

### Simple load balancer mode

```text
Client -> OmniBalancer -> Service A
                       -> Service B
                       -> Service C
```

Use this when OmniBalancer should distribute traffic directly across backend applications.

### API Gateway fronting mode

```text
Client -> OmniBalancer -> API Gateway node 1 -> Services
                       -> API Gateway node 2 -> Services
```

Use this when you already have an API Gateway and OmniBalancer should distribute traffic across multiple gateway instances.

## Important Terms

- Client: the caller of your public API
- OmniBalancer: this application
- Backend: any upstream target configured in OmniBalancer
- Route: a host/path match rule in OmniBalancer that points to a backend pool
- API Gateway: the component behind OmniBalancer that routes to services
- Service: your application business services behind the gateway

## Project Structure

```text
src/main/java       Application source
src/main/resources  Runtime logging config
src/test/java       Unit and integration tests
config/             Example configuration
pom.xml             Maven build
README.md
```

## Prerequisites

1. Install Java 21.
2. Install Maven 3.9+.
3. Make sure your backend services or API Gateway instances are reachable from the OmniBalancer host.

## Build And Test

Run formatting and tests:

```bash
mvn spotless:apply test
```

Build the runnable jar:

```bash
mvn -DskipTests package
```

The runnable artifact is:

```text
target/omnibalancer.jar
```

## Step-By-Step: Simple Load Balancer Mode

### Step 1: Start your backend applications

For example, run two applications on:

- `http://127.0.0.1:9001`
- `http://127.0.0.1:9002`

Each backend should expose a health endpoint such as `/health` or `/actuator/health`.

### Step 2: Use the simple example config

See [example-config.yaml](C:/Codes/Codex/universal-load-balancer-java/config/example-config.yaml):

```yaml
listen:
  host: 0.0.0.0
  port: 8080

strategy: round-robin
log-level: INFO
connect-timeout: 2s
request-timeout: 30s
shutdown-grace-period: 10s
preserve-host-header: false

health-check:
  path: /health
  interval: 5s
  timeout: 1s
  expected-status-codes: [200, 204]

backends:
  - name: demo-a
    base-url: http://127.0.0.1:9001
  - name: demo-b
    base-url: http://127.0.0.1:9002
```

### Step 3: Start OmniBalancer

```bash
java -jar target/omnibalancer.jar --config config/example-config.yaml
```

### Step 4: Send requests to OmniBalancer

Your clients should call:

```text
http://<omnibalancer-host>:8080
```

Example:

```bash
curl http://127.0.0.1:8080/orders/123
```

Do not call `9001` or `9002` from the client directly if you want load balancing.

### Step 5: Verify health and stats

Balancer health:

```bash
curl http://127.0.0.1:8080/health
```

Balancer stats:

```bash
curl http://127.0.0.1:8080/stats
```

## Step-By-Step: API Gateway Fronting Mode

This is the pattern you asked about:

```text
Client -> OmniBalancer -> API Gateway -> Services
```

### Step 1: Decide the public URL clients will call

Pick a public hostname such as:

```text
https://api.example.com
```

That is the URL the client should call.

Clients should not call the API Gateway nodes directly.

### Step 2: Point that hostname to OmniBalancer

Your DNS or outer load balancer should resolve `api.example.com` to the OmniBalancer host or VIP.

Example:

- Public DNS: `api.example.com -> 203.0.113.10`
- OmniBalancer listens on: `0.0.0.0:443` or `0.0.0.0:8080`

### Step 3: Configure OmniBalancer to target API Gateway nodes

See [api-gateway-config.yaml](C:/Codes/Codex/universal-load-balancer-java/config/api-gateway-config.yaml):

```yaml
listen:
  host: 0.0.0.0
  port: 8080

strategy: round-robin
log-level: INFO
connect-timeout: 2s
request-timeout: 30s
shutdown-grace-period: 10s
preserve-host-header: false

health-check:
  path: /actuator/health
  interval: 5s
  timeout: 1s
  expected-status-codes: [200]

routes:
  - name: api-gateway
    hosts: [api.example.com]
    path-prefixes: [/]
    preserve-host-header: true
    backends:
      - name: gateway-a
        base-url: http://10.0.1.21:8080
      - name: gateway-b
        base-url: http://10.0.1.22:8080
```

What this means:

- OmniBalancer listens for incoming client traffic
- When the client host is `api.example.com`
- OmniBalancer selects one healthy API Gateway node
- The original `Host` header is preserved
- The gateway can still apply host-based routing or URL generation rules correctly

### Step 4: Configure the API Gateway

The API Gateway configuration stays in the API Gateway, not in OmniBalancer.

For example, in Spring Cloud Gateway:

```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: orders
          uri: http://orders-service:8081
          predicates:
            - Path=/orders/**
        - id: payments
          uri: http://payments-service:8082
          predicates:
            - Path=/payments/**
```

Responsibility split:

- OmniBalancer chooses a healthy API Gateway node
- API Gateway chooses the destination service

### Step 5: Configure backend services behind the gateway

If your services are Spring Boot apps, they should usually trust forwarded headers.

Example:

```properties
server.forward-headers-strategy=framework
management.endpoints.web.exposure.include=health,info
management.endpoint.health.probes.enabled=true
```

### Step 6: Configure clients

Clients should use the outer public URL only:

```text
https://api.example.com
```

Example client configuration:

```properties
external.api.base-url=https://api.example.com
```

The client should not know about:

- `gateway-a`
- `gateway-b`
- `orders-service`
- `payments-service`

### Step 7: Verify the full path

Locally, you can simulate host-based routing like this:

```bash
curl -H "Host: api.example.com" http://127.0.0.1:8080/orders/123
```

Expected behavior:

- If a matching route exists and a backend is healthy, the request is proxied
- If the route exists but all backends are unhealthy, OmniBalancer returns `503`
- If no route matches the host/path, OmniBalancer returns `404`

## Who Configures What

### Client configuration

Configure:

- The public URL only

Example:

```text
https://api.example.com
```

### OmniBalancer configuration

Configure:

- Listen host and port
- Global strategy
- Health-check defaults
- Backend pool or route-based backend pools
- Whether to preserve the incoming `Host` header

### API Gateway configuration

Configure:

- Path or host-based routes to services
- Auth, rate limiting, request transformation, gateway concerns

### Service configuration

Configure:

- Actual business endpoints
- Internal service ports
- Health endpoints
- Forwarded-header handling if needed

## Configuration Reference

### Top-level settings

- `listen.host`: host/IP OmniBalancer binds to
- `listen.port`: port OmniBalancer listens on
- `listen.tls.*`: optional TLS termination settings
- `strategy`: global default balancing strategy
- `log-level`: `TRACE`, `DEBUG`, `INFO`, `WARN`, or `ERROR`
- `connect-timeout`: upstream connection timeout
- `request-timeout`: upstream request timeout
- `shutdown-grace-period`: graceful shutdown window
- `preserve-host-header`: global default for forwarding the original `Host`
- `health-check`: default health-check settings

### Health-check settings

- `path`: health endpoint path on the backend
- `interval`: how often to probe
- `timeout`: per-health-check timeout
- `expected-status-codes`: statuses considered healthy

### Backend settings

- `name`: backend display name
- `base-url`: backend base URL such as `http://host:port` or `https://host:port/base`
- `health-check`: optional per-backend override

### Route settings

- `name`: route name used in logs and stats
- `hosts`: host match list
- `path-prefixes`: path prefix match list
- `strategy`: optional route-specific strategy override
- `preserve-host-header`: optional route-specific override
- `backends`: backend pool for that route

## Route Matching Rules

OmniBalancer supports route-aware matching.

### Host matching

Supported forms:

- Exact host: `api.example.com`
- Wildcard host: `*.example.com`
- Catch-all host: `*`
- Empty host list: match any host

### Path matching

Supported forms:

- `/`
- `/api`
- `/admin`

Behavior:

- Longest matching path prefix wins
- More specific host matches win over broad ones
- If no route matches, OmniBalancer returns `404`

## Proxy Headers

OmniBalancer forwards or sets:

- `X-Forwarded-For`
- `X-Forwarded-Proto`
- `X-Real-IP`
- `X-Forwarded-Host`

If `preserve-host-header: true` is enabled on a matched route, OmniBalancer also forwards the original client `Host` header to the upstream.

Use `preserve-host-header: true` when:

- Your API Gateway uses host-based predicates
- Your upstream generates absolute URLs based on `Host`
- Your upstream security rules depend on the incoming host name

## Operational Endpoints

- `GET /health`: process health and backend counts
- `GET /stats`: JSON stats snapshot
- `GET /metrics`: alias for `/stats`

`/stats` includes:

- Total request count
- Routed request count
- Error count
- No-route-match errors
- No-healthy-backend errors
- Route summaries
- Backend health and active connection counts

## CLI Usage

```bash
java -jar target/omnibalancer.jar --config config/example-config.yaml
```

Supported CLI flags:

- `--config <path>`
- `--listen <host:port>`
- `--log-level <level>`
- `--strategy <round-robin|least-connections>`
- `--help`

Example:

```bash
java -jar target/omnibalancer.jar \
  --config config/api-gateway-config.yaml \
  --listen 127.0.0.1:8080 \
  --log-level DEBUG \
  --strategy least-connections
```

## Example URL Flow

Example deployment:

- Client URL: `https://api.example.com/orders/42`
- OmniBalancer public listener: `0.0.0.0:443`
- Gateway nodes:
  - `http://gateway-1.internal:8080`
  - `http://gateway-2.internal:8080`
- Services behind gateway:
  - `http://orders-service:8081`
  - `http://payments-service:8082`

Flow:

1. Client calls `https://api.example.com/orders/42`
2. DNS resolves `api.example.com` to OmniBalancer
3. OmniBalancer matches the route for `api.example.com`
4. OmniBalancer forwards to one healthy gateway node
5. API Gateway routes `/orders/42` to `orders-service`
6. Response returns through API Gateway and OmniBalancer to the client

## Design Notes

- The application uses the JDK HTTP server and `HttpClient` to stay small and portable while still supporting HTTP and HTTPS backends.
- Backend state is tracked centrally so health changes and active-connection counts remain thread-safe and visible to both routing and stats.
- Route selection is host/path-aware, and each route owns its own backend pool and balancing strategy while sharing the same listener, health-checking, and metrics infrastructure.
- Load-balancing strategies are isolated behind a small abstraction so sticky sessions, weighting, or custom policies can be added later without rewriting the proxy path.
- Request bodies are buffered before forwarding, which keeps retry and forwarding logic straightforward but is not ideal for very large uploads.

## Tests

The test suite includes:

- Unit tests for round-robin and least-connections strategy behavior
- Unit tests for config parsing and validation
- Unit tests for route matching behavior
- Unit tests for health state transitions
- Unit tests for forwarded header handling
- Integration tests for direct backend balancing
- Integration tests for route-aware API Gateway fronting

Run them with:

```bash
mvn test
```

## Known Limitations

- Sticky sessions, weighted balancing, and rate limiting are not implemented yet.
- TLS termination expects an existing keystore file and does not generate certificates.
- Proxying currently buffers request and response bodies in memory instead of streaming them.
- OmniBalancer is a reverse proxy/load balancer, not a full API Gateway. Service-level routing rules still belong in your API Gateway.
