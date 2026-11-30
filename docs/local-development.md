# Local development

## Environment and local containers

The learner-reported environment inventory was Java 21.0.2, Maven 3.9.9,
Docker 29.8.2, Docker Compose 5.5.1, and OpenSpec 1.14.0. `docker info`
confirmed a reachable Linux daemon, and `docker run --rm hello-world`
completed successfully. The exact executable paths from `Get-Command` were not
preserved.

Useful Windows PowerShell commands for checking the local tools and Compose
configuration:

```powershell
Get-Command java,mvn,docker,openspec -ErrorAction SilentlyContinue | Select-Object Name,Source
java -version
mvn -version
docker --version
docker compose version
docker info
openspec --version
docker compose config
```

### Maven reactor validation

From the repository root, inspect the Java runtime selected by Maven and
validate the reactor:

```powershell
mvn -version
mvn -N validate
mvn validate
```

`mvn -N validate` validates only the root POM. `mvn validate` traverses the
root project and its declared modules, validating their POMs and parent
relationships. These commands do not compile or run application code. The
root POM sets `java.version` to 21, inherits Spring Boot 3.5.10 dependency and
plugin management, and imports the Spring Cloud 2025.0.1 BOM.

### Spring AI ChatClient foundation

The `assistant-service` module is the isolated learning area for Spring AI. It
is independent from Customer and from the public Gateway. The root POM imports
Spring AI `1.1.8` through `spring-ai-bom`; the module declares
`spring-ai-starter-model-ollama` without a local version, `spring-boot-starter-web`
and `spring-boot-starter-test` in test scope. Spring AI 1.1.8 is aligned with the
project's Spring Boot 3.5.x baseline.

The configuration path is intentionally short:

1. `assistant-service/src/main/resources/application.yml` binds the Ollama
   endpoint and model to `OLLAMA_BASE_URL` and `OLLAMA_MODEL`. The model has no
   selected default yet. `ASSISTANT_CHAT_TIMEOUT` configures both Spring Boot
   HTTP client connect and read timeouts (30 seconds by default); those settings
   are used by the `RestClient.Builder` supplied to Spring AI's Ollama client.
   `spring.ai.retry.max-attempts: 1` disables automatic Spring AI retries.
   `ASSISTANT_CHAT_MAX_MESSAGE_LENGTH` defaults to 1,000 characters, and
   `ChatProperties` binds that application-level limit.
2. Spring AI auto-configuration creates the Ollama `ChatModel` and its
   `ChatClient.Builder` from those provider properties.
3. `ChatClientConfiguration` explicitly builds the injectable `ChatClient`
   bean from that auto-configured builder. Building it does not send a prompt or
   call the model.
4. `ChatService.chat` adds the versioned system message and one user message,
   calls the model synchronously through `ChatClient`, and returns its text.
5. `ChatController` exposes that operation only under the `local` and `test`
   profiles. The local profile binds to loopback port `8083`; no Gateway route
   is configured.
6. `ChatErrorHandler` maps provider failures to RFC 9457 `ProblemDetail`
   responses with a stable `code`: unavailable (`503`), timeout (`504`), and
   unusable model response (`502`). The response contains only fixed safe
   details; provider URLs, exception messages and stack traces are not returned.

### Local HTTP contract

`POST /api/v1/chat` is available only with the `local` or `test` profile. The
`local` profile binds the service to `http://127.0.0.1:8083`; this endpoint is
not registered with the Gateway and is not a public route.

The request and successful response are:

```http
POST /api/v1/chat
Content-Type: application/json

{"message":"Say hello"}
```

```http
HTTP/1.1 200 OK
Content-Type: application/json

{"response":"Hello"}
```

### Mocked provider versus real local inference

| | Deterministic tests (`test` profile) | Real local inference (`local` profile) |
|---|---|---|
| Provider | `ChatModel` is replaced by `@MockitoBean`; the configured Ollama endpoint is an intentionally unreachable sentinel. | Spring AI's Ollama `ChatModel` calls the local Ollama API using `OLLAMA_BASE_URL` and `OLLAMA_MODEL`. |
| Result | The mock returns the fixed text `Hello`; tests assert the prompt, one model call, and the exact mocked response. | Generated wording can vary. Check for HTTP 200 and a non-empty `response`, but do not assert or compare exact generated prose. |
| Dependency | The tests require neither Ollama nor a reachable model server. | Ollama must be running and the configured model must be installed. |

Replay the deterministic HTTP contract without Ollama from the repository root:

