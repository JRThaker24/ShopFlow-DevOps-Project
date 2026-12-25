package com.shopflow.activity;

import com.shopflow.catalog.Product;

/** What happened. Fields that do not apply stay null and are left out of the log. */
public record ActivityEvent(
        EventType type,
        String category,
        String productId,
        String productName,
        Integer quantity,
        String orderId) {

    public static ActivityEvent of(EventType type) {
        return new ActivityEvent(type, null, null, null, null, null);
    }

    public ActivityEvent inCategory(String categoryCode) {
        return new ActivityEvent(type, categoryCode, productId, productName, quantity, orderId);
    }

    public ActivityEvent with(Product product) {
        return new ActivityEvent(type, product.categoryCode(), product.id(), product.name(), quantity, orderId);
    }

    public ActivityEvent quantityOf(int count) {
        return new ActivityEvent(type, category, productId, productName, count, orderId);
    }

    public ActivityEvent forOrder(String id) {
        return new ActivityEvent(type, category, productId, productName, quantity, id);
    }
}
