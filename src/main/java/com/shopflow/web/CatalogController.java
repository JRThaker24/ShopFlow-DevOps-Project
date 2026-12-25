package com.shopflow.web;

import com.shopflow.activity.ActivityEvent;
import com.shopflow.activity.ActivityLogger;
import com.shopflow.activity.EventType;
import com.shopflow.activity.Visitor;
import com.shopflow.catalog.CatalogRegistry;
import com.shopflow.catalog.CategoryCatalog;
import com.shopflow.catalog.Product;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class CatalogController {

    private final CatalogRegistry catalog;

    private final ActivityLogger activity;

    public CatalogController(CatalogRegistry catalog, ActivityLogger activity) {
        this.catalog = catalog;
        this.activity = activity;
    }

    @GetMapping({"/", "/electronics"})
    public String home(Visitor visitor, Model model) {
        return category("electronics", visitor, model);
    }

    /** The pattern has no dot, so files such as favicon.ico are not treated as categories. */
    @GetMapping("/{slug:[a-z][a-z-]*}")
    public String category(@PathVariable String slug, Visitor visitor, Model model) {
        CategoryCatalog category = catalog.find(slug).orElseThrow(CatalogController::notFound);
        activity.record(ActivityEvent.of(EventType.VIEW_CATEGORY)
                .inCategory(CategoryCatalog.code(category.slug())), visitor);
        model.addAttribute("category", category);
        return "category/" + category.slug();
    }

    @GetMapping("/products/{productId}")
    public String product(@PathVariable String productId, Visitor visitor, Model model) {
        Product product = catalog.findProduct(productId).orElseThrow(CatalogController::notFound);
        activity.record(ActivityEvent.of(EventType.VIEW_PRODUCT).with(product), visitor);
        model.addAttribute("product", product);
        model.addAttribute("category", catalog.find(product.categorySlug()).orElseThrow());
        return "product";
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