```powershell
mvn -B -pl assistant-service -am '-Dtest=AssistantServiceApplicationContextTest#localHttpEndpointReturnsTheMockedChatResponse' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

`AssistantServiceApplicationContextTest` also verifies that the `ChatModel`
and `ChatClient` beans are available and captures the system/user messages
passed by `ChatService` in one synchronous mock invocation.
The module still has no tool, MCP client/server, Customer access, persistence,
Gateway route, or security integration. The transitive MCP SDK classes supplied
by Spring AI are not an enabled MCP feature; no MCP starter or server/client
configuration is present.

Illustrative trace of the deterministic test case below (not captured runtime
logs and not a real Ollama inference):

```text
system [v1]: You are a helpful assistant. Respond clearly and concisely.
user: Say hello
model (mock): Hello
service result: Hello
```

`AssistantServiceApplicationContextTest` asserts these prompt parts, the single
model call, and the returned text. This trace contains no tool call or business
data.

From the repository root, replay the module build and inspect its compile-time
dependency graph:

```powershell
mvn -B -pl assistant-service -am test
mvn -B -pl assistant-service dependency:tree -Dscope=compile
```

Expected current result: `BUILD SUCCESS`, including deterministic unit and
context tests in `assistant-service`. Spring AI, Spring Boot 3.5.10 and the
Ollama starter should resolve to version 1.1.8/3.5.10 as managed by the BOMs.

### Run Ollama locally (optional)

The simplest Windows setup for this project is the official native Ollama
installer; Docker is not required. Download and run `OllamaSetup.exe` from
<https://ollama.com/download/windows>. Ollama runs in the background and serves
its local API at `http://127.0.0.1:11434`. After installation, open a new
PowerShell window so the user `PATH` is refreshed.

For this demonstration, the selected model is `qwen3:0.6b` (Q4_K_M, about
522 MB as reported by Ollama). Download and verify it with:

```powershell
ollama --version
Get-Command ollama | Select-Object -ExpandProperty Source
ollama pull qwen3:0.6b
ollama list
ollama show qwen3:0.6b
Invoke-RestMethod -Uri 'http://127.0.0.1:11434/api/tags' |
  Select-Object -ExpandProperty models |
  Select-Object name, size, digest
```

The native installation and a fresh PowerShell session were verified on Windows
11: Ollama CLI `0.40.19`, model `qwen3:0.6b` (about 522 MB, Q4_K_M), and a
reachable `/api/tags` endpoint. This confirms only the Ollama installation and
model availability; a real request through `assistant-service` is verified
separately. The model was downloaded by the developer, not by an automated
build. No credentials or external API keys are needed.

### First real Spring AI request

Start `assistant-service` from the repository root in PowerShell. These
environment variables apply only to that terminal and select the local profile,
the downloaded Ollama model and the configured 30-second HTTP timeout:

```powershell
$env:SPRING_PROFILES_ACTIVE='local'
$env:OLLAMA_MODEL='qwen3:0.6b'
$env:ASSISTANT_CHAT_TIMEOUT='30s'
mvn -pl assistant-service spring-boot:run
```

The local profile binds the service to `127.0.0.1:8083`. In Postman, send
`POST http://127.0.0.1:8083/api/v1/chat` with
`Content-Type: application/json` and a JSON body containing a short test
message. The first real local inference returned HTTP `200` with a non-empty
`response`. The generated response text is intentionally not retained.

The verified runtime configuration was Ollama `0.40.19`, `qwen3:0.6b`
(`Q4_K_M`), Spring AI `1.1.8` and a `30s` HTTP connect/read timeout.
`ollama ps` and `GET http://127.0.0.1:11434/api/ps` confirmed that the model
was loaded for inference on CPU. Maven dependency resolution confirmed both
`spring-ai-starter-model-ollama` and `spring-ai-ollama` at `1.1.8`.

The standard automated path for Spring AI must remain usable without a running
Ollama server.

During CPS-MVN-01, `mvn -N validate` and `mvn validate` both returned
`BUILD SUCCESS`. The shared `mvn -version` result reported Java 21.0.2 from
`C:\SpringBOOT\outils\jdk-21`; the Maven version number was not included in
that result.

### Learning summary: request flow and TD-11 decisions

The 7.1 exchange is synchronous and local. The automated test path replaces the
model with a deterministic mock; the local path uses Spring AI's Ollama model.
Neither path exposes a business tool, Customer data, persistence, or a Gateway
route.

```mermaid
sequenceDiagram
    actor caller as Local caller
    participant controller as ChatController
    participant service as ChatService
    participant client as ChatClient
    participant model as Ollama ChatModel
    caller->>controller: POST /api/v1/chat {message}
    controller->>controller: Validate non-blank, at most 1000 characters
    controller->>service: chat(message)
    service->>client: System prompt v1 + user message
    client->>model: Synchronous call
    model-->>client: Generated text
    client-->>service: ChatResponse
    service-->>controller: Response text
    controller-->>caller: 200 {response}
```

Invalid input returns a controlled 400 before model invocation. Provider
unavailability, timeout, and unusable model output map to 503, 504, and 502
respectively; automatic retries are disabled.

