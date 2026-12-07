package com.hassanelbadawy.stockroom.stock.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** What is actually on the shelf after a physical count. */
public record StocktakeRequest(
        @Min(0) @Max(1_000_000) int countedQuantity,
        @Size(max = 500) String note) {
}
