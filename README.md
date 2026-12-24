# FeignClientExample — secured Spring Boot microservices

Java 17+, Spring Boot 4.2.1, Spring Cloud 2026.0.1, Spring Security, OpenFeign, JPA and H2.
This is a local learning project, not a production-ready identity provider or commerce system.

## Architecture

```text
Client -> OrderServiceWeb (8998) -> OrderService (8081) -> ProductService (8082)
            users + JWT issuer          orders + JPA        demo product catalog
                     H2                       H2
```

Register and login are public. Login verifies the BCrypt password and issues a 15-minute RS256 token.
Every service validates the token's signature, issuer, audience, expiration and subject; each route requires
an explicit scope. OpenFeign forwards the authenticated bearer token only to the configured downstream service.
The two order APIs enforce per-user ownership. Passwords/hashes and signing keys are never in API responses.
No hardcoded signing key, no unauthenticated H2 console. Health is public with details hidden.

## Run all services with Docker Compose (Windows PowerShell)

Install/start Docker Desktop with Linux containers and ensure **Docker Compose v2** and Java 17+ are available.
Stop locally running applications using port 8998 before starting Compose.

From the repository root, generate the JWT keys and separate persistent H2 database passwords once:

```powershell
powershell -ExecutionPolicy Bypass -File tools/Setup-Docker.ps1
docker compose --env-file .env.docker up -d --build --wait
```

The setup script reuses existing keys and never overwrites `.env.docker`. The build uses a Maven/Java 17 builder
and a smaller Java 17 runtime, running with an unprivileged user. Compose starts ProductService, then OrderService,
then OrderServiceWeb, waiting on each health endpoint.

Only OrderServiceWeb is published to the host, at **http://localhost:8998**. The other services communicate
through Docker service DNS names (`http://product-service:8082` and `http://order-service:8081`).
All containers get the public signing key; only OrderServiceWeb gets the private signing key. This setup injects
secrets through environment variables for local development (visible to Docker administrators); do not use it
unchanged in production. The ignored key files, `.env.docker`, and database files are excluded from the build context.

```powershell
docker compose --env-file .env.docker ps
docker compose --env-file .env.docker logs -f
Invoke-RestMethod http://localhost:8998/actuator/health
```

Use the API walkthrough below to register, log in, create an order and fetch it. Python users can also run
`python tools/docker-smoke.py` for an end-to-end smoke test; it creates a new random test user and order each run.

To rebuild after code changes, run `docker compose --env-file .env.docker up -d --build --wait` again.
To stop all services while preserving the named H2 data volumes:

```powershell
docker compose --env-file .env.docker down
```

Keep `.env.docker` and its database passwords alongside the volumes; deleting it and regenerating passwords will
prevent access to existing H2 files. Do not run `down --volumes` unless you intentionally want to erase both local
databases; if resetting user storage, rotate keys to prevent old tokens authorizing recycled user IDs.
Do not print the resolved Compose configuration because it contains secret values; use `config --quiet` for validation.

## Run locally on Windows (PowerShell)

From the repository root, generate one signing key pair:
```powershell
java tools/GenerateJwtKeys.java
```
The key files are ignored by Git; protect the private key with filesystem permissions. Do not paste the private key
into tickets, logs or source control. Never reuse these local keys in production.

Open three terminals in the repository root. Only the web terminal needs the private key.

**ProductService**
```powershell
$env:JWT_PUBLIC_KEY = (Get-Content keys/jwt-public.b64 -Raw).Trim()
Remove-Item Env:JWT_PRIVATE_KEY -ErrorAction SilentlyContinue
cd ProductService
.\mvnw.cmd spring-boot:run
```

**OrderService**
```powershell
$env:JWT_PUBLIC_KEY = (Get-Content keys/jwt-public.b64 -Raw).Trim()
Remove-Item Env:JWT_PRIVATE_KEY -ErrorAction SilentlyContinue
cd OrderService
.\mvnw.cmd spring-boot:run
```

**OrderServiceWeb**
```powershell
$env:JWT_PUBLIC_KEY = (Get-Content keys/jwt-public.b64 -Raw).Trim()
$env:JWT_PRIVATE_KEY = (Get-Content keys/jwt-private.b64 -Raw).Trim()
cd OrderServiceWeb
.\mvnw.cmd spring-boot:run
```