| TD-11 topic | Decision or status for 7.1 |
|---|---|
| Local model and version | Resolved for the local demonstration: Ollama 0.40.19 with `qwen3:0.6b` (Q4_K_M). `OLLAMA_MODEL` selects it at runtime; the application does not hard-code a default. |
| Chat transport | Resolved for this step as Spring AI's Ollama client calling the local Ollama HTTP API. The MCP client/server transport is deferred to global task 7.3. |
| System prompt | Resolved as the versioned `AssistantSystemPrompt` v1; its text is fixed in code and covered by a deterministic test. |
| Timeout and retries | Resolved as 30-second connect/read timeouts and one model attempt (no automatic retry). |
| Automated tests | Resolved with a mocked `ChatModel`, an unreachable test endpoint, and deterministic assertions; Ollama is not needed by the test suite. |
| Tool-call limit | Deferred to global task 7.2: no tool is exposed by this increment, so the permitted number of tool invocations must be decided and tested with Tool Calling. |
| Statistical evaluation and cost metrics | Explicitly deferred; they are not prerequisites for this learning step. |

Tool Calling is a later capability, not part of 7.1. MCP remains a still later
transport step; the transitive Spring AI MCP classes do not enable MCP in this
application.

### Checklist for global backlog task 7.2

The next assistant increment is [global backlog task 7.2](../openspec/changes/define-implementation-backlog/tasks.md):

- Preserve the current no-tool `POST /api/v1/chat` behavior as a regression
  contract. If a new tool-oriented request/response is needed, decide it
  explicitly rather than silently changing the 7.1 contract.
- Introduce only a deterministic Java tool restricted to test/local use; do not
  connect Customer, add writes, persistence, or expose a Gateway route.
- Reuse `ChatClient` and keep tool registration explicit. Do not add MCP,
  conversation history, or RAG in 7.2.
- Resolve the TD-11 tool-invocation limit before implementation, then test tool
  selection, argument handling, structured result, unknown-tool refusal, and
  absence of writes with a deterministic model double.
- Keep the existing 7.1 tests green; any real Ollama demonstration remains
  separate from the automated suite.

### Run Customer locally

Since CPS-DB-01, Customer runs Flyway during startup and requires PostgreSQL.
Start the Compose database and check its health before starting Customer from
the host:

```powershell
docker compose up -d postgres
docker compose ps postgres
mvn -pl customer-service spring-boot:run
```

In a second terminal, check the Actuator health endpoint:

```powershell
Invoke-WebRequest http://localhost:8082/actuator/health
```

The expected response is HTTP 200 with JSON `{"status":"UP"}`. Stop the
application with `Ctrl+C` in the Maven terminal. The local profile connects
to `localhost:5432`; the Customer container uses the Compose DNS name
`postgres:5432`. If startup reports that port 8082 is already in use, inspect the listener with
`Get-NetTCPConnection -LocalPort 8082` before taking any action.

Before the datasource was introduced in CPS-APP-01, the context test returned
`BUILD SUCCESS`; startup reported
`Started CustomerServiceApplication in 1.536 seconds`; the health request
returned HTTP 200 and `{"status":"UP"}`, and the process stopped after
`Ctrl+C`.

### Run the API Gateway

From the repository root, run the module test and start Gateway:

```powershell
mvn -pl api-gateway -am test
mvn -pl api-gateway spring-boot:run
```

The Gateway serves customer routes on port `8080`; its management server has a
separate, non-published port (`8085`). In a second terminal, check the internal
Actuator health endpoint:

```powershell
Invoke-WebRequest http://localhost:8085/actuator/health
```

The expected response is HTTP 200 with JSON `{"status":"UP"}`. Stop the
application with `Ctrl+C` in the Maven terminal. If startup reports that port
8080 or 8085 is already in use, inspect the listener before taking any action.

The Gateway validates JWTs independently using the configured local issuer,
JWKS and audience `customer-service`. In Compose it downloads public signing
keys from `keycloak:8080`, while checking the issuer claim emitted as
`http://localhost:8081/realms/customer-dev`. The Gateway forwards the original
`Authorization: Bearer ...` header to Customer; it neither creates nor trusts
identity/role headers. Customer validates the token again and makes business
authorization decisions.

Only these static routes are configured: `GET` and `POST
/api/v1/customers`, and `GET /api/v1/customers/{id}`. There is no discovery
locator, catch-all route, Account route, or proxied Actuator route. Actuator
health is served on port 8085 for local/container readiness; Compose publishes
only Gateway port 8080 to the host. The exact `/actuator/health` path is
permitted without a token for the internal healthcheck; it is not exposed or
proxied on the public Gateway port. Other requests still require authentication.

`GatewaySecurityAndRoutingTests` signs synthetic JWTs with a test-only RSA key
and serves the matching JWKS from a local HTTP stub. It exercises the real
Gateway decoder and checks 401 for missing/invalid tokens, issuer, expiration,
validity-time, and audience failures; it also checks the configured Customer
routes, unchanged bearer forwarding, forged identity headers, and no route to
Actuator or Account. The automated command returned `BUILD SUCCESS` with six
tests and no failures, errors, or skips. This does not replace the manual
Compose check below, nor does it contact Keycloak.

