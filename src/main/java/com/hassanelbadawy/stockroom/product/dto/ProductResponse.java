package com.hassanelbadawy.stockroom.product.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.hassanelbadawy.stockroom.product.Product;

public record ProductResponse(
        Long id,
        String sku,
        String name,
        String description,
        BigDecimal unitPrice,
        int reorderLevel,
        boolean active,
        long version,
        Instant createdAt,
        Instant updatedAt) {

    public static ProductResponse from(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getDescription(),
                product.getUnitPrice(),
                product.getReorderLevel(),
                product.isActive(),
                product.getVersion(),
                product.getCreatedAt(),
                product.getUpdatedAt());
    }
}
