package com.hassanelbadawy.stockroom.stock;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import com.hassanelbadawy.stockroom.product.Product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * One line of the stock ledger: what changed, by how much, and what the level
 * became. Append-only, so it doubles as the audit trail.
 */
@Entity
@Table(name = "stock_movement")
public class StockMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MovementType type;

    @Column(nullable = false)
    private int delta;

    @Column(name = "resulting_quantity", nullable = false)
    private int resultingQuantity;

    @Column(length = 500)
    private String note;

    /** Free-form external reference: a purchase order, a delivery note, a ticket. */
    @Column(length = 80)
    private String reference;

    @Column(name = "created_by", nullable = false, length = 255)
    private String createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected StockMovement() {
        // for JPA
    }

    public static StockMovement of(Product product, MovementType type, int delta, int resultingQuantity,
            String note, String reference, String createdBy) {
        StockMovement movement = new StockMovement();
        movement.product = product;
        movement.type = type;
        movement.delta = delta;
        movement.resultingQuantity = resultingQuantity;
        movement.note = note;
        movement.reference = reference;
        movement.createdBy = createdBy;
        return movement;
    }

    public Long getId() {
        return id;
    }

    public Product getProduct() {
        return product;
    }

    public MovementType getType() {
        return type;
    }

    public int getDelta() {
        return delta;
    }

    public int getResultingQuantity() {
        return resultingQuantity;
    }

    public String getNote() {
        return note;
    }

    public String getReference() {
        return reference;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
