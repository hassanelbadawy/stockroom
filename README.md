# Stockroom

A small inventory service: a product catalogue, a current stock level per product, and an append-only ledger of every movement of stock. Built with Java 21 and Spring Boot 3, PostgreSQL, Flyway, JWT authentication and a documented HTTP API.

It is deliberately small. The point is that every line can be explained: no hidden frameworks, no clever abstractions, no code that only works because a generator wrote it.

```
POST /api/v1/auth/register      create an account, get a token
POST /api/v1/auth/login         exchange email and password for a token
GET  /api/v1/products           search the catalogue, paged
POST /api/v1/products           add a product (stock starts at 0)
GET  /api/v1/stock/{sku}        current level
POST /api/v1/stock/{sku}/movements   receive or issue stock
POST /api/v1/stock/{sku}/stocktake   record a physical count
GET  /api/v1/stock/low-stock    products at or below their reorder level
```

## Stack

| Piece | Version | Why it is here |
| --- | --- | --- |
| Java | 21 | Records, switch expressions, text blocks |
| Spring Boot | 3.3 | Web, validation, security, data |
| Spring Data JPA / Hibernate | 6.5 | Persistence, optimistic and pessimistic locking |
| PostgreSQL | 16 | Real database, real constraints, `FOR UPDATE` |
| Flyway | 10 | Versioned schema, no `ddl-auto: update` |
| jjwt | 0.12 | HS256 tokens |
| springdoc-openapi | 2.6 | OpenAPI document and Swagger UI |
| JUnit 5, Mockito, MockMvc, Testcontainers | | Unit, slice and end-to-end tests |

## Quick start

Requires Java 21 and Docker (for the database).

```bash
docker compose up -d db                  # PostgreSQL 16 on localhost:5432
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

The `dev` profile loads two demo accounts and four products with opening stock:

| Email | Password | Role |
| --- | --- | --- |
| admin@stockroom.local | Admin123! | ADMIN |
| staff@stockroom.local | Staff123! | STAFF |

Then open:

- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI JSON: <http://localhost:8080/v3/api-docs>
- Health: <http://localhost:8080/actuator/health>

Without the `dev` profile the database starts empty: register the first account yourself, then log in.

## A walk through the API

```bash
# 1. Get a token
TOKEN=$(curl -s -X POST localhost:8080/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"admin@stockroom.local","password":"Admin123!"}' | jq -r .token)

# 2. Add a product; its stock level is created at 0 in the same transaction
curl -s -X POST localhost:8080/api/v1/products \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"sku":"lamp-01","name":"Desk lamp","unitPrice":19.99,"reorderLevel":4}'

# 3. Receive 9 from a supplier
curl -s -X POST localhost:8080/api/v1/stock/LAMP-01/movements \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"type":"RECEIPT","quantity":9,"reference":"PO-1042"}'

# 4. Issue 3 to a customer
curl -s -X POST localhost:8080/api/v1/stock/LAMP-01/movements \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"type":"ISSUE","quantity":3}'

# 5. Try to issue more than exists -> 409 with a readable reason
curl -s -X POST localhost:8080/api/v1/stock/LAMP-01/movements \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"type":"ISSUE","quantity":99}'

