package com.hassanelbadawy.stockroom.stock.dto;

import com.hassanelbadawy.stockroom.stock.MovementType;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * A movement of physical stock: goods in or goods out. A stock count uses
 * {@link StocktakeRequest} instead, because "8" means something different there.
 */
public record MovementRequest(
        @NotNull MovementType type,
        @Min(1) @Max(1_000_000) int quantity,
        @Size(max = 80) String reference,
        @Size(max = 500) String note) {
}
