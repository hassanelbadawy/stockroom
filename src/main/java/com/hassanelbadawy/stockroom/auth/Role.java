package com.hassanelbadawy.stockroom.auth;

public enum Role {
    /** Can register products and record stock movements. */
    STAFF,
    /** Everything STAFF can do, plus deleting products. */
    ADMIN
}
