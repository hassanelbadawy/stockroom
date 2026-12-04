package com.hassanelbadawy.stockroom.stock;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface StockLevelRepository extends JpaRepository<StockLevel, Long> {

    /**
     * {@code SELECT ... FOR UPDATE}. Two concurrent issues of the same product
     * queue here instead of both reading quantity 5 and both writing 3.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from StockLevel s where s.productId = :productId")
    Optional<StockLevel> lockByProductId(@Param("productId") Long productId);

    @Query("""
            select s from StockLevel s
            join fetch s.product p
            where p.active = true and s.quantity <= p.reorderLevel
            order by s.quantity asc
            """)
    List<StockLevel> findAtOrBelowReorderLevel();
}
