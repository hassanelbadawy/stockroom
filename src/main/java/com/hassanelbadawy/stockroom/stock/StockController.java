package com.hassanelbadawy.stockroom.stock;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.hassanelbadawy.stockroom.common.PageResponse;
import com.hassanelbadawy.stockroom.stock.dto.MovementRequest;
import com.hassanelbadawy.stockroom.stock.dto.MovementResponse;
import com.hassanelbadawy.stockroom.stock.dto.StockLevelResponse;
import com.hassanelbadawy.stockroom.stock.dto.StocktakeRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/api/v1/stock")
@Validated
@Tag(name = "Stock", description = "Current levels and the append-only movement ledger.")
public class StockController {

    private final StockService stockService;

    public StockController(StockService stockService) {
        this.stockService = stockService;
    }

    @GetMapping("/low-stock")
    @Operation(summary = "Active products at or below their reorder level")
    public List<StockLevelResponse> lowStock() {
        return stockService.lowStock();
    }

    @GetMapping("/{sku}")
    @Operation(summary = "Current level for one product")
    public StockLevelResponse level(@PathVariable String sku) {
        return stockService.level(sku);
    }

    @GetMapping("/{sku}/movements")
    @Operation(summary = "Movement history, newest first")
    public PageResponse<MovementResponse> history(
            @PathVariable String sku,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return stockService.history(sku, page, size);
    }

    @PostMapping("/{sku}/movements")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Record a receipt or an issue", description = "Issuing more than is in stock returns 409.")
    @ApiResponse(responseCode = "201", description = "Movement recorded")
    @ApiResponse(responseCode = "409", description = "Not enough stock, or the product is inactive")
    public MovementResponse record(@PathVariable String sku, @Valid @RequestBody MovementRequest request,
            Authentication authentication) {
        return stockService.recordMovement(sku, request, authentication.getName());
    }

    @PostMapping("/{sku}/stocktake")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Record a physical count", description = "The level is set to the counted quantity; the ledger keeps the difference.")
    public MovementResponse stocktake(@PathVariable String sku, @Valid @RequestBody StocktakeRequest request,
            Authentication authentication) {
        return stockService.stocktake(sku, request, authentication.getName());
    }
}
