# How Stockroom works, layer by layer

This is the companion to the README. The README says what the project is and how to run it. This says why it is built the way it is, in plain language, for someone who has written the same kinds of code in C# and ASP.NET Core and is reading Java and Spring for the first time.

Read it with the code open next to it. Every claim here points at a file.

## 1. What the service does

A warehouse keeps products on shelves. The service answers three questions and records two kinds of events.

Questions: what products exist, how many of each are on the shelf right now, and which ones are running low.

Events: stock arrived (a receipt), and stock left (an issue). Every event writes a row to a ledger with the change and the number that resulted from it. There is also a stocktake: someone counted the shelf and the number is what they found, so the service records the difference between the count and the system.

Nothing else. No orders, no customers, no money changing hands. The interesting part is not the feature list, it is that stock cannot go negative, two people cannot lose each other's updates, and every number has a history.

## 2. One request, end to end

Follow `POST /api/v1/stock/LAMP-01/movements` with `{"type":"ISSUE","quantity":3}` from a logged-in user.

1. **Tomcat** accepts the connection. Spring Boot starts an embedded server, so there is no separate container or IIS.
2. **`JwtAuthenticationFilter`** (`security/JwtAuthenticationFilter.java`) reads the `Authorization` header, verifies the signature and expiry with `JwtService`, and puts the caller's email and role into the security context. It never queries the database. If the token is missing or bad, it leaves the request unauthenticated and carries on.
3. **Spring Security** checks the rules in `config/SecurityConfig.java`. This path is not public, so an unauthenticated request stops here with a 401 written by `SecurityErrorWriters`.
4. **`StockController.record`** (`stock/StockController.java`) maps the path variable and the JSON body. `@Valid` runs the bean-validation rules on `MovementRequest` before the method body runs. A violation becomes a 400 from `GlobalExceptionHandler` with the offending field named.
5. **`StockService.recordMovement`** (`stock/StockService.java`) opens a transaction. It loads the product by SKU, then loads the stock row with `SELECT ... FOR UPDATE`, which locks that row until the transaction ends. It computes the signed delta (`-3` for an issue), refuses if the result would be negative, applies the change, and writes the ledger row.
6. **Hibernate** turns those changes into SQL at commit time: one `UPDATE stock_level`, one `INSERT INTO stock_movement`. The `CHECK (quantity >= 0)` constraint in the database is a second opinion on the same rule.
7. The response is built from the saved `StockMovement` by `MovementResponse.from`, a record, so the JSON shape is exactly the record's fields.

If anything throws, the transaction rolls back, nothing is written, and the exception is turned into a problem-detail response. A conflict (409) means "your request was valid, the data says no".

## 3. The layers, and why each one exists

| Layer | Files | Job | What breaks without it |
| --- | --- | --- | --- |
| Controller | `product/ProductController.java`, `stock/StockController.java`, `auth/AuthController.java` | HTTP in, HTTP out. Path, query, body, status codes. | Business rules leak into HTTP code and cannot be tested without a server. |
| DTOs (records) | `*/dto/*.java` | The API contract: what a caller may send, what they get back. | Entities get serialised directly, lazy fields explode, and every schema change becomes an API change. |
| Service | `product/ProductService.java`, `stock/StockService.java`, `auth/AuthService.java` | Transactions, business rules, locking, mapping. | Rules end up duplicated between controllers, or enforced only in the database. |
| Repository | `*Repository.java` | Queries. Spring Data writes the simple ones from the method name; the two that matter (`lockByProductId`, `findAtOrBelowReorderLevel`) are written out as JPQL. | Query logic hides in the service and cannot be reused or tested in isolation. |
| Entity | `product/Product.java`, `stock/StockLevel.java`, `stock/StockMovement.java`, `auth/User.java` | The mapping to tables, and the smallest set of behaviours that belong to the data (`apply`, `deactivate`). | Anaemic data plus setters everywhere; invariants have nowhere to live. |
| Migration | `resources/db/migration/V1...sql`, `V2...sql` | The schema, versioned and reviewed. | Hibernate invents the schema and nobody can say what production looks like. |
| Exception handling | `common/GlobalExceptionHandler.java` | One error shape for the whole API. | Every endpoint invents its own error JSON. |

## 4. Coming from .NET: the same ideas, different names

