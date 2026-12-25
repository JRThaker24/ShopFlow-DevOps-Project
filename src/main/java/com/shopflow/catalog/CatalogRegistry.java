package com.shopflow.catalog;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The categories that are switched on, in the order they are configured. */
public class CatalogRegistry {

    private final List<CategoryCatalog> active;

    public CatalogRegistry(List<CategoryCatalog> available, List<String> activeSlugs) {
        Map<String, CategoryCatalog> bySlug = available.stream()
                .collect(Collectors.toMap(CategoryCatalog::slug, Function.identity()));
        this.active = activeSlugs.stream()
                .map(slug -> Optional.ofNullable(bySlug.get(slug)).orElseThrow(() -> new IllegalStateException(
                        "shopflow.categories lists '" + slug + "' but no CategoryCatalog has that name")))
                .toList();
    }

    public List<CategoryCatalog> active() {
        return active;
    }

    public Optional<CategoryCatalog> find(String slug) {
        return active.stream().filter(c -> c.slug().equals(slug)).findFirst();
    }

    public Optional<Product> findProduct(String productId) {
        return active.stream()
                .flatMap(c -> c.products().stream())
                .filter(p -> p.id().equals(productId))
                .findFirst();
    }
}
