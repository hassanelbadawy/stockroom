package com.hassanelbadawy.stockroom.stock.dto;

import java.time.Instant;

import com.hassanelbadawy.stockroom.stock.MovementType;
import com.hassanelbadawy.stockroom.stock.StockMovement;

public record MovementResponse(
        Long id,
        String sku,
        MovementType type,
        int delta,
        int resultingQuantity,
        String reference,
        String note,
        String createdBy,
        Instant createdAt) {

    public static MovementResponse from(StockMovement movement) {
        return new MovementResponse(
                movement.getId(),
                movement.getProduct().getSku(),
                movement.getType(),
                movement.getDelta(),
                movement.getResultingQuantity(),
                movement.getReference(),
                movement.getNote(),
                movement.getCreatedBy(),
                movement.getCreatedAt());
    }
}
