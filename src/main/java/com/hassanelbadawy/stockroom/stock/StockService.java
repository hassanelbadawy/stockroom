package com.hassanelbadawy.stockroom.stock;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hassanelbadawy.stockroom.common.BadRequestException;
import com.hassanelbadawy.stockroom.common.ConflictException;
import com.hassanelbadawy.stockroom.common.NotFoundException;
import com.hassanelbadawy.stockroom.common.PageResponse;
import com.hassanelbadawy.stockroom.product.Product;
import com.hassanelbadawy.stockroom.product.ProductRepository;
import com.hassanelbadawy.stockroom.stock.dto.MovementRequest;
import com.hassanelbadawy.stockroom.stock.dto.MovementResponse;
import com.hassanelbadawy.stockroom.stock.dto.StockLevelResponse;
import com.hassanelbadawy.stockroom.stock.dto.StocktakeRequest;

@Service
public class StockService {

    private final ProductRepository products;
    private final StockLevelRepository levels;
    private final StockMovementRepository movements;

    public StockService(ProductRepository products, StockLevelRepository levels, StockMovementRepository movements) {
        this.products = products;
        this.levels = levels;
        this.movements = movements;
    }

    @Transactional(readOnly = true)
    public StockLevelResponse level(String sku) {
        Product product = requireProduct(sku);
        StockLevel level = levels.findById(product.getId())
                .orElseThrow(() -> new NotFoundException("No stock row for " + product.getSku()));
        return StockLevelResponse.from(level);
    }

    @Transactional(readOnly = true)
    public List<StockLevelResponse> lowStock() {
        return levels.findAtOrBelowReorderLevel().stream().map(StockLevelResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<MovementResponse> history(String sku, int page, int size) {
        Product product = requireProduct(sku);
        Page<StockMovement> movementsPage = movements.findByProductIdOrderByCreatedAtDescIdDesc(
                product.getId(), PageRequest.of(page, size));
        return PageResponse.from(movementsPage, MovementResponse::from);
    }

    /**
     * Records goods in or goods out.
     *
     * <p>The level row is locked for the duration of the transaction, so two
     * simultaneous issues cannot both read the same quantity.
     */
    @Transactional
    public MovementResponse recordMovement(String sku, MovementRequest request, String actor) {
        if (request.type() == MovementType.STOCKTAKE) {
            throw new BadRequestException("Use POST /api/v1/stock/" + sku + "/stocktake to record a stock count");
        }

        Product product = requireActiveProduct(sku);
        StockLevel level = lockLevel(product);

        int delta = switch (request.type()) {
            case RECEIPT -> request.quantity();
            case ISSUE -> -request.quantity();
            case STOCKTAKE -> throw new BadRequestException("Stocktake is recorded through its own endpoint");
        };

        if (level.getQuantity() + delta < 0) {
            throw new ConflictException("Cannot issue " + request.quantity() + " units of " + product.getSku()
                    + ": only " + level.getQuantity() + " in stock");
        }

        level.apply(delta);
        StockMovement movement = movements.save(StockMovement.of(product, request.type(), delta,
                level.getQuantity(), request.note(), request.reference(), actor));

        return MovementResponse.from(movement);
    }

    /** A physical count wins: the delta is whatever makes the level match the shelf. */
    @Transactional
    public MovementResponse stocktake(String sku, StocktakeRequest request, String actor) {
        Product product = requireActiveProduct(sku);
        StockLevel level = lockLevel(product);

        int delta = request.countedQuantity() - level.getQuantity();
        level.apply(delta);
        StockMovement movement = movements.save(StockMovement.of(product, MovementType.STOCKTAKE, delta,
                level.getQuantity(), request.note(), null, actor));

        return MovementResponse.from(movement);
    }

    private StockLevel lockLevel(Product product) {
        return levels.lockByProductId(product.getId())
                .orElseThrow(() -> new NotFoundException("No stock row for " + product.getSku()));
    }

    private Product requireProduct(String sku) {
        return products.findBySku(Product.normaliseSku(sku))
                .orElseThrow(() -> new NotFoundException("No product with SKU " + Product.normaliseSku(sku)));
    }

    private Product requireActiveProduct(String sku) {
        Product product = requireProduct(sku);
        if (!product.isActive()) {
            throw new ConflictException("Product " + product.getSku() + " is inactive; reactivate it before moving stock");
        }
        return product;
    }
}
