package com.hassanelbadawy.stockroom;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.testcontainers.containers.PostgreSQLContainer;

import com.hassanelbadawy.stockroom.support.DatabaseAvailableCondition;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * End-to-end test against a real PostgreSQL in Docker.
 *
 * <p>Runs on {@code mvn verify} (failsafe) and in CI. It covers the parts a
 * mocked test cannot: Flyway migrations, Hibernate mapping, the JWT filter and
 * the pessimistic lock, all against the same database engine used in
 * production.
 *
 * <p>Two ways to get a database, in this order:
 * <ol>
 *   <li>{@code IT_DB_URL} (with {@code IT_DB_USERNAME} / {@code IT_DB_PASSWORD})
 *       points the test at a PostgreSQL that already exists. CI uses this with a
 *       service container, which works on runners that expose no Docker socket.</li>
 *   <li>Otherwise Testcontainers starts one. If there is no Docker daemon the
 *       test reports a skip instead of a failure, so the build stays green and
 *       the report says why the test did not run.</li>
 * </ol>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ExtendWith(DatabaseAvailableCondition.class)
class StockroomApiIT {

    private static final String EXTERNAL_URL = System.getenv("IT_DB_URL");
    private static final String EXTERNAL_USERNAME = System.getenv().getOrDefault("IT_DB_USERNAME", "stockroom");
    private static final String EXTERNAL_PASSWORD = System.getenv().getOrDefault("IT_DB_PASSWORD", "stockroom");

    private static PostgreSQLContainer<?> postgres;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        if (EXTERNAL_URL != null && !EXTERNAL_URL.isBlank()) {
            registry.add("spring.datasource.url", () -> EXTERNAL_URL);
            registry.add("spring.datasource.username", () -> EXTERNAL_USERNAME);
            registry.add("spring.datasource.password", () -> EXTERNAL_PASSWORD);
            return;
        }
        postgres = new PostgreSQLContainer<>("postgres:16-alpine");
        postgres.start();
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @AfterAll
    static void stopContainer() {
        if (postgres != null) {
            postgres.stop();
        }
    }

    @Autowired
    private TestRestTemplate http;

    @Test
    void anInventoryFlowFromRegistrationToLowStockReport() {
        // 1. No token, no access.
        assertThat(call(HttpMethod.GET, "/api/v1/products", null, null).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        // 2. Register: the account gets a token straight away.
        JsonNode registration = body(call(HttpMethod.POST, "/api/v1/auth/register", Map.of(
                "email", "it.staff@stockroom.local",
                "password", "Password123!",
                "displayName", "Integration Test"), null));
        String token = registration.get("token").asText();
        assertThat(token).isNotBlank();

        // 3. Create a product. Stock starts at zero.
        JsonNode product = body(call(HttpMethod.POST, "/api/v1/products", Map.of(
                "sku", "it-widget-1",
                "name", "Integration widget",
                "description", "Created by the end-to-end test",
                "unitPrice", "12.50",
                "reorderLevel", 5), token));
        assertThat(product.get("sku").asText()).isEqualTo("IT-WIDGET-1");
        assertThat(body(call(HttpMethod.GET, "/api/v1/stock/IT-WIDGET-1", null, token))
                .get("quantity").asInt()).isZero();

        // 4. Receive 10, issue 4, the level is 6.
        JsonNode receipt = body(call(HttpMethod.POST, "/api/v1/stock/IT-WIDGET-1/movements", Map.of(
                "type", "RECEIPT", "quantity", 10, "reference", "PO-1", "note", "First delivery"), token));
        assertThat(receipt.get("resultingQuantity").asInt()).isEqualTo(10);

        JsonNode issue = body(call(HttpMethod.POST, "/api/v1/stock/IT-WIDGET-1/movements", Map.of(
                "type", "ISSUE", "quantity", 4), token));
        assertThat(issue.get("delta").asInt()).isEqualTo(-4);
        assertThat(issue.get("resultingQuantity").asInt()).isEqualTo(6);

        // 5. Issuing more than exists is refused, and nothing changes.
        ResponseEntity<String> tooMany = call(HttpMethod.POST, "/api/v1/stock/IT-WIDGET-1/movements", Map.of(
                "type", "ISSUE", "quantity", 100), token);
        assertThat(tooMany.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(body(call(HttpMethod.GET, "/api/v1/stock/IT-WIDGET-1", null, token))
                .get("quantity").asInt()).isEqualTo(6);

        // 6. A stock count of 4 puts the product at its reorder level.
        JsonNode stocktake = body(call(HttpMethod.POST, "/api/v1/stock/IT-WIDGET-1/stocktake", Map.of(
                "countedQuantity", 4, "note", "Two broken in the rack"), token));
        assertThat(stocktake.get("delta").asInt()).isEqualTo(-2);

        JsonNode lowStock = body(call(HttpMethod.GET, "/api/v1/stock/low-stock", null, token));
        assertThat(lowStock.toString()).contains("IT-WIDGET-1");

        // 7. The ledger keeps every movement, newest first.
        JsonNode history = body(call(HttpMethod.GET, "/api/v1/stock/IT-WIDGET-1/movements?page=0&size=10", null, token));
        assertThat(history.get("totalElements").asInt()).isEqualTo(3);
        assertThat(history.get("content").get(0).get("type").asText()).isEqualTo("STOCKTAKE");

        // 8. A duplicate SKU is a conflict, not a 500.
        assertThat(call(HttpMethod.POST, "/api/v1/products", Map.of(
                "sku", "IT-WIDGET-1", "name", "Duplicate", "unitPrice", "1.00", "reorderLevel", 0), token)
                .getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // 9. STAFF may not delete; that is the one admin-only action.
        assertThat(call(HttpMethod.DELETE, "/api/v1/products/" + product.get("id").asLong(), null, token)
                .getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    private ResponseEntity<String> call(HttpMethod method, String path, Object payload, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return http.exchange(path, method, new HttpEntity<>(payload, headers), String.class);
    }

    private JsonNode body(ResponseEntity<String> response) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().readTree(response.getBody());
        } catch (Exception ex) {
            throw new AssertionError("Response body was not JSON: " + response.getBody(), ex);
        }
    }
}
