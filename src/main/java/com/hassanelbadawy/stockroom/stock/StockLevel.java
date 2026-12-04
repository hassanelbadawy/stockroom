package com.hassanelbadawy.stockroom.stock;

import java.time.Instant;

import org.hibernate.annotations.UpdateTimestamp;

import com.hassanelbadawy.stockroom.product.Product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/**
 * The current quantity for a product. It is derived data: every change is also
 * written to {@link StockMovement}, so the level can always be rebuilt by
 * replaying the ledger.
 *
 * <p>Kept as its own table rather than a column on {@code product} so that the
 * hot row being updated under a lock is small and never blocks catalogue edits.
 */
@Entity
@Table(name = "stock_level")
public class StockLevel {

    @Id
    @Column(name = "product_id")
    private Long productId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @Column(nullable = false)
    private int quantity;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StockLevel() {
        // for JPA
    }

    public static StockLevel empty(Product product) {
        StockLevel level = new StockLevel();
        level.product = product;
        level.quantity = 0;
        return level;
    }

    /** Applies a signed change. The database CHECK constraint backs this up. */
    public void apply(int delta) {
        int next = quantity + delta;
        if (next < 0) {
            throw new IllegalStateException("Stock cannot go negative (was " + quantity + ", delta " + delta + ")");
        }
        this.quantity = next;
    }

    public Long getProductId() {
        return productId;
    }

    public Product getProduct() {
        return product;
    }

    public int getQuantity() {
        return quantity;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
