package com.hassanelbadawy.stockroom.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/**
 * The generated OpenAPI document, with the bearer scheme declared so
 * "Authorize" in Swagger UI works against the real API.
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER = "bearerAuth";

    @Bean
    OpenAPI stockroomOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Stockroom API")
                        .version("1.0.0")
                        .description("""
                                Inventory service: product catalogue, stock levels and an append-only movement ledger.

                                Log in with POST /api/v1/auth/login, then press Authorize and paste the token.
                                """))
                .components(new Components().addSecuritySchemes(BEARER,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }
}