| ASP.NET Core / C# | Spring Boot / Java | Note |
| --- | --- | --- |
| `[ApiController]` + action methods | `@RestController` + `@GetMapping` etc. | Same model, attributes instead of `[HttpGet]`. |
| `ModelState.IsValid` | `@Valid` + `jakarta.validation` | The annotations (`@NotBlank`, `@Min`) are the standard Bean Validation ones, not Spring-specific. |
| `builder.Services.AddScoped<T>()` | `@Service`, `@Component`, `@Repository` on the class | Spring scans and registers; you rarely register by hand. `@Bean` in a `@Configuration` class is the manual version. |
| Constructor injection | Constructor injection | Identical idea. No `[FromServices]` needed. |
| `appsettings.json` + `IConfiguration` | `application.yml` + `@ConfigurationProperties` | `JwtProperties` is the typed-settings class, and it validates itself in its constructor. |
| Middleware pipeline | Filter chain + `HandlerInterceptor` | `JwtAuthenticationFilter` is a filter, so it runs before MVC. |
| `[Authorize]`, policies, roles | `SecurityFilterChain`, `hasRole`, `@PreAuthorize` | `hasRole("ADMIN")` expects the authority `ROLE_ADMIN`, which is why the filter prefixes the claim. |
| EF Core `DbContext`, `DbSet<T>` | `EntityManager` behind `JpaRepository<T, ID>` | No context class of your own; Spring Data gives you the repository. |
| LINQ `IQueryable` | JPQL or Criteria API | `Specification` in `ProductService` is the Criteria API, the equivalent of composing `IQueryable` expressions. |
| `SaveChangesAsync` | transaction commit at the end of a `@Transactional` method | There is no explicit save for updates: dirty checking writes them. `save()` is only needed for new rows. |
| `IDbContextTransaction`, `SELECT ... FOR UPDATE` | `@Transactional` + `@Lock(PESSIMISTIC_WRITE)` | `lockByProductId` is the `FOR UPDATE`. |
| `[Timestamp]` / rowversion | `@Version` | Optimistic concurrency; Hibernate adds `version = ?` to the `UPDATE`. |
| Fluent API + migrations | Flyway SQL files | Same idea, SQL instead of a DSL. `ddl-auto: validate` is the `--no-build` check. |
| xUnit + `WebApplicationFactory` | JUnit 5 + `@WebMvcTest` / `@SpringBootTest` | MockMvc is the in-process HTTP client. |
| Testcontainers for .NET | Testcontainers for Java | Same project, same idea, same image. |

## 5. The decisions, and what I rejected

**A stored level next to the ledger.** The alternative is to compute quantity as `SUM(delta)` over the movements every time. That is always correct and never stale, but every read becomes an aggregate over a table that only grows, and every write has to serialise against concurrent inserts anyway. Storing the level makes reads a primary-key lookup; the ledger stays as the audit trail and the way to rebuild the level.

**A separate `stock_level` table rather than a `quantity` column on `product`.** A column would be simpler. But the quantity row is locked on every movement, and product rows are edited by people. Splitting them keeps the lock on a two-column row and keeps catalogue edits from waiting behind stock traffic.

**`SELECT ... FOR UPDATE` rather than optimistic retries.** Optimistic locking would mean: read, compute, `UPDATE ... WHERE version = ?`, and on a conflict retry the whole thing. Under a burst of issues on the same product that turns into a retry storm in the service. A short pessimistic lock makes the second caller wait a few milliseconds and then get a correct answer. Product edits go the other way (`@Version`) because they are rare and human-paced. The split is the point: pick the mechanism per access pattern, not per project.

**JWT rather than a session.** Stateless means no shared session store and no sticky routing. The price is that revocation is impossible before expiry, so the TTL is short and there is no refresh token. That is a real limitation, not a hidden one; a `token_version` column on the user or a small deny-list table are the two usual fixes.

**Validation in two places on purpose.** Bean validation on the request record gives a fast 400 with a field name. The `CHECK` constraint in PostgreSQL gives the same guarantee when a bug, a script, or a future endpoint forgets. The first is for the caller; the second is for the data.

**Soft delete.** `DELETE` deactivates. Rows that stock movements point at cannot disappear without either breaking the foreign key or cascading history away. Deactivation keeps history readable, and the stock service refuses movements on inactive products so nothing lands on a retired SKU.

**A page envelope instead of returning Spring's `Page`.** Serialising `Page` directly ties the JSON to Spring's internals and changes between versions. `PageResponse` is five fields I control.