To check the public entry point with the real local services, first inspect
their state:

```powershell
docker compose ps
```

If any required service is not running/healthy, start them without removing
their named volumes:

```powershell
docker compose up -d --build postgres keycloak customer-service api-gateway
```

Then call the protected Customer collection without a token:

```powershell
try {
    $response = Invoke-WebRequest http://localhost:8080/api/v1/customers -ErrorAction Stop
    [int]$response.StatusCode
}
catch {
    if ($null -ne $_.Exception.Response) {
        [int]$_.Exception.Response.StatusCode
    }
    else {
        throw
    }
}
```

Expected result is `401`, even if Customer's business endpoint is not yet
implemented: Gateway rejects the request before routing. A `404` instead
requires checking the running Gateway image, exact path and Gateway logs; do
not weaken authentication to mask it. Do not attach a token or print secrets
for this unauthenticated check. A successful no-token request is not expected
to return 200.

### Run Customer model and service unit tests

From the repository root, run the focused tests without starting PostgreSQL or
a Spring application context:

```powershell
mvn -pl customer-service "-Dtest=*Customer*Test" test
```

`CustomerApplicationServiceTest` mocks `CustomerRepository` and uses a fixed
`Clock` to verify name/email normalization and the service timestamp. The
learner reported `BUILD SUCCESS` with three tests run and no failures, errors,
or skips. This proves unit behavior only; it does not exercise JPA persistence
or the PostgreSQL UUID generator.

### Test Customer RFC 9457 error responses

From the repository root, run the Customer unit and MVC-slice tests:

```powershell
mvn -pl customer-service -am test
```

`RestProblemExceptionHandlerTest` uses `@WebMvcTest` and a test-only
`ProblemProbeController`; no production endpoint, PostgreSQL, or Docker is
needed. It checks the strict `application/problem+json` shape, safe 400 and
500 details, optional field errors, and correlation-ID handling. A valid
`X-Correlation-ID` UUID is reused; an invalid value is replaced. The same
identifier appears in the response body and response header. During CPS-API-01,
the command returned `BUILD SUCCESS`: five tests ran with no failures, errors,
or skips.

### Build and run the applications with Docker Compose

From the repository root, validate the Compose file, build both images and
start the two applications:

```powershell
docker compose config
docker compose up -d --build customer-service api-gateway
docker compose ps
docker compose logs --tail 50 customer-service api-gateway
```

The Dockerfiles use the repository root as the build context so Maven can read
the parent POM and both module POMs. Each is a multi-stage build: Maven builds
the selected application with Java 21, then a Java 21 JRE image runs only its
executable JAR as a non-root UID. `.dockerignore` excludes local `.env` files,
Git metadata and Maven `target` directories from the context.

Compose's default network provides DNS names matching the service names.
Customer listens on container port 8082 and is not published on the host;
Gateway listens on container port 8080 and is published only on
`127.0.0.1:8080`. The Compose healthchecks call each container's own Actuator
health endpoint with Alpine's `wget`. Since CPS-DB-01, Customer receives its
JDBC URL and credentials from PostgreSQL Compose variables and waits for
PostgreSQL's `healthy` state. Gateway still has no PostgreSQL or Keycloak
startup dependency. The application containers have not been rebuilt or
restarted under this new datasource configuration as part of CPS-DB-01.

Wait for `healthy` in `docker compose ps`; `Up` alone means only that the
container process is running. The current images are built from these Docker
contexts and can be stopped with `docker compose stop customer-service
api-gateway`.

During CPS-APP-03, the learner reported that `docker compose config` displayed
the resolved configuration without error and that `docker compose up -d
--build customer-service api-gateway` started the images. `docker compose ps`
showed both applications `Up (healthy)`, Customer with only `8082/tcp`, and
Gateway published as `127.0.0.1:8080->8080/tcp`; the logs showed `Started` for
both applications.

### Verify Flyway migrations

The default Maven verification compiles and packages Customer. The opt-in
integration profiles below run PostgreSQL checks:

```powershell
mvn -pl customer-service -am verify
docker compose up -d postgres
docker compose ps postgres
mvn -pl customer-service -am -Pflyway-compose-postgres verify
mvn -pl customer-service -am -Pflyway-testcontainers verify
```

`flyway-compose-postgres` connects from the host to the Compose-published
PostgreSQL endpoint. It runs two integration tests in the shared `customer_db`:
the test-only `SELECT 1` migration in `cps_flyway_probe`, and the business
migrations in the dedicated schema
`cps_customer_schema`. Neither schema is an isolated database. The schemas
and their `flyway_schema_history` tables persist after the tests; the Customer
test inserts are rolled back by their test transactions and it never resets
or drops the database.

The Customer table can be inspected in DBeaver under
`customer_db > Schemas > cps_customer_schema > Tables > customer`. To inspect
its columns or contents with SQL:

