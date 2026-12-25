package com.shopflow.catalog;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

/**
 * One shopping category. To add a category, add one implementation of this
 * interface, a page at {@code templates/category/<slug>.html},
 * photo credits at {@code templates/credits/<slug>.html}, and the slug to
 * {@code shopflow.categories}.
 */
public interface CategoryCatalog {

    /** URL part, lower case, for example {@code grocery}. */
    String slug();

    String displayName();

    String tagline();

    List<Product> products();

    /** Menu link. Electronics is the home page. */
    default String path() {
        return "electronics".equals(slug()) ? "/" : "/" + slug();
    }

    default Product product(String id, String name, String description, int price) {
        return new Product(id, name, description, slug(), BigDecimal.valueOf(price));
    }

    static String code(String slug) {
        return slug.toUpperCase(Locale.ROOT).replace('-', '_');
    }
}
