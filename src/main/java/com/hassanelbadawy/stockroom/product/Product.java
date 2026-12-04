package com.hassanelbadawy.stockroom.product;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "product")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String sku;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "reorder_level", nullable = false)
    private int reorderLevel;

    @Column(nullable = false)
    private boolean active = true;

    /** Guards against two people editing the same product from stale forms. */
    @Version
    private long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Product() {
        // for JPA
    }

    public static Product create(String sku, String name, String description, BigDecimal unitPrice, int reorderLevel) {
        Product product = new Product();
        product.sku = normaliseSku(sku);
        product.name = name.trim();
        product.description = description;
        product.unitPrice = unitPrice;
        product.reorderLevel = reorderLevel;
        return product;
    }

    public void updateDetails(String sku, String name, String description, BigDecimal unitPrice, int reorderLevel) {
        this.sku = normaliseSku(sku);
        this.name = name.trim();
        this.description = description;
        this.unitPrice = unitPrice;
        this.reorderLevel = reorderLevel;
    }

    /** Soft delete: history and stock rows stay intact. */
    public void deactivate() {
        this.active = false;
    }

    public static String normaliseSku(String sku) {
        return sku == null ? null : sku.trim().toUpperCase(Locale.ROOT);
    }

    public Long getId() {
        return id;
    }

    public String getSku() {
        return sku;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public int getReorderLevel() {
        return reorderLevel;
    }

    public boolean isActive() {
        return active;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
