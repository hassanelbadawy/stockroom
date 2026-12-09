package com.hassanelbadawy.stockroom.config;

import java.math.BigDecimal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.hassanelbadawy.stockroom.auth.Role;
import com.hassanelbadawy.stockroom.auth.User;
import com.hassanelbadawy.stockroom.auth.UserRepository;
import com.hassanelbadawy.stockroom.product.ProductService;
import com.hassanelbadawy.stockroom.product.dto.ProductRequest;
import com.hassanelbadawy.stockroom.stock.MovementType;
import com.hassanelbadawy.stockroom.stock.StockService;
import com.hassanelbadawy.stockroom.stock.dto.MovementRequest;

/**
 * Demo accounts and a little catalogue, loaded only with the {@code dev}
 * profile. Kept out of Flyway on purpose: seed data is not schema, and it must
 * never run in production.
 */
@Component
@Profile("dev")
public class DemoDataLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataLoader.class);

    private final UserRepository users;
    private final ProductService products;
    private final StockService stock;
    private final PasswordEncoder passwordEncoder;

    public DemoDataLoader(UserRepository users, ProductService products, StockService stock,
            PasswordEncoder passwordEncoder) {
        this.users = users;
        this.products = products;
        this.stock = stock;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.existsByEmail("admin@stockroom.local")) {
            log.info("Demo data already present, skipping");
            return;
        }

        users.save(User.create("admin@stockroom.local", passwordEncoder.encode("Admin123!"), "Demo Admin", Role.ADMIN));
        users.save(User.create("staff@stockroom.local", passwordEncoder.encode("Staff123!"), "Demo Staff", Role.STAFF));

        seed("CAB-HDMI-2M", "HDMI cable 2 m", "Braided, 4K60, 18 Gbps", "8.50", 25, 40);
        seed("MOUSE-USB-01", "USB optical mouse", "Three-button, 1000 dpi", "6.20", 20, 15);
        seed("KB-MECH-87", "Mechanical keyboard 87-key", "Brown switches, USB-C", "54.00", 10, 12);
        seed("PSU-650W", "Power supply 650 W", "80+ Bronze, semi-modular", "62.75", 5, 3);

        log.info("Demo data loaded: admin@stockroom.local / Admin123! and staff@stockroom.local / Staff123!");
    }

    private void seed(String sku, String name, String description, String price, int reorderLevel, int received) {
        products.create(new ProductRequest(sku, name, description, new BigDecimal(price), reorderLevel));
        stock.recordMovement(sku, new MovementRequest(MovementType.RECEIPT, received, "SEED-DELIVERY", "Opening stock"),
                "demo-seed");
    }
}