**Not using `@Transactional` on controllers, and not putting entities in responses.** Both are shortcuts that work in a demo and cause the classic `LazyInitializationException` or a silent N+1 in a real service. Keeping the transaction in the service and mapping to records in the service is the boring correct version.

## 6. The tests, and what each one is for

`StockServiceTest` runs without Spring at all: mocked repositories, real service. It is the fastest place to pin business rules (an issue beyond the level throws, a stocktake computes the difference, an inactive product cannot move).

`ProductControllerTest` and `AuthControllerTest` are slices: only the web layer and the real security chain start, with the service mocked. They prove the things that only exist at the HTTP boundary: 401 without a token, the field names in a validation error, the `Location` header on create, and that STAFF cannot delete.

`StockroomApiIT` is the one that would catch a broken migration, a wrong column mapping, or a JWT filter that silently lets everything through. It starts PostgreSQL in Docker, runs Flyway against it, and drives the API with real HTTP: register, create, receive, issue, over-issue, stocktake, low stock, ledger order, duplicate SKU, forbidden delete.

The split exists because the failures are different. A unit test cannot tell you the schema is wrong. An end-to-end test is too slow and too blunt to pin down five business rules.

## 7. What to read to defend it

Per layer, in the order you would explain the project:

**HTTP and controllers**
- Spring Framework reference, Web MVC: <https://docs.spring.io/spring-framework/reference/web/webmvc.html>
- Spring Boot reference, "Developing with Spring Boot": <https://docs.spring.io/spring-boot/reference/>
- Look for: how `@RestController` maps a method, how `@Valid` is triggered, why `ResponseEntity` exists.

**Validation and errors**
- Bean Validation: <https://jakarta.ee/specifications/bean-validation/3.0/jakarta-bean-validation-spec-3.0.html>
- Spring Framework, "Error Responses" (ProblemDetail): <https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-ann-rest-exceptions.html>

**Persistence**
- Spring Data JPA reference: <https://docs.spring.io/spring-data/jpa/reference/>
- Hibernate User Guide, locking: <https://docs.jboss.org/hibernate/orm/6.5/userguide/html_single/Hibernate_User_Guide.html#locking>
- Look for: dirty checking, `@Version`, `LockModeType.PESSIMISTIC_WRITE`, why `open-in-view` is off here.

**Schema**
- Flyway documentation: <https://documentation.red-gate.com/flyway>
- Look for: versioned vs repeatable migrations, why `ddl-auto` is `validate` in production code.

**Security**
- Spring Security reference, authentication and JWT resource server: <https://docs.spring.io/spring-security/reference/servlet/authentication/index.html>
- jjwt README: <https://github.com/jwtk/jjwt>
- Look for: `SecurityFilterChain`, `hasRole` vs `hasAuthority`, stateless session policy, why the filter runs before `UsernamePasswordAuthenticationFilter`.

**Testing**
- Spring Boot, testing: <https://docs.spring.io/spring-boot/reference/testing/index.html>
- Testcontainers for Java: <https://java.testcontainers.org/>
- Look for: what a slice test loads, `@ServiceConnection`, why the integration test is in failsafe rather than surefire.

**The questions you will actually be asked**
1. *What happens if two people issue the last five units at once?* One takes the row lock, the other waits, then sees the new quantity and gets a 409. See `lockByProductId` and the 409 path in `StockService`.
2. *How do you know the stored level is right?* `SUM(delta)` over `stock_movement` for that product equals `stock_level.quantity`. The ledger is the source of truth.
3. *Why is quantity not a column on product?* Locking and write patterns; explained above.
4. *How would you add a second warehouse?* A `location` table, `location_id` on `stock_level` (composite key with `product_id`) and on `stock_movement`, and the movement endpoint takes a location. The ledger and the rules do not change.
5. *How do you revoke a token?* Today you cannot before it expires; you would add a per-user token version claim or a deny-list keyed by token id, checked in the filter.
6. *Why is `open-in-view` false?* So lazy loading cannot silently happen during JSON serialisation, which hides N+1 queries and ties the session to the response. Mapping to records inside the transaction makes it safe.
7. *What would you do before this went live?* Rotate the JWT secret out of the config default, add refresh tokens, add idempotency keys on movements so a retried delivery does not double count, add metrics, and add a rate limit on login.
