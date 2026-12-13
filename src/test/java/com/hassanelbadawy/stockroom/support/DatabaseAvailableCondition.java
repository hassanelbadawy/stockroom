package com.hassanelbadawy.stockroom.support;

import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.testcontainers.DockerClientFactory;

/**
 * Decides whether {@code StockroomApiIT} can run before Spring builds a context.
 *
 * <p>A database comes from one of two places: {@code IT_DB_URL} (CI passes the
 * connection details of a PostgreSQL service container) or a Testcontainers
 * managed one when Docker is available. When neither exists the test is skipped
 * with a reason instead of failing, and it is skipped before context creation so
 * the H2 default datasource never has to satisfy PostgreSQL-only migrations.
 */
public class DatabaseAvailableCondition implements ExecutionCondition {

    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
        String external = System.getenv("IT_DB_URL");
        if (external != null && !external.isBlank()) {
            return ConditionEvaluationResult.enabled("IT_DB_URL points at an existing PostgreSQL");
        }
        if (DockerClientFactory.instance().isDockerAvailable()) {
            return ConditionEvaluationResult.enabled("Docker is available for Testcontainers");
        }
        return ConditionEvaluationResult.disabled(
                "No PostgreSQL available: set IT_DB_URL or run where Docker is available");
    }
}
