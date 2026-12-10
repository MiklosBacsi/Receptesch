# Getting Started & Development Workflow

## Prerequisites

- **JDK 25** (configured via Gradle Java toolchain in `backend/build.gradle.kts`)
- No external database needed — H2 runs embedded and stores data in `backend/data/`.

## Running the Backend

From the `backend/` directory:

```bash
cd backend
./gradlew bootRun
```

To launch with sample Hungarian accounts (`admin`/`admin1234`, `chef`/`chef1234`) and demo DAG recipes pre-loaded:

```bash
cd backend
./gradlew bootRun --args='--spring.profiles.active=dev'
```

The API starts at `http://localhost:8080`.

### Useful Dev URLs
- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **OpenAPI JSON:** `http://localhost:8080/v3/api-docs`
- **H2 Console:** `http://localhost:8080/h2-console`
  - JDBC URL: `jdbc:h2:file:./data/receptesch`
  - Username: `sa`
  - Password: *(empty)*

## Running Tests

```bash
cd backend
./gradlew test
```

Tests run against an isolated in-memory H2 database with full Flyway migrations applied.

## Trying the Session + CSRF Auth Flow via `curl`

```bash
# 1. Fetch CSRF token & save cookies
XSRF=$(curl -s -c cookies.txt -D - http://localhost:8080/api/auth/csrf \
  | grep -i '^X-XSRF-TOKEN:' | awk '{print $2}' | tr -d '\r')

# 2. Register a user (auto-logs in and sets JSESSIONID)
curl -i -b cookies.txt -c cookies.txt \
  -H "Content-Type: application/json" \
  -H "X-XSRF-TOKEN: $XSRF" \
  -d '{"username":"chef","displayName":"Séf","password":"password123","role":"ADMIN"}' \
  http://localhost:8080/api/auth/register

# 3. Verify authenticated session
curl -i -b cookies.txt http://localhost:8080/api/users/me
```

## Development Workflow

1. Follow the blueprint in [specification-improved.md](../specification-improved.md).
2. Add schema changes as new versioned Flyway migrations (`V3__...sql`, never modify already-applied migrations).
3. Verify changes with `./gradlew test` before committing milestone checkpoints.
4. Record decisions and their rationale in [journal.md](../journal.md) and keep `docs/` up to date.
