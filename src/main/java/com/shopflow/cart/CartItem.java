package com.shopflow.cart;

import com.shopflow.catalog.Product;
import java.io.Serializable;
import java.math.BigDecimal;

/** One cart or order line: what was chosen, how many, and at which price. */
public record CartItem(String productId, String name, String categoryCode, BigDecimal unitPrice, int quantity)
        implements Serializable {

    public static CartItem of(Product product, int quantity) {
        return new CartItem(product.id(), product.name(), product.categoryCode(), product.price(), quantity);
    }

    public BigDecimal lineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }

    public static BigDecimal total(java.util.List<CartItem> items) {
        return items.stream().map(CartItem::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
