package com.shopflow.order;

import com.shopflow.cart.CartItem;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * A simulated order: Placed, Paid, Shipped, Delivered. It can be cancelled
 * until it is shipped. No real payment or delivery takes place.
 */
public class Order implements Serializable {

    private final String id = "ORD-" + UUID.randomUUID().toString().substring(0, 8);
    private final List<CartItem> items;
    private OrderStatus status = OrderStatus.PLACED;
    private boolean paid;

    public Order(List<CartItem> items) {
        this.items = List.copyOf(items);
    }

    public synchronized void pay() {
        require(status == OrderStatus.PLACED);
        status = OrderStatus.PAID;
        paid = true;
    }

    /** Moves a paid order one delivery step forward and returns the new status. */
    public synchronized OrderStatus advanceDelivery() {
        require(status == OrderStatus.PAID || status == OrderStatus.SHIPPED);
        status = status == OrderStatus.PAID ? OrderStatus.SHIPPED : OrderStatus.DELIVERED;
        return status;
    }

    public synchronized void cancel() {
        require(cancellable());
        status = OrderStatus.CANCELLED;
    }

    private void require(boolean allowed) {
        if (!allowed) {
            throw new IllegalStateException("Order " + id + " is " + status.label());
        }
    }

    public synchronized boolean cancellable() {
        return status == OrderStatus.PLACED || status == OrderStatus.PAID;
    }

    public synchronized String paymentStatus() {
        if (status == OrderStatus.CANCELLED) {
            return paid ? "Refunded (simulated)" : "Not charged";
        }
        return paid ? "Paid (simulated)" : "Payment pending";
    }

    public synchronized String deliveryStatus() {
        return switch (status) {
            case PLACED -> "Waiting for payment";
            case PAID -> "Being prepared";
            case SHIPPED -> "On the way";
            case DELIVERED -> "Delivered";
            case CANCELLED -> "Will not be delivered";
        };
    }

    public String id() {
        return id;
    }

    public List<CartItem> items() {
        return items;
    }

    public synchronized OrderStatus status() {
        return status;
    }

    public BigDecimal total() {
        return CartItem.total(items);
    }

    public int totalItems() {
        return items.stream().mapToInt(CartItem::quantity).sum();
    }
}
