package com.shopflow.web;

import com.shopflow.activity.DemoUser;
import com.shopflow.activity.VisitorIdentity;
import com.shopflow.cart.Cart;
import com.shopflow.catalog.CatalogRegistry;
import com.shopflow.catalog.CategoryCatalog;
import com.shopflow.config.ShopFlowProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Values every page needs: the menu, the version and the signed-in user. */
@ControllerAdvice
public class PageModelAdvice {

    private final CatalogRegistry catalog;
    private final VisitorIdentity identity;
    private final String version;

    public PageModelAdvice(CatalogRegistry catalog, VisitorIdentity identity, ShopFlowProperties properties) {
        this.catalog = catalog;
        this.identity = identity;
        this.version = properties.version();
    }

    @ModelAttribute("appVersion")
    public String appVersion() {
        return version;
    }

    /** Null when nobody is signed in. */
    @ModelAttribute("currentUser")
    public DemoUser currentUser(HttpServletRequest request) {
        return identity.currentUser(request).orElse(null);
    }

    @ModelAttribute("navCategories")
    public List<CategoryCatalog> navCategories() {
        return catalog.active();
    }

    /** Never creates a session, so probe requests stay free of cookies. */
    @ModelAttribute("cartCount")
    public int cartCount(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Cart cart = session == null ? null : (Cart) session.getAttribute("cart");
        return cart == null ? 0 : cart.totalItems();
    }
}