```sql
SELECT column_name, data_type
FROM information_schema.columns
WHERE table_schema = 'cps_customer_schema' AND table_name = 'customer'
ORDER BY ordinal_position;

SELECT * FROM cps_customer_schema.customer;
```

The integration test checks the successful Flyway history row, the five
columns and unique email index, successful insertion and generated UUID, and
rejection of duplicate `sub`, case/space-equivalent email, and blank or
overlong names. Test rows do not remain after each test; the schema, table and
migration history do.

`flyway-testcontainers` starts a disposable PostgreSQL 17 container, checks
that Flyway records version `1`, and exercises an invalid migration in a
separate schema to confirm startup fails with a Flyway cause. The container is
removed after the test and the Compose database is not used. The main
`src/main/resources/db/migration` location contains the business migrations
`V1__create_customer.sql` and `V2__create_customer_idempotency.sql`; the proof and invalid scripts remain under
`src/test/resources`.

During CPS-DB-01, the default `verify` returned `BUILD SUCCESS` for compilation
and packaging; Compose reported PostgreSQL `healthy`; both integration
profiles returned `BUILD SUCCESS`. During CPS-DB-02, the learner reported
`BUILD SUCCESS` for
`mvn -pl customer-service -am -Pflyway-compose-postgres verify`. The profile
uses the shared database's two dedicated test schemas; CPS-TEST-02 will
revalidate the Customer constraints against disposable PostgreSQL.

Docker CLI and Docker daemon checks are different: `docker --version` reports
the client, while `docker info` must be able to contact the server/daemon.
`docker compose config` resolves the Compose configuration; it does not start
containers.

The current Compose file defines PostgreSQL and Keycloak. Start or inspect just
those services with:

```powershell
docker compose up -d postgres keycloak
docker compose ps postgres keycloak
docker compose logs --tail 50 postgres
docker compose logs --tail 80 keycloak
```

PostgreSQL health and connection readiness can be checked with:

```powershell
docker compose exec -T postgres pg_isready -U customer_app -d customer_db
docker compose ps postgres
```

Use the database and username configured in the local environment if `.env`
overrides the Compose defaults. For DBeaver on the host, connect to
`127.0.0.1:5432` and use the configured database/user. Application containers
must use `postgres:5432`, not `localhost:5432`. The host port is bound only to
loopback. Never commit `.env` or share its password.

### Repeatable PostgreSQL persistence check

The following procedure uses only the dedicated test table and row. It resets
that one probe row so a repeated run can demonstrate a new insertion; it does
not delete application data or volumes.

```powershell
docker compose exec -T postgres psql -U customer_app -d customer_db -c "CREATE TABLE IF NOT EXISTS persistence_probe (id integer PRIMARY KEY); DELETE FROM persistence_probe WHERE id = 2; INSERT INTO persistence_probe (id) VALUES (2);"
docker compose restart postgres
docker compose ps postgres
docker compose exec -T postgres psql -U customer_app -d customer_db -c "SELECT id FROM persistence_probe WHERE id = 2;"
```

The expected evidence is that the service returns to `healthy` and the final
query returns row `2`. Do not use `docker compose down -v`: that removes named
volumes and invalidates a persistence check.

## Keycloak and OIDC

The local Keycloak realm is `customer-dev`. Its issuer is:

```text
http://localhost:8081/realms/customer-dev
```

The OpenID Connect discovery document is available at:

```text
http://localhost:8081/realms/customer-dev/.well-known/openid-configuration
```

Endpoints verified from the discovery document:

| Endpoint | URL |
|---|---|
| Authorization | `http://localhost:8081/realms/customer-dev/protocol/openid-connect/auth` |
| Token | `http://localhost:8081/realms/customer-dev/protocol/openid-connect/token` |
| User info | `http://localhost:8081/realms/customer-dev/protocol/openid-connect/userinfo` |
| JWKS | `http://localhost:8081/realms/customer-dev/protocol/openid-connect/certs` |
| Introspection | `http://localhost:8081/realms/customer-dev/protocol/openid-connect/token/introspect` |
| Logout | `http://localhost:8081/realms/customer-dev/protocol/openid-connect/logout` |

The `customer-local` client is a public OpenID Connect client for local
Authorization Code flow with PKCE S256. Client authentication is disabled; it
has no client secret. Its only valid redirect URI is
`http://127.0.0.1:8765/callback`. Keep this URI exact for the future local PKCE
login script.

## Registration and realm roles

Public self-registration is enabled only in the local `customer-dev` realm.
Newly registered users receive the realm role `CUSTOMER` through the default
roles. The realm role `OPERATOR` is not a default role and must only be assigned
manually by an administrator to a distinct account; it is not offered on the
registration form.

These settings were checked in the Keycloak console:

- `CUSTOMER` and `OPERATOR` exist as realm roles.
- `CUSTOMER` appears under **Realm settings → Default roles**; `OPERATOR` does
  not.
