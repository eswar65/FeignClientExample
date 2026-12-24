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

### Step 1 — Install prerequisites

Install and start [Docker Desktop for Windows](https://www.docker.com/products/docker-desktop/) in Linux container mode.
You need Docker Compose v2 and Java 17+ (to generate the signing keys); Maven is installed inside the build image.
Stop any local Spring Boot application already using port 8998.

```powershell
docker --version
docker compose version
java -version
```

### Step 2 — Get the project

For a new checkout:

```powershell
git clone https://github.com/eswar65/FeignClientExample.git
cd FeignClientExample
```

If you already cloned it, check that your local changes are saved, then update from main:

```powershell
git status
git switch main
git pull --ff-only origin main
```

Docker-related files in the repository root:

```text
FeignClientExample/
├── OrderService/
├── OrderServiceWeb/
├── ProductService/
├── Dockerfile
├── compose.yaml
├── .dockerignore
└── tools/
    ├── GenerateJwtKeys.java
    ├── Setup-Docker.ps1
    └── docker-smoke.py
```

### Step 3 — Generate JWT keys and database credentials

Run this once from the repository root:

```powershell
powershell -ExecutionPolicy Bypass -File tools/Setup-Docker.ps1
```

The setup script reuses existing RSA keys, generates separate H2 database passwords, and creates
the Git-ignored `.env.docker` file. It never overwrites an existing environment file.
Keep the keys and this file private; do not share or commit them.

### Step 4 — Build and start all three services

```powershell
docker compose --env-file .env.docker up -d --build --wait
```

Compose builds the Maven modules in a Java 17 build image, copies each executable JAR into a smaller
Java 17 runtime image, creates the network and persistent H2 named volumes, and starts the services in order.
The runtime runs as a non-root user. Compose waits for each dependency's health check.

```text
Postman / Client
       |
       v
localhost:8998 -> order-service-web:8998 (JWT issuer + H2 user database)
                         |
                         v
                  order-service:8081 (H2 order database)
                         |
                         v
                  product-service:8082 (product catalog)
```

| Service | Container port | Host access | Internal URL |
| --- | --- | --- | --- |
| OrderServiceWeb | 8998 | http://localhost:8998 | http://order-service-web:8998 |
| OrderService | 8081 | Docker network only | http://order-service:8081 |
| ProductService | 8082 | Docker network only | http://product-service:8082 |

Only OrderServiceWeb is published to the host (loopback). The services communicate using Docker service names
instead of localhost. All containers receive the public signing key; only OrderServiceWeb receives the private key.
Secrets are injected via environment variables for local development (visible to Docker administrators); use managed
secrets and TLS for production. Ignored key files, `.env.docker`, and databases are excluded from the build context.

### Step 5 — Verify that all containers are healthy

```powershell
docker compose --env-file .env.docker ps
Invoke-RestMethod http://localhost:8998/actuator/health
```

Or open [http://localhost:8998/actuator/health](http://localhost:8998/actuator/health) in your browser.
Expected response:

```json
{"status":"UP"}
```

### Step 6 — Test the application using Postman

Set the base URL to `http://localhost:8998`. For POST requests, select Body → raw → JSON; the content type is
`application/json`. Use a new username and a locally chosen password (minimum 12 characters).

**Register**

```http
POST http://localhost:8998/users/register
Content-Type: application/json
```

```json
{
  "username": "eswar_demo",
  "password": "EswarDemoPassword123",
  "email": "eswar@example.test"
}
```

Expected: HTTP 201, with the generated user ID, username and email (no password).
A duplicate username returns HTTP 409; choose a new username or log in with the existing account.

**Login**

```http
POST http://localhost:8998/users/login
Content-Type: application/json
```

```json
{
  "username": "eswar_demo",
  "password": "EswarDemoPassword123"
}
```

Expected: HTTP 200, an `accessToken`, token type `Bearer`, and expiry in seconds. Copy just the access token and
set Authorization → Bearer Token in Postman for the remaining requests. Never share an actual access token.

**Create an order**

```http
POST http://localhost:8998/users/orders
Authorization: Bearer <accessToken>
Content-Type: application/json
```

```json
{
  "productId": 101
}
```

Expected: HTTP 201; the response contains the generated order ID, status CREATED and product details.
Product IDs 101 (Laptop) and 102 (Mobile) are available in the catalog.

**Retrieve the user's orders**

```http
GET http://localhost:8998/users/orders/1
Authorization: Bearer <accessToken>
```

Replace 1 with the actual user ID returned by registration. Expected: HTTP 200 with `userId` and the orders
array, including the order created above. Without a valid token the API returns HTTP 401; using another user's
ID returns HTTP 403.

For the equivalent PowerShell workflow see [API walkthrough](#api-walkthrough-powershell) below.
If Python 3 is installed, run the end-to-end smoke test (creates a new random user and order each run):

```powershell
python tools/docker-smoke.py
```

### Step 7 — Manage containers

| Command | Purpose |
| --- | --- |
| `docker ps` | List running containers |
| `docker images` | List built images |
| `docker volume ls` | List persistent volumes |
| `docker network ls` | List Docker networks |
| `docker compose --env-file .env.docker ps` | List services and health |
| `docker compose --env-file .env.docker logs -f` | Follow logs from all services |
| `docker compose --env-file .env.docker logs -f order-service` | Follow OrderService logs |
| `docker compose --env-file .env.docker restart` | Restart services |
| `docker compose --env-file .env.docker down` | Stop services, preserve data |

After changing Java code, rebuild:

```powershell
docker compose --env-file .env.docker up -d --build --wait
```

Keep `.env.docker` and its database passwords alongside the volumes. Deleting it and regenerating passwords
will prevent access to existing H2 files. **Do not run `docker compose down -v` unless you intentionally want
to erase both databases.** If resetting the user database, rotate the signing key pair to invalidate tokens
for recycled IDs.

### Step 8 — Troubleshooting

- **Docker engine unavailable:** start Docker Desktop and wait until it is running in Linux container mode.
- **Port 8998 in use:** stop the existing Java application or container bound to that port.
- **Missing credentials:** run the setup script from the repository root; preserve existing database passwords.
- **Unhealthy container:** inspect `docker compose --env-file .env.docker ps` and its service logs.
- **401 Unauthorized:** log in again and use the unexpired Bearer token.
- **403 Forbidden:** use the authenticated user's own ID.
- **Compose syntax validation:** use `docker compose --env-file .env.docker config --quiet`.
  Do not print the resolved Compose configuration; it includes secret values.

### Verification

GitHub Actions reported success for the [Maven verification](https://github.com/eswar65/FeignClientExample/actions/runs/51485252883)
and the [Docker Compose end-to-end smoke test](https://github.com/eswar65/FeignClientExample/actions/runs/51485253060),
including startup, registration/login, authentication, token relay, creating/retrieving an order and ownership checks.
The Windows-specific setup script still needs verification on your local machine.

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


