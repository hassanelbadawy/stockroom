package com.hassanelbadawy.stockroom.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.hassanelbadawy.stockroom.common.ConflictException;
import com.hassanelbadawy.stockroom.product.Product;
import com.hassanelbadawy.stockroom.product.ProductRepository;
import com.hassanelbadawy.stockroom.stock.dto.MovementRequest;
import com.hassanelbadawy.stockroom.stock.dto.MovementResponse;
import com.hassanelbadawy.stockroom.stock.dto.StocktakeRequest;

@ExtendWith(MockitoExtension.class)
class StockServiceTest {

    @Mock
    private ProductRepository products;

    @Mock
    private StockLevelRepository levels;

    @Mock
    private StockMovementRepository movements;

    @InjectMocks
    private StockService stockService;

    private Product product;

    @BeforeEach
    void setUp() {
        product = Product.create("SKU-100", "Widget", null, new BigDecimal("9.99"), 5);
        ReflectionTestUtils.setField(product, "id", 1L);
    }

    @Test
    void receiptAddsToTheLevelAndWritesLedgerRow() {
        StockLevel level = levelWith(3);
        when(products.findBySku("SKU-100")).thenReturn(Optional.of(product));
        when(levels.lockByProductId(1L)).thenReturn(Optional.of(level));
        when(movements.save(any(StockMovement.class))).thenAnswer(call -> call.getArgument(0));

        MovementResponse response = stockService.recordMovement("sku-100",
                new MovementRequest(MovementType.RECEIPT, 4, "PO-88", "Delivery"), "staff@stockroom.local");

        assertThat(level.getQuantity()).isEqualTo(7);
        assertThat(response.delta()).isEqualTo(4);
        assertThat(response.resultingQuantity()).isEqualTo(7);
        assertThat(response.type()).isEqualTo(MovementType.RECEIPT);

        ArgumentCaptor<StockMovement> saved = ArgumentCaptor.forClass(StockMovement.class);
        verify(movements).save(saved.capture());
        assertThat(saved.getValue().getReference()).isEqualTo("PO-88");
        assertThat(saved.getValue().getCreatedBy()).isEqualTo("staff@stockroom.local");
    }

    @Test
    void issuingMoreThanIsInStockIsRejectedAndNothingIsWritten() {
        StockLevel level = levelWith(3);
        when(products.findBySku("SKU-100")).thenReturn(Optional.of(product));
        when(levels.lockByProductId(1L)).thenReturn(Optional.of(level));

        assertThatThrownBy(() -> stockService.recordMovement("SKU-100",
                new MovementRequest(MovementType.ISSUE, 5, null, null), "staff@stockroom.local"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("only 3 in stock");

        assertThat(level.getQuantity()).isEqualTo(3);
        verify(movements, never()).save(any());
    }

    @Test
    void stocktakeSetsTheLevelToTheCountedQuantity() {
        StockLevel level = levelWith(10);
        when(products.findBySku("SKU-100")).thenReturn(Optional.of(product));
        when(levels.lockByProductId(1L)).thenReturn(Optional.of(level));
        when(movements.save(any(StockMovement.class))).thenAnswer(call -> call.getArgument(0));

        MovementResponse response = stockService.stocktake("SKU-100", new StocktakeRequest(8, "Shelf count"),
                "staff@stockroom.local");

        assertThat(level.getQuantity()).isEqualTo(8);
        assertThat(response.delta()).isEqualTo(-2);
        assertThat(response.resultingQuantity()).isEqualTo(8);
    }

    @Test
    void inactiveProductCannotMoveStock() {
        product.deactivate();
        when(products.findBySku("SKU-100")).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> stockService.recordMovement("SKU-100",
                new MovementRequest(MovementType.RECEIPT, 1, null, null), "staff@stockroom.local"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("inactive");

        verify(levels, never()).lockByProductId(anyLong());
    }

    private StockLevel levelWith(int quantity) {
        StockLevel level = StockLevel.empty(product);
        level.apply(quantity);
        return level;
    }
}
