package com.shopflow.web;

import com.shopflow.activity.ActivityEvent;
import com.shopflow.activity.ActivityLogger;
import com.shopflow.activity.EventType;
import com.shopflow.activity.Visitor;
import com.shopflow.cart.CartItem;
import com.shopflow.order.Order;
import com.shopflow.order.OrderStatus;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;

/** Checkout and the simulated order, payment and delivery steps. */
@Controller
public class OrderController {

    private final SessionState state;

    private final ActivityLogger activity;

    public OrderController(SessionState state, ActivityLogger activity) {
        this.state = state;
        this.activity = activity;
    }

    @GetMapping("/checkout")
    public String checkout(HttpSession session, Visitor visitor, Model model) {
        List<CartItem> items = state.cartItems(session);
        if (items.isEmpty()) {
            return "redirect:/cart";
        }
        activity.record(ActivityEvent.of(EventType.CHECKOUT_STARTED)
                .quantityOf(items.stream().mapToInt(CartItem::quantity).sum()), visitor);
        model.addAttribute("items", items);
        model.addAttribute("total", CartItem.total(items));
        return "checkout";
    }

    @PostMapping("/checkout")
    public String placeOrder(HttpSession session, Visitor visitor) {
        List<CartItem> items = state.cartItems(session);
        if (items.isEmpty()) {
            return "redirect:/cart";
        }
        Order order = new Order(items);
        state.addOrder(session, order);
        state.cart(session).clear();
        record(EventType.ORDER_CREATED, order, visitor);
        return "redirect:/orders/" + order.id();
    }

    @GetMapping("/orders")
    public String list(HttpSession session, Model model) {
        model.addAttribute("orders", state.orders(session));
        return "orders";
    }

    @GetMapping("/orders/{orderId}")
    public String view(@PathVariable String orderId, HttpSession session, Model model) {
        model.addAttribute("order", find(session, orderId));
        return "order";
    }

    @PostMapping("/orders/{orderId}/pay")
    public String pay(@PathVariable String orderId, HttpSession session, Visitor visitor) {
        Order order = find(session, orderId);
        attempt(order::pay);
        record(EventType.PAYMENT_COMPLETED, order, visitor);
        return "redirect:/orders/" + order.id();
    }

    @PostMapping("/orders/{orderId}/delivery")
    public String advanceDelivery(@PathVariable String orderId, HttpSession session, Visitor visitor) {
        Order order = find(session, orderId);
        attempt(() -> {
            OrderStatus reached = order.advanceDelivery();
            record(reached == OrderStatus.SHIPPED ? EventType.ORDER_SHIPPED : EventType.ORDER_DELIVERED,
                    order, visitor);
        });
        return "redirect:/orders/" + order.id();
    }

    @PostMapping("/orders/{orderId}/cancel")
    public String cancel(@PathVariable String orderId, HttpSession session, Visitor visitor) {
        Order order = find(session, orderId);
        attempt(order::cancel);
        record(EventType.ORDER_CANCELLED, order, visitor);
        return "redirect:/orders/" + order.id();
    }

    private void record(EventType type, Order order, Visitor visitor) {
        activity.record(ActivityEvent.of(type).forOrder(order.id()).quantityOf(order.totalItems()), visitor);
    }

    private Order find(HttpSession session, String orderId) {
        return state.order(session, orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    /** A step that is not allowed in the order's current status becomes HTTP 409 Conflict. */
    private static void attempt(Runnable step) {
        try {
            step.run();
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage(), e);
        }
    }
}
