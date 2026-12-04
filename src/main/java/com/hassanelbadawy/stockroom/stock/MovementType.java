package com.hassanelbadawy.stockroom.stock;

public enum MovementType {
    /** Stock arrived from a supplier. */
    RECEIPT,
    /** Stock left the warehouse, for example to fulfil an order. */
    ISSUE,
    /** Someone counted the shelf and the number was different. */
    STOCKTAKE
}
