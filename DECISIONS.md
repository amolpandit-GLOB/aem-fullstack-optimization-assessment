# DECISIONS.md — AEM Weather Component Refactor

This document records the key architectural decisions made during the refactor,
the reasoning behind each choice, and any trade-offs accepted.

---

## 1. Security

### 1.1 API Key Removed from Source Code and Frontend

**Problem:** Three separate hardcoded API keys existed — one in `WeatherServiceImpl`,
one in `WeatherModel`, and one in the HTL `<script>` block. Any key in HTL is visible
to every browser that loads the page.

**Decision:** The API key is now stored exclusively in the OSGi factory configuration,
referenced in the `.cfg.json` file as `$[secret:weather.api.key]`.

The `$[secret:...]` syntax is the AEM as a Cloud Service secret variable mechanism.
In a local SDK environment, the value can be set as a plain string in the config file
(without the `$[secret:]` wrapper) or via the AEM SDK's local secret store. This keeps
the key out of source control in all environments.

The key is transmitted to the upstream API as an `X-Api-Key` request header instead of
a query parameter, which avoids the key appearing in server access logs.

### 1.2 Frontend Script Block Removed

**Problem:** The HTL template contained an inline `<script>` block that made a
client-side fetch to the weather API, exposing the API key and creating an unnecessary
client-to-third-party network dependency.

**Decision:** All weather data is resolved on the server via `WeatherModel`. The HTL
template renders only typed, escaped values from the model. No JavaScript is emitted
by the component.

If interactive (real-time) updates are required in the future, the recommended pattern
is a dedicated Sling servlet or Model Exporter endpoint — scoped to authenticated users
or behind a backend-for-frontend proxy — not a direct client-to-third-party API call.

### 1.3 HTL Context Escaping

**Problem:** Every expression in the original HTL used `context='unsafe'`, which
disables all XSS escaping.

**Decision:** All HTL expressions now use the default `text` context, which HTML-encodes
output. No `context='unsafe'` remains in the template.

---

## 2. Performance

### 2.1 Server-Side Caching

**Problem:** Every page render triggered a synchronous HTTP call to the external weather
API, with no timeout and no caching. Under load this would exhaust thread pools and
propagate upstream latency directly to page render time.

**Decision:** `WeatherServiceImpl` caches the JSON response per city using a
`ConcurrentHashMap` with a configurable TTL (`cacheTtlSeconds`, default 300 s).
On cache hit the upstream call is skipped entirely. On upstream failure, the last
successful cached value is returned ("stale-on-error" strategy) so the component
degrades gracefully rather than throwing an exception.

**Trade-off / Production Note:** A `ConcurrentHashMap` cache is local to a single
JVM instance. In an AEM as a Cloud Service cluster with horizontal scaling, each
pod maintains its own cache, which is acceptable for weather data (slight staleness
between pods is tolerable). For use cases requiring strict consistency across pods,
replace with a distributed cache (e.g. Hazelcast, Redis, or AEM's Sling Commons
Messaging bus). This is documented as a known limitation rather than a blocker for
this exercise.

### 2.2 Connection Timeouts

**Problem:** The legacy implementation had no `connectTimeout` or `readTimeout`.
A slow or unresponsive upstream API would block the servlet thread indefinitely.

**Decision:** Both timeouts are configurable via OSGi (`connectTimeoutMs` = 5 000 ms,
`readTimeoutMs` = 10 000 ms by default). The values are intentionally conservative;
a production system serving SLA-bound pages should use shorter read timeouts and
circuit-breaker logic (e.g. Resilience4j).

---

## 3. Architecture

### 3.1 OSGi Factory Configuration (Tenant-Aware)

**Problem:** The legacy implementation used a single `@Component` with hardcoded
constants — one service instance for the entire installation, with no way to configure
different API keys, endpoints, or TTLs per tenant.

**Decision:** `WeatherServiceImpl` is annotated with `@Designate(factory = true)`,
making it an OSGi factory service. Each factory configuration instance creates one
service registration with a distinct `tenantId`.

A new `WeatherServiceConfiguration` (`@ObjectClassDefinition`) defines the schema.
The default tenant ships as
`com.assessment.core.services.impl.WeatherServiceImpl~default.cfg.json`
under `ui.config/src/main/content/jcr_root/apps/assessment/osgiconfig/config/`.

To onboard a second tenant (e.g. "acme"), add:
```
com.assessment.core.services.impl.WeatherServiceImpl~acme.cfg.json
```
with its own `tenantId`, `apiKey`, and `apiEndpoint` values.

### 3.2 WeatherServiceResolver

**Problem:** Sling Models cannot easily bind a dynamic, cardinality-multiple list of
OSGi services directly. Placing that logic inside the model would couple it tightly
to the OSGi service registry.

