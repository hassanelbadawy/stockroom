package com.hassanelbadawy.stockroom.stock.dto;

import java.time.Instant;

import com.hassanelbadawy.stockroom.stock.StockLevel;

public record StockLevelResponse(
        Long productId,
        String sku,
        String name,
        int quantity,
        int reorderLevel,
        boolean lowStock,
        Instant updatedAt) {

    public static StockLevelResponse from(StockLevel level) {
        return new StockLevelResponse(
                level.getProductId(),
                level.getProduct().getSku(),
                level.getProduct().getName(),
                level.getQuantity(),
                level.getProduct().getReorderLevel(),
                level.getQuantity() <= level.getProduct().getReorderLevel(),
                level.getUpdatedAt());
    }
}
