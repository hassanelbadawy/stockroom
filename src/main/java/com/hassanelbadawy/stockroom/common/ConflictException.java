package com.hassanelbadawy.stockroom.common;

/**
 * A request that is valid JSON and valid by field rules, but breaks a business
 * rule (issuing more stock than exists, duplicate SKU). Mapped to 409.
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