**Decision:** A dedicated `WeatherServiceResolver` OSGi service (`WeatherServiceResolverImpl`)
aggregates all registered `WeatherService` factory instances via `@Reference(cardinality =
MULTIPLE, policy = DYNAMIC)`. It exposes a single `resolve(String tenantId)` method that
returns the correct instance, falling back to the "default" tenant if no exact match is
found.

`WeatherModel` injects only `WeatherServiceResolver` via `@OSGiService`, making the model
testable in isolation with a simple mock.

### 3.3 Tenant Resolution Strategy

**Decision:** `WeatherModel.resolveTenantId()` walks up the JCR resource tree from the
current page's content node, looking for a `tenantId` property. This allows a tenant ID
to be set at the site root (e.g. `/content/assessment` jcr:content) and inherited by all
pages beneath it without per-page authoring.

**Assumption:** The `tenantId` JCR property must be set on the site root content node
(or any ancestor) by an administrator. For this assessment the sample content under
`/content/assessment/us/en` will fall back to "default" since no `tenantId` property
is authored, which correctly maps to the default factory configuration.

### 3.4 WeatherData DTO (No Raw JSON in the View)

**Problem:** `WeatherModel.getWeatherJson()` returned the raw upstream JSON string,
which was rendered directly into the DOM with `context='unsafe'`. This is an XSS vector
and exposes implementation details of the upstream API contract to the frontend.

**Decision:** The raw JSON string is parsed inside `WeatherModel` into a `WeatherData`
value object. The HTL template accesses only `weatherData.temperature`,
`weatherData.wind`, and `weatherData.description` — all rendered with default (`text`)
escaping.

The JSON parsing is a minimal string-based implementation to avoid adding an OSGi
bundle dependency on a JSON library. Jackson is available on the AEM classpath and
can be used if the upstream schema grows in complexity.

---

## 4. Dispatcher Hardening

**Problem:** The legacy `filters.any` contained three dangerously broad rules:

| Legacy Rule | Risk |
|---|---|
| `allow GET /content/*` (no extension restriction) | Exposes `.json`, `.infinity.json`, `.childrenlist.json`, and other Sling renderings of every content node |
| `allow /bin/*` | Exposes every Sling servlet registered under `/bin`, many of which are not intended for anonymous access |
| `allow /etc.clientlibs/*` (no extension restriction) | Allows arbitrary path traversal under `/etc.clientlibs` |

**Decision:** The refactored `filters.any` applies a default-deny stance:

- `/content/assessment/*` is allowed only for the `html` extension and no arbitrary
  selectors (selector count = 0). A commented-out rule shows how to selectively enable
  the `.model.json` Sling Model Exporter if a decoupled consumer requires it.
- `/etc.clientlibs/*` is restricted to a known list of static asset extensions.
- `/bin/*` is removed entirely. If a specific `/bin` servlet is needed, its exact path
  must be added as a named rule with justification.
- A `/0000 deny *` rule is placed first to make the allowlist intent explicit.

**Assumption:** The Dispatcher configuration is evaluated in rule order and the first
matching rule wins. This is consistent with standard AEM Dispatcher behaviour.

---

## 5. Testing

**Approach:** Tests are split into two layers:

1. **Unit tests** (`WeatherServiceImplTest`, `WeatherServiceResolverImplTest`) — pure
   JUnit 5 + Mockito. No container, no network. A hand-crafted annotation stub
   supplies configuration to `WeatherServiceImpl.activate()` without an OSGi runtime.

2. **Model tests** (`WeatherModelTest`) — use the wcm.io AEM Mocks framework
   (`io.wcm.testing.aem-mock.junit5`), which provides a lightweight in-memory JCR
   repository and Sling request/resource infrastructure. The `WeatherServiceResolver` is
   mocked, so tests are deterministic and run without an AEM instance.

**Not covered:** End-to-end integration with the real weather API and full Dispatcher
rule evaluation. These are validated manually after deployment to the local AEM CS SDK.

---

## 6. Assumptions

- The AEM SDK version declared in the parent POM (`2026.2.24464`) is available in the
  local Maven repository or is resolvable from the Adobe public repository.
- The OSGi secret variable `weather.api.key` must be provisioned before the component
  returns live data. For local development, replace `$[secret:weather.api.key]` in the
  `.cfg.json` with a plain string value (do not commit real keys).
- The upstream `goweather.xyz` endpoint is a third-party service with no guaranteed SLA.
  The component is designed to fail gracefully (blank data, no exception) when it is
  unreachable.
- Dispatcher configuration changes require a Dispatcher restart to take effect in a
  local setup.