- A public registration form showed no role selector, and a test registration
  received `CUSTOMER` without `OPERATOR`.
- A separate test account received `OPERATOR` as a direct role mapping after
  administrator assignment.
- Public registration is enabled in `customer-dev` and disabled in `master`.

Test accounts and their credentials are intentionally excluded from the realm
import file and this documentation.

The realm import definition is maintained in `infra/keycloak/realm-dev.json`.
It contains the local registration and role defaults but no users, credentials,
or client secrets; it is intended only for local development. `compose.yaml`
contains a read-only mount for Keycloak's startup import. The configuration
after that mount was added was not documented as revalidated with Compose, and
the import itself was not exercised during this manual task. The existing
persistent realm was not overwritten.

To inspect the local Keycloak service and realm discovery from Windows
PowerShell:

```powershell
docker compose up -d keycloak
docker compose ps keycloak
$KeycloakUrl = 'http://localhost:8081'
$Realm = 'customer-dev'
$Oidc = Invoke-RestMethod "$KeycloakUrl/realms/$Realm/.well-known/openid-configuration"
$Oidc | Select-Object issuer,authorization_endpoint,token_endpoint,jwks_uri
```

The expected issuer for this local realm is
`http://localhost:8081/realms/customer-dev`. Realm/client/role configuration
was performed and inspected in the Keycloak console. Do not assume that
`--import-realm` updates an already-existing persistent realm: the import
behavior was not tested here, and the realm/volume must not be deleted merely
to force an import.

## Local OIDC login with PKCE

The diagnostic script `scripts/dev/oidc-pkce-login.ps1` is run with Windows
PowerShell 5.1:

```powershell
powershell.exe -NoProfile -File .\scripts\dev\oidc-pkce-login.ps1 -Issuer "http://localhost:8081/realms/customer-dev" -ClientId "customer-local"
```

The script reads the OIDC discovery document, verifies its issuer, and requires
the discovered authorization and token endpoints to remain on the local
Keycloak host. It generates a cryptographically random PKCE verifier, `state`,
and `nonce`; sends only the S256 challenge to the authorization endpoint; and
opens the system browser. A temporary TCP listener binds exclusively to
`127.0.0.1:8765` and accepts only `GET /callback`. The callback `state` is
checked before the authorization code is used. The code is exchanged in memory
with the original verifier, and the ID token payload is checked for the
expected issuer, audience, authorized party when applicable, and nonce.

The script does **not** validate either token's signature or full lifetime and
claim constraints. Any displayed token claims are decoded locally for this
learning exercise and are not cryptographically trusted. Signature, issuer,
audience, expiry, and authorization enforcement are the Spring Security
Resource Server's responsibility.

The default output displays a limited set of ID-token claims. With
`-ShowAccessTokenClaims` or `-ProbeCustomerService`, it also displays a
sanitized summary of selected access-token claims, never the token itself.
With `-ProbeCustomerService`, the token is sent in memory to a test-only
Customer route. The script does not save or log access tokens, ID tokens,
refresh tokens, the authorization code, the verifier, or credentials. The
callback listener is closed after the response and in cleanup paths. Do not
enable PowerShell transcription during the test, and never share a token,
authorization code, or password.

### Troubleshooting

| Symptom | Check |
|---|---|
| Callback port 8765 cannot be opened | Close the process already listening on `127.0.0.1:8765`; rerun only after the port is free. |
| `invalid_redirect_uri` | Confirm the client has exactly `http://127.0.0.1:8765/callback`, with no wildcard, alternate host, or trailing slash. |
| `unauthorized_client` | Confirm `customer-local` is enabled, public, and has Standard Flow enabled. Keep PKCE S256 required. |
| Token exchange fails / `invalid_grant` | The code may have expired or already been used, or the verifier may not match. Start a new login; never disable PKCE. |
| Issuer mismatch | Compare the `issuer` in the discovery document with `http://localhost:8081/realms/customer-dev`. |
| Discovery fails | Confirm Keycloak is running and the discovery URL is reachable. |
| State or nonce mismatch | The script rejects the response and closes the listener. Restart the flow; do not bypass either check. |
| A role is absent from the output | Check the realm role, the user's effective role mappings/default roles, and the `roles` client scope/protocol mapper. Do not share a JWT. |

The initial interactive PKCE check confirmed the callback and authorization
code exchange, but its ID-token output alone did not establish the access
token's roles or cryptographic validity. A later direct Resource Server probe
below separately verified the real access token. No token or authorization
code is retained in this documentation.

If a realm role is expected but absent from the access-token summary, first
verify the role exists in `customer-dev` and is present in the user's effective
role mapping. Then inspect the `customer-local` client scopes and realm-role
protocol mapper for the access token. Do not copy or share tokens while
diagnosing this.

## Customer Resource Server JWT validation

The Customer creation request and identity validator are prepared separately
from the future production endpoint. They normalize and validate the name,
reject unexpected JSON fields, and require an email and an explicitly verified
email claim from a previously verified JWT. The validation probe in tests is
test-only and does not create a Customer.

