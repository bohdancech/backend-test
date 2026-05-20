# BackendTest — Land Route Calculator

Spring Boot service that calculates a land route between two countries by
traversing the borders graph from
[mledoze/countries](https://github.com/mledoze/countries).

## Requirements

- JDK 25 (project is configured for Java 25; tested on OpenJDK 25)
- Maven 3.9+
- Internet access on first startup — country data is fetched from
  `https://raw.githubusercontent.com/mledoze/countries/master/countries.json`

## Build & Run

```bash
mvn test           # run unit and web-layer tests
mvn spring-boot:run
```

The application listens on `http://localhost:8080` by default. The data URL
can be overridden via `countries.data.url` in `application.properties` or
the corresponding environment variable.

## API

### `GET /routing/{origin}/{destination}`

Returns the shortest land route between two countries identified by their
ISO 3166-1 alpha-3 (`cca3`) codes.

- **200 OK** — route found
  ```json
  { "route": ["CZE", "AUT", "ITA"] }
  ```
- **400 Bad Request** — no land route exists, or one of the codes is unknown

`cca3` codes are uppercase per ISO 3166-1; lowercase input is treated as
unknown and returns 400.

#### OpenAPI / Swagger UI

The service exposes an OpenAPI 3 definition and Swagger UI via
[springdoc-openapi](https://springdoc.org/):

- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI JSON: <http://localhost:8080/v3/api-docs>

#### Examples

```bash
curl http://localhost:8080/routing/CZE/ITA
# {"route":["CZE","AUT","ITA"]}

curl -i http://localhost:8080/routing/ISL/CZE
# HTTP/1.1 400
```

## Design

- `CountryService` indexes country data into a compact int-keyed adjacency
  representation at startup: each known `cca3` is mapped to a dense index
  (`0..n-1`), and borders are stored as `int[][]`. Lookups are O(1).
- `RoutingService` runs a breadth-first search over that graph. BFS over an
  unweighted graph yields the route with the fewest border crossings in
  **O(V + E)**. The hot path uses primitive arrays — `int[]` queue, `int[]`
  predecessor used both as visited marker and parent pointer — so no string
  hashing or autoboxing happens during traversal. For ~250 countries this
  is effectively instant.
- **Per-origin BFS cache** (default on, toggle via `routing.cache.enabled`).
  When enabled, the full BFS tree computed for an origin is memoized in a
  `ConcurrentHashMap<Integer, int[]>`; subsequent requests with the same
  origin skip BFS entirely and only walk the cached predecessor array to
  reconstruct the path. The dataset is loaded once and never mutates, so
  the cache never needs to be invalidated. Memory cost is bounded by
  V entries × V ints (~250 KB for the live dataset).
- `CountryDataConfig` fetches the JSON **once at application startup** and
  keeps it in memory for the lifetime of the process. The dataset describes
  geopolitical borders and is not expected to change frequently, so a single
  load on init is sufficient — a restart picks up any upstream changes. No
  background refresh, polling, or cache invalidation is wired in. The
  upstream serves the payload as `text/plain`, so the body is read as a raw
  string and parsed with Jackson explicitly rather than relying on
  content-type-driven `HttpMessageConverter`s.

### Module layout

```
controller/RoutingController   — REST endpoint
service/RoutingService         — BFS shortest-path
service/CountryService         — borders graph (cca3 → neighbours)
config/CountryDataConfig       — startup data load
model/Country, RouteResponse   — JSON DTOs
```

## Tests

- `RoutingServiceTest` — BFS edge cases (shortest-path selection,
  origin == destination, unknown country, island without borders,
  disconnected components) plus dedicated tests for the per-origin cache
  (hit, disabled, unreachable destinations).
- `CountryServiceTest` — indexing behaviour, null/missing fields, dropping
  border references to unknown countries, int-indexed view.
- `RoutingControllerTest` — `@WebMvcTest` slice: 200 with JSON body, 400
  on no route, lowercase path variables rejected, unexpected exceptions
  surface as 500 via the catch-all, missing static resource yields 404
  via the inherited `ResponseEntityExceptionHandler`.

```bash
mvn test
# Tests run: 19, Failures: 0, Errors: 0, Skipped: 0
```

## Security — CVE scan

Dependencies are pinned to versions free of currently published CVEs. Two
transitive dependencies are explicitly overridden in `pom.xml` to override
the Spring Boot 3.5.14 BOM defaults:

- `tomcat.version=10.1.55` (fixes 7 CVEs including 3× CVSS 9.x)
- `commons-lang3.version=3.18.0` (fixes GHSA-j288-q9x7-2f5v)

These pins should be removed once a Spring Boot patch release brings the
fixed versions in by default.

### Re-running the scan

Using [osv-scanner](https://github.com/google/osv-scanner) (Go binary, no
account required — queries the public OSV.dev database):

```bash
curl -sL -o /tmp/osv-scanner \
  https://github.com/google/osv-scanner/releases/latest/download/osv-scanner_linux_amd64
chmod +x /tmp/osv-scanner
/tmp/osv-scanner scan source --lockfile=pom.xml
# expected: No issues found
```

Or via the OWASP Dependency-Check Maven plugin (requires an NVD API key
for reasonable update times — get one for free at
<https://nvd.nist.gov/developers/request-an-api-key>):

```bash
mvn org.owasp:dependency-check-maven:11.1.1:check -DnvdApiKey=YOUR_KEY
```

## Known limitation — exclaves

The mledoze dataset does not distinguish between mainland and exclave
borders. As a result, BFS may return routes that are technically listed
as land-adjacent but not actually traversable on the ground, for example:

- **POL → RUS** via the Kaliningrad exclave — Kaliningrad has no land
  connection to mainland Russia.
- **OMN → YEM** via the Musandam exclave.
- **AZE → TUR** via the Nakhchivan exclave.

The service intentionally follows the dataset verbatim, matching the task
specification ("utilize individual countries border information"). Fixing
this would require either a richer data source or an explicit blacklist of
exclave-only borders.
