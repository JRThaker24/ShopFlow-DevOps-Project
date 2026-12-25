package com.shopflow.web;

import com.shopflow.activity.ActivityEvent;
import com.shopflow.activity.ActivityLogger;
import com.shopflow.activity.EventType;
import com.shopflow.activity.Visitor;
import com.shopflow.cart.Cart;
import com.shopflow.cart.CartItem;
import com.shopflow.catalog.CatalogRegistry;
import com.shopflow.catalog.Product;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class CartController {

    private final CatalogRegistry catalog;
    private final SessionState state;

    private final ActivityLogger activity;

    public CartController(CatalogRegistry catalog, SessionState state, ActivityLogger activity) {
        this.catalog = catalog;
        this.state = state;
        this.activity = activity;
    }

    @GetMapping("/cart")
    public String view(HttpSession session, Model model) {
        List<CartItem> items = state.cartItems(session);
        model.addAttribute("items", items);
        model.addAttribute("total", CartItem.total(items));
        return "cart";
    }

    @PostMapping("/cart/items")
    public String add(@RequestParam String productId,
                      @RequestParam(defaultValue = "1") int quantity,
                      HttpSession session,
                      Visitor visitor) {
        if (quantity < 1 || quantity > Cart.MAX_PER_PRODUCT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        Product product = catalog.findProduct(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        int added = state.cart(session).add(product.id(), quantity);
        if (added > 0) {
            activity.record(ActivityEvent.of(EventType.ADD_TO_CART).with(product).quantityOf(added), visitor);
        }
        return "redirect:/cart";
    }

    @PostMapping("/cart/items/{productId}/remove")
    public String remove(@PathVariable String productId, HttpSession session, Visitor visitor) {
        int removed = state.cart(session).remove(productId);
        if (removed > 0) {
            catalog.findProduct(productId).ifPresent(product -> activity.record(
                    ActivityEvent.of(EventType.REMOVE_FROM_CART).with(product).quantityOf(removed), visitor));
        }
        return "redirect:/cart";
    }
}