Services bind to loopback by default; ports and trusted URLs can be overridden via SERVER_PORT, SERVER_ADDRESS,
ORDER_SERVICE_URL and PRODUCT_SERVICE_URL. Each JPA service uses its own file-backed local H2 database in its
working directory (or DB_URL, DB_USERNAME, DB_PASSWORD). To avoid reusing user IDs after resetting the database,
rotate the signing key pair and invalidate all existing tokens if user storage is deleted. Do not share keys
across environments. Set HTTPS for all service links when running outside the local machine.

## API walkthrough (PowerShell)

```powershell
$base = 'http://localhost:8998'
$user = Invoke-RestMethod -Method Post -Uri "$base/users/register" -ContentType 'application/json' -Body (@{
  username='demo_user'; password='choose-a-long-local-password'; email='demo@example.test'
} | ConvertTo-Json)
$login = Invoke-RestMethod -Method Post -Uri "$base/users/login" -ContentType 'application/json' -Body (@{
  username='demo_user'; password='choose-a-long-local-password'
} | ConvertTo-Json)
$headers = @{ Authorization = "Bearer $($login.accessToken)" }

Invoke-RestMethod -Uri "$base/users/$($user.id)" -Headers $headers
Invoke-RestMethod -Method Post -Uri "$base/users/orders" -Headers $headers -ContentType 'application/json' -Body '{"productId":101}'
Invoke-RestMethod -Uri "$base/users/orders/$($user.id)" -Headers $headers
```

Use a unique username on first registration; a repeat registration returns 409. Product IDs 101 (Laptop)
and 102 (Mobile) exist in the sample catalog. Orders now have generated IDs and a stored product-price snapshot.
New users have an empty order list until they create an order. Use the authenticated user's ID from registration,
not a hardcoded ID. The old GET /orders/{id} now reads an existing order by order ID, instead of returning a fake order.

| Method | Path | Service | Access |
| --- | --- | --- | --- |
| POST | /users/register | Web | Public, validated |
| POST | /users/login | Web | Public, password checked |
| GET | /users/{id} | Web | Self only |
| POST | /users/orders | Web | Authenticated user |
| GET | /users/orders/{userId} | Web | Self only |
| POST | /orders | Order | Authenticated user |
| GET | /orders/user/{userId} | Order | Self only |
| GET | /orders/{orderId} | Order | Owner only (404 otherwise) |
| GET | /products/{id} | Product | Authenticated, products:read |
| GET | /actuator/health | All | Public, no details |

Expect HTTP 401 for invalid credentials/token, 403 for another user's data or insufficient scope,
404 for unknown resources, 409 for duplicate registrations, 400 for invalid input,
503 for downstream connection/read timeout and 502 for other failed downstream responses.
Feign connect/read timeouts are 2s/5s; no automatic retries on writes.

## Build and tests

Run `mvn -B verify` from the root using Java 17+ and Maven, or `mvnw.cmd clean test` in each module.
Tests generate temporary RSA keys and use isolated in-memory H2 and local HTTP stubs, so no external service
or production credentials are required. The tests check authentication, bad passwords, invalid tokens,
claim/scope checks, ownership and token relay. CI runs the same Maven reactor.

## Before production

- Use a dedicated OAuth2/OIDC identity provider (Keycloak, Cognito, etc.), managed signing keys/JWKS and key rotation.
  This sample login is custom JWT authentication, not a complete OAuth2 authorization server.
- Store credentials and keys in a secret manager, use TLS/mTLS and private networking/service-specific token audiences.
- Add gateway login rate limits, abuse protection, email verification/password reset and a token revocation strategy.
- Use PostgreSQL/MySQL with Flyway migrations, backups, secure DB credentials, pagination and retention policies.
- Add distributed tracing, metrics, dependency/CVE scanning, load tests, a circuit breaker and idempotency keys for order creation.
  A failed client call must not be blindly retried because an order may have been committed.
- Rotate any previous JWT secret committed in repository history if it was ever used outside this demo.
  Removing it from current files does not erase the history.


