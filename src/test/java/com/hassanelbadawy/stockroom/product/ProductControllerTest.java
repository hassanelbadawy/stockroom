package com.hassanelbadawy.stockroom.product;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.hassanelbadawy.stockroom.common.PageResponse;
import com.hassanelbadawy.stockroom.config.JwtProperties;
import com.hassanelbadawy.stockroom.config.SecurityConfig;
import com.hassanelbadawy.stockroom.product.dto.ProductResponse;
import com.hassanelbadawy.stockroom.security.JwtAuthenticationFilter;
import com.hassanelbadawy.stockroom.security.JwtService;

/**
 * Slice test: the web layer and the real security chain, with the service
 * mocked. No database, no Spring context beyond MVC.
 */
@WebMvcTest(ProductController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
@EnableConfigurationProperties(JwtProperties.class)
class ProductControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private ProductService productService;

    @Test
    void rejectsRequestsWithoutAToken() throws Exception {
        mvc.perform(get("/api/v1/products"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/api/v1/products"));
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void listsProductsInThePageEnvelope() throws Exception {
        given(productService.list(null, null, 0, 20))
                .willReturn(new PageResponse<>(List.of(sample()), 0, 20, 1, 1));

        mvc.perform(get("/api/v1/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].sku").value("SKU-100"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void rejectsAProductWithNoName() throws Exception {
        String body = """
                {"sku": "SKU-200", "name": " ", "unitPrice": 4.50, "reorderLevel": 2}
                """;

        mvc.perform(post("/api/v1/products").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists());
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void createsAProductAndReturnsItsLocation() throws Exception {
        given(productService.create(any())).willReturn(sample());

        String body = """
                {"sku": "SKU-100", "name": "Widget", "description": "A widget",
                 "unitPrice": 9.99, "reorderLevel": 5}
                """;

        mvc.perform(post("/api/v1/products").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/products/7"))
                .andExpect(jsonPath("$.sku").value("SKU-100"));
    }

    @Test
    @WithMockUser(roles = "STAFF")
    void staffCannotDeleteAProduct() throws Exception {
        mvc.perform(delete("/api/v1/products/7"))
                .andExpect(status().isForbidden());
    }

    private ProductResponse sample() {
        return new ProductResponse(7L, "SKU-100", "Widget", "A widget", new BigDecimal("9.99"), 5, true, 0L,
                Instant.parse("2026-01-01T10:00:00Z"), Instant.parse("2026-01-01T10:00:00Z"));
    }
}
