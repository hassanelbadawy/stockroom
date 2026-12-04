package com.hassanelbadawy.stockroom.common;

/** A request the API understands but that cannot be carried out as written. Mapped to 400. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
