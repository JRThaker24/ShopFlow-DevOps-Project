package com.shopflow.web;

import com.shopflow.cart.Cart;
import com.shopflow.cart.CartItem;
import com.shopflow.catalog.CatalogRegistry;
import com.shopflow.order.Order;
import jakarta.servlet.http.HttpSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

/**
 * Reads and writes the cart and orders of the current visitor. This is the only
 * place that knows they are kept in the HTTP session.
 */
@Component
public class SessionState {

    private static final String CART = "cart";
    private static final String ORDERS = "orders";

    private final CatalogRegistry catalog;

    public SessionState(CatalogRegistry catalog) {
        this.catalog = catalog;
    }

    public Cart cart(HttpSession session) {
        synchronized (WebUtils.getSessionMutex(session)) {
            Cart cart = (Cart) session.getAttribute(CART);
            if (cart == null) {
                cart = new Cart();
                session.setAttribute(CART, cart);
            }
            return cart;
        }
    }

    /** Cart lines with current names and prices. */
    public List<CartItem> cartItems(HttpSession session) {
        return cart(session).quantities().entrySet().stream()
                .flatMap(line -> catalog.findProduct(line.getKey())
                        .map(product -> CartItem.of(product, line.getValue()))
                        .stream())
                .toList();
    }

    /** Newest first. */
    @SuppressWarnings("unchecked")
    public List<Order> orders(HttpSession session) {
        List<Order> orders = (List<Order>) session.getAttribute(ORDERS);
        return orders == null ? List.of() : orders;
    }

    public void addOrder(HttpSession session, Order order) {
        synchronized (WebUtils.getSessionMutex(session)) {
            List<Order> orders = new ArrayList<>(orders(session));
            orders.addFirst(order);
            session.setAttribute(ORDERS, orders);
        }
    }

    public Optional<Order> order(HttpSession session, String orderId) {
        return orders(session).stream().filter(o -> o.id().equals(orderId)).findFirst();
    }
}