The Customer POST controller integrates those validators and requires the
`CUSTOMER` role while rejecting `OPERATOR`, including when both roles are
present. The base configuration disables profile creation, but the `local`
profile enables it for development and manual tests. Since `local` is also
the default profile when none is specified, creation is enabled in that case.
Always choose an explicit non-local profile outside local development and keep
creation disabled there until the complete flow has been validated. Set
`CUSTOMER_PROFILE_CREATION_ENABLED=false` to override the local setting; an
authenticated, authorized request with valid input then receives HTTP 503
`PROFILE_CREATION_DISABLED`.
The response `Location` identifies the new profile.

The authenticated `GET /api/v1/customers` returns only the profile matching
the verified JWT subject for CUSTOMER, or an empty page. OPERATOR can list all
profiles; when both roles are present, OPERATOR permissions apply to reads,
but profile creation remains forbidden. The operator list is ordered by
`createdAt` descending and `id` ascending as a tie-breaker.
`GET /api/v1/customers/{id}` allows CUSTOMER to read their own profile and
OPERATOR to read any existing profile. For CUSTOMER, an absent or another
person's profile returns the same 404 `CUSTOMER_NOT_FOUND` error, apart from
request-specific fields such as `instance` and `correlationId`. An invalid
identifier returns 400 `VALIDATION_FAILED`. Reads do not require a verified
email claim. Page indexes are zero-based, with configurable
`customer.pagination.default-size` (20) and `customer.pagination.max-size`
(100). The response contains `content`, `page`, `size`, `totalElements`, and
`totalPages`; invalid page or size returns 400 with `INVALID_PAGE` or
`INVALID_PAGE_SIZE`. The creation flag does not disable this read.

The first idempotency increment persists a successful response and its SHA-256
request fingerprint together with the Customer in one database transaction.
Its unique key is scoped to the verified subject and operation in this service's
database, and its expiration is seven days after the timestamp recorded just
before the response is inserted, not necessarily seven days after commit.
TD-05 explicitly accepts this reference point. The exact JSON
response, status and Location are stored; bearer tokens are not. An enabled
test request must include a non-blank `Idempotency-Key` of at most 255
characters. Sequential retries replay the saved response for an identical
effective request, or return 409 `IDEMPOTENCY_KEY_REUSED` for different
content. An expired key may be reused, but the existing Customer uniqueness
constraints still apply. If the new creation fails, the expired record's
removal rolls back. Concurrent requests use a PostgreSQL transaction-level
advisory lock derived from the actor, operation and key before checking or
creating the result. A waiting request reads the committed result under
READ COMMITTED; a rollback releases the lock and permits a retry. The full
values still determine the stored result, so a lock hash collision can only
cause unnecessary waiting. Requests must all use the same PostgreSQL database
and lock protocol; keep creation disabled during mixed-version deployments.
Waiting transactions occupy database connections; database lock timeouts and
other failures are not successful replays.
The V2 migration creates a new table when Flyway next starts the updated service,
including on an existing database; it does not delete existing profiles.

Known PostgreSQL uniqueness violations are translated into RFC 9457 responses:
`uk_customer_sub` returns HTTP 409 `CUSTOMER_PROFILE_EXISTS`, and
`uk_customer_email_canonical` returns HTTP 409 `EMAIL_ALREADY_EXISTS`.
Other integrity failures remain sanitized HTTP 500 errors. PostgreSQL JDBC
server-error details are disabled for the application because duplicate-key
details can contain the customer's subject or email; database-server logging
and other logging configurations must also be managed separately.

To run the focused controller/service tests and the isolated PostgreSQL test:

```powershell
mvn -pl customer-service -Pflyway-testcontainers "-Dtest=CustomerControllerTest,CustomerCreationDisabledTest,CustomerApplicationServiceTest" "-Dit.test=CustomerCreationPostgresIT" verify
```

The integration test creates a temporary PostgreSQL container, applies the
real migration, enables creation only in its test context, and checks a 201,
both 409 cases, unchanged stored data, operator rejection, the persisted
response, sequential replay and conflict, actor scope, the seven-day expiry
boundary, and rollback of both inserts after a simulated failure. Concurrent
tests use separate database connections and observe PostgreSQL lock waiters:
they cover exact replay, conflicting content, rollback, actor isolation and
expired-key replacement. They run in one application context, not separate
application instances. The suite also checks absence of the tested identity
values from application output. JWT decoding is mocked: this test does not
validate Keycloak or Gateway integration. It requires a working Docker daemon
and may need to download the test images.

For the full isolated Customer integration suite, including a real Keycloak:

```powershell
docker info
mvn -pl customer-service -Pintegration-tests verify
```

