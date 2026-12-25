package com.shopflow.activity;

/** Business activities that are recorded, each with its log message. */
public enum EventType {
    LOGIN("Demo user signed in"),
    LOGOUT("Demo user signed out"),
    VIEW_CATEGORY("Category page opened"),
    VIEW_PRODUCT("Product viewed"),
    ADD_TO_CART("Product added to shopping cart"),
    REMOVE_FROM_CART("Product removed from shopping cart"),
    CHECKOUT_STARTED("Checkout started"),
    ORDER_CREATED("Order created"),
    PAYMENT_COMPLETED("Simulated payment completed"),
    ORDER_SHIPPED("Order shipped (simulated)"),
    ORDER_DELIVERED("Order delivered (simulated)"),
    ORDER_CANCELLED("Order cancelled");

    private final String message;

    EventType(String message) {
        this.message = message;
    }

    public String message() {
        return message;
    }
}