# 6. What is below its reorder level
curl -s localhost:8080/api/v1/stock/low-stock -H "Authorization: Bearer $TOKEN"
```

Errors come back as RFC 9457 problem details, so every failure has the same shape:

```json
{
  "type": "about:blank",
  "title": "Validation failed",
  "status": 400,
  "detail": "One or more fields are invalid.",
  "instance": "/api/v1/products",
  "errors": { "unitPrice": "must be greater than or equal to 0.00" },
  "path": "/api/v1/products"
}
```

## Data model

```
app_user        id, email (unique), password_hash, display_name, role, enabled, created_at
product         id, sku (unique), name, description, unit_price, reorder_level, active, version, timestamps
stock_level     product_id (PK, FK), quantity, updated_at          -- CHECK quantity >= 0
stock_movement  id, product_id (FK), type, delta, resulting_quantity, note, reference, created_by, created_at
```

Three decisions worth knowing:

**The level is stored, and it is also derivable.** `stock_level.quantity` is the fast answer; `stock_movement` is the history that produced it. Replaying the ledger gives the same number, which is how you would repair a level after a bad manual update. Keeping both means reads are a single row lookup instead of an aggregate over the ledger.

**The stock row is separate from the product row.** Stock changes constantly and under a lock; product details change rarely. Splitting them keeps the row being locked small and stops stock traffic from touching catalogue data.

**The database enforces the rules the service also enforces.** `CHECK (quantity >= 0)`, unique indexes on `sku` and `email`, and a `CHECK` on the movement type. The service gives the good error message; the constraints are what stop a bug or a manual `UPDATE` from leaving the data wrong.

## Decisions and trade-offs

**Pessimistic locking for stock, optimistic for products.** `StockService` takes `SELECT ... FOR UPDATE` on the level row (`StockLevelRepository.lockByProductId`). Two people issuing the last five units at the same time queue up, and the second one gets a clean 409 instead of both reading 5 and writing 2. Product edits use `@Version` instead: they are rare, they are human-paced, and an optimistic conflict there is better than holding a lock.

**Stateless JWT instead of server sessions.** Every request carries the token; nothing is stored server-side, so the service scales horizontally without sticky sessions or a shared session store. The cost is real and worth saying out loud: a token cannot be revoked before it expires, so the TTL is one hour and there is no refresh token yet. A session table would fix revocation and add a database read to every request.

**Flyway owns the schema; Hibernate validates it.** `ddl-auto: validate` means a mismatch between an entity and the database fails at startup instead of being silently altered. Migrations are append-only and reviewed like code.

**DTOs are records, separate from entities.** Entities are JPA's business; the JSON contract is the API's. That keeps lazy-loading accidents out of responses and lets validation live on the input shape (`ProductRequest`) rather than on the table.

**Errors are problem details.** `@RestControllerAdvice` handles everything the controllers throw, and two small writers in `SecurityConfig` cover the failures that happen before a controller runs (401 and 403), so the shape is consistent everywhere.

**Soft delete.** `DELETE /api/v1/products/{id}` sets `active = false` and requires ADMIN. History and stock rows stay, stock movements on inactive products are refused, and the low-stock report ignores them.

**Tests are split by cost.** Unit tests for the stock rules (no Spring), `@WebMvcTest` slices for the HTTP layer and the real security chain, and one end-to-end test against PostgreSQL in Docker. `mvn test` runs the fast ones; `mvn verify` runs everything.

**Deliberately out of scope:** multiple warehouses, reservations, purchase orders, refresh tokens and token revocation, idempotency keys on movements, event publishing, rate limiting. Each is a real feature, and adding them here would make the code harder to explain, not more impressive. They are listed under "next" below so the boundary is explicit.

## Testing

```bash
./mvnw test        # unit + slice tests, no Docker needed (13 tests)
./mvnw verify      # adds the Testcontainers integration test against PostgreSQL
```

The integration test needs a Docker daemon. Where there is none it is reported as
skipped, not failed, so the build stays green and the report says why it did not
run. CI prints `docker info` before the build so the two cases are easy to tell
apart in the log.

| Test | What it proves |
| --- | --- |
| `StockServiceTest` | Receipts add, issues beyond the level are refused, stocktakes set the counted value, inactive products cannot move |
| `ProductControllerTest` | No token gives 401 with the problem-detail body, validation errors name the field, create returns 201 and a `Location`, STAFF cannot delete |
| `AuthControllerTest` | Registration returns a token, invalid email and short password are rejected, login is public |
| `StockroomApiIT` | The whole flow against PostgreSQL: Flyway migrations, Hibernate mapping, JWT filter, the 409 on over-issue, the low-stock report and ledger ordering |

## Configuration

| Variable | Default | Notes |
| --- | --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/stockroom` | |
| `DB_USERNAME` / `DB_PASSWORD` | `stockroom` / `stockroom` | |
| `JWT_SECRET` | a dev-only value | Must be at least 32 bytes; the app refuses to start otherwise |
| `JWT_TTL` | `PT1H` | ISO-8601 duration |
| `PORT` | `8080` | |
| `SPRING_PROFILES_ACTIVE` | none | `dev` adds demo accounts and products |

## Layout

```
src/main/java/com/hassanelbadawy/stockroom
├── auth/          accounts, registration, login, UserDetails
├── product/       catalogue entity, service, controller, DTOs
├── stock/         level and ledger entities, stock rules, controller
├── security/      JWT issuing and the request filter
├── config/        security chain, OpenAPI, dev demo data, JWT properties
└── common/        problem-detail handler, page envelope, exceptions
src/main/resources/db/migration   Flyway migrations
src/test/java                     unit, slice and integration tests
.github/workflows/ci.yml          build and test on every push
```

## Next, if this grew up

Refresh tokens and a revocation list; idempotency keys so a retried delivery does not double-count; multiple warehouses (a `location_id` on the level and the movement); reservations that hold stock for an order before it ships; publishing `StockLevelChanged` events for a notification service; Micrometer metrics on movements per minute.

## Pushing this to GitHub

The repository already has a commit history. Create an empty repository on GitHub (no README, no .gitignore), then from inside this folder:

```bash
git remote add origin https://github.com/hassanelbadawy/stockroom.git
git push -u origin main
```

Rename the repository if you prefer something else, and adjust the URL. The commits are authored with your GitHub noreply address; if your account uses the newer `ID+username@users.noreply.github.com` form, set `git config user.email` to yours and run `git rebase --root --exec 'git commit --amend --no-edit --reset-author'` before pushing so the commits link to your profile.

A plain-language walkthrough of every layer, with the .NET equivalents, is in [docs/EXPLAINER.md](docs/EXPLAINER.md).