The profile runs the regular `*Test` suite and the explicitly selected Failsafe
integration tests. It starts temporary PostgreSQL 17 and Keycloak 26.8.1
containers, verifies the real Customer migrations on a fresh database and an
upgrade from V1 to V2, and exercises uniqueness, pagination and idempotence.
The Keycloak test obtains signed tokens from a disposable test-only realm and
uses the real Customer JWT decoder, including issuer, JWKS and audience checks.
The test realm enables direct grants solely for automated token acquisition;
this does not change the local development realm or its PKCE configuration.
Test accounts and their passwords are fictitious and have no access to the
development environment. Testcontainers requires Docker and may download
images. This suite does not exercise Gateway or a multi-instance deployment.

`customer-service` validates bearer access tokens itself; access through the
Gateway does not replace this check. Its local issuer is
`http://localhost:8081/realms/customer-dev`, its expected audience is
`customer-service`, and it reads signing keys from the realm JWKS endpoint.
The Compose environment uses `http://keycloak:8080/realms/customer-dev/...`
for JWKS network access, while retaining the issuer value contained in tokens.

The development realm export at `infra/keycloak/realm-dev.json` configures a
Keycloak audience protocol mapper that adds the custom audience
`customer-service` to access tokens, not ID tokens. A persistent local realm
is not automatically updated by editing or re-importing that export. For an
existing realm, configure the `customer-local` client's audience mapper with
custom audience `customer-service` and enable **Add to access token**; do not
put the audience only in the ID token. The access token itself must never be
copied into documentation or logs.

Run the Customer tests from the repository root:

```powershell
mvn -pl customer-service -am test
```

`CustomerSecurityConfigurationTest` signs synthetic JWTs with a test-only RSA
key and serves the matching public key through a local JWKS endpoint. The test
exercises the actual Resource Server decoder, signature and claim validators,
role mapping, and 401 behavior without needing Keycloak, PostgreSQL, or the
Gateway. It does not prove that a running Keycloak realm has the required
audience mapper; that realm configuration must be checked separately.

### Direct local Keycloak-to-Customer probe

For a real local check, first start Customer from the repository root with the
opt-in profile:

```powershell
mvn -pl customer-service -Plocal-security-probe test-compile spring-boot:run
```

This profile explicitly adds `target/test-classes` to the local run classpath,
so `/test/security/principal` from `src/test` is available only for this
manual probe. It does not add the controller to the production artifact or
disable Spring Security. The local profile also points Flyway and Hibernate
at the existing `cps_customer_schema`; this avoids starting against the
unmanaged, non-empty `public` schema. That schema setting is for local startup,
not the fix for a missing-route 500.

In a second PowerShell window, run the PKCE login and direct probes:

```powershell
.\scripts\dev\oidc-pkce-login.ps1 -Issuer "http://localhost:8081/realms/customer-dev" -ClientId "customer-local" -ProbeCustomerService
```

The helper checks the discovery issuer, obtains the access token through the
browser-based Authorization Code + PKCE flow, then calls Customer without a
token, with the access token, and with one signature character altered. The
reported local result was HTTP 401, HTTP 200, and HTTP 401 respectively; the
200 response exposed the verified principal's `sub` and `CUSTOMER` authority.
The issuer and access-token audience summary matched the configured values,
including `customer-service`. The token and subject value are intentionally
not recorded here.

The initial HTTP 500 was not a JWT-validation failure: the earlier Customer
run did not have the test-only probe controller on its classpath, so Spring
MVC could not resolve that path after authentication and raised
`NoResourceFoundException`. The explicit Maven profile made the test route
available; no production security rule or JWT validator was weakened.

## Verification de clôture du vertical slice Customer

Le 27 novembre 2026, la clôture du périmètre Customer a été rejouée depuis la
racine avec les commandes suivantes :

```powershell
mvn -B test
mvn -B -pl customer-service -Pintegration-tests verify
mvn -B -pl customer-service -Pflyway-compose-postgres verify
docker compose config
docker compose ps
```

Résultats observés : le reactor a réussi avec 50 tests ; le profil
`integration-tests` a réussi avec 43 tests unitaires/MVC et 21 tests
d’intégration ; le profil `flyway-compose-postgres` a réussi avec 43 tests et
7 tests d’intégration ; PostgreSQL, Customer et Gateway étaient `healthy`, et
Keycloak était actif. Aucun échec, erreur ou test ignoré n’a été observé.

Ces vérifications couvrent les migrations V1/V2, l’idempotence, les conflits,
la pagination, les rôles, les accès croisés, les JWT Keycloak réels, les routes
Gateway et la concurrence PostgreSQL avec plusieurs connexions. Elles ne
prouvent pas encore le déploiement multi-instance : le test concurrent utilise
un seul contexte applicatif. Cette limitation est connue et ne modifie pas les
garanties attendues du vertical slice.

Le parcours Postman/Gateway historique reste documenté dans
`customer-profile-manual-tests.md`. Sa répétition n’est plus requise pour un cas
déjà couvert de façon équivalente par les tests automatisés ; ne jamais inscrire
un résultat manuel sans observation effective.
